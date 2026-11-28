package com.example.usb

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import com.example.model.HidDescriptorInfo
import com.example.model.UsbDeviceSummary
import com.example.model.UsbEndpointSummary
import com.example.model.UsbInterfaceSummary
import com.example.protocol.HidReportDescriptorParser
import com.example.protocol.HidppConstants
import com.example.protocol.HidppPacket
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class AndroidUsbTransport(
    private val context: Context
) : UsbTransport {

    private val usbManager: UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val transferMutex = Mutex()

    private var connection: UsbDeviceConnection? = null
    private var claimedInterface: UsbInterface? = null
    private var inEndpoint: UsbEndpoint? = null
    private var outEndpoint: UsbEndpoint? = null
    private var activeDeviceKey: String? = null
    private var readerJob: Job? = null
    private val isOpen = AtomicBoolean(false)

    private val pendingRequests = ConcurrentHashMap<Int, CompletableDeferred<HidppPacket>>()

    private val _unsolicitedPackets = MutableSharedFlow<HidppPacket>(extraBufferCapacity = 32)
    override val unsolicitedPackets: Flow<HidppPacket> = _unsolicitedPackets.asSharedFlow()

    private val _disconnectEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    override val disconnectEvents: Flow<String> = _disconnectEvents.asSharedFlow()

    fun getRawUsbDevice(deviceKey: String): UsbDevice? {
        return usbManager?.deviceList?.get(deviceKey)
    }

    override fun listUsbDevices(): List<UsbDeviceSummary> {
        val manager = usbManager ?: return emptyList()
        return manager.deviceList.entries
            .sortedBy { it.key }
            .map { (key, device) ->
                toSummary(key, device, manager.hasPermission(device))
            }
    }

    override suspend fun open(
        deviceKey: String,
        interfaceId: Int?
    ): Result<OpenedInterfaceInfo> = withContext(Dispatchers.IO) {
        close()

        val manager = usbManager
            ?: return@withContext Result.failure(IllegalStateException("Android UsbManager unavailable on this device"))

        val usbDevice = manager.deviceList[deviceKey]
            ?: return@withContext Result.failure(IllegalStateException("USB device $deviceKey not found"))

        if (!manager.hasPermission(usbDevice)) {
            return@withContext Result.failure(SecurityException("USB permission not granted for ${usbDevice.deviceName}"))
        }

        val summary = toSummary(deviceKey, usbDevice, hasPermission = true)
        val targetIfaceId = interfaceId ?: summary.recommendedInterfaceId
            ?: return@withContext Result.failure(
                IllegalStateException("No suitable HID++ candidate interface found on device")
            )

        val usbInterface = (0 until usbDevice.interfaceCount)
            .map { usbDevice.getInterface(it) }
            .firstOrNull { it.id == targetIfaceId }
            ?: return@withContext Result.failure(
                IllegalStateException("USB interface $targetIfaceId not found on device")
            )

        val conn = manager.openDevice(usbDevice)
            ?: return@withContext Result.failure(IllegalStateException("UsbManager.openDevice() returned null"))

        if (!conn.claimInterface(usbInterface, true)) {
            conn.close()
            return@withContext Result.failure(
                IllegalStateException("Failed to claim USB interface ${usbInterface.id} (kernel/OS may hold exclusive lock)")
            )
        }

        var foundIn: UsbEndpoint? = null
        var foundOut: UsbEndpoint? = null
        for (i in 0 until usbInterface.endpointCount) {
            val ep = usbInterface.getEndpoint(i)
            if (ep.type == UsbConstants.USB_ENDPOINT_XFER_INT ||
                ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK
            ) {
                if (ep.direction == UsbConstants.USB_DIR_IN && foundIn == null) {
                    foundIn = ep
                } else if (ep.direction == UsbConstants.USB_DIR_OUT && foundOut == null) {
                    foundOut = ep
                }
            }
        }

        if (foundIn == null) {
            conn.releaseInterface(usbInterface)
            conn.close()
            return@withContext Result.failure(
                IllegalStateException("Interface ${usbInterface.id} has no Interrupt/Bulk IN endpoint to receive HID++ replies")
            )
        }

        val descriptorInfo = tryFetchHidReportDescriptor(conn, usbInterface.id)

        // Update summary with descriptor details for the claimed interface
        val enrichedInterfaces = summary.interfaces.map { iface ->
            if (iface.id == usbInterface.id && descriptorInfo != null) {
                iface.copy(
                    hidDescriptor = descriptorInfo,
                    isHidppCandidate = !iface.isBootMouse &&
                        (descriptorInfo.hasVendorUsagePage || iface.isHidppCandidate)
                )
            } else {
                iface
            }
        }

        connection = conn
        claimedInterface = usbInterface
        inEndpoint = foundIn
        outEndpoint = foundOut
        activeDeviceKey = deviceKey
        isOpen.set(true)

        startReaderLoop(conn, foundIn, deviceKey)

        val outMode = if (foundOut != null) {
            "Interrupt OUT (EP 0x%02X)".format(foundOut.address)
        } else {
            "HID SET_REPORT Control Transfer (bmRequestType=0x21, bRequest=0x09, wIndex=${usbInterface.id})"
        }

        Result.success(
            OpenedInterfaceInfo(
                device = summary.copy(interfaces = enrichedInterfaces),
                claimedInterfaceId = usbInterface.id,
                outputModeLabel = outMode,
                hidDescriptor = descriptorInfo
            )
        )
    }

    override suspend fun sendAndReceive(
        packet: HidppPacket,
        timeoutMs: Int
    ): Result<HidppPacket> {
        if (!isOpen.get()) {
            return Result.failure(IllegalStateException("USB transport is closed"))
        }
        val conn = connection ?: return Result.failure(IllegalStateException("No open USB connection"))
        val iface = claimedInterface ?: return Result.failure(IllegalStateException("No claimed USB interface"))

        return transferMutex.withLock {
            val deferred = CompletableDeferred<HidppPacket>()
            pendingRequests[packet.softwareId] = deferred

            try {
                val writeResult = withContext(Dispatchers.IO) {
                    writePacket(conn, iface, packet, timeoutMs)
                }
                if (writeResult.isFailure) {
                    pendingRequests.remove(packet.softwareId)
                    return@withLock Result.failure(
                        writeResult.exceptionOrNull() ?: IllegalStateException("USB write failed")
                    )
                }

                val response = withTimeoutOrNull(timeoutMs.toLong()) {
                    deferred.await()
                }

                if (response == null) {
                    Result.failure(
                        IllegalStateException(
                            "HID++ response timeout (${timeoutMs}ms) for feature=0x%02X fn=0x%X".format(
                                packet.featureIndex,
                                packet.functionId
                            )
                        )
                    )
                } else {
                    Result.success(response)
                }
            } finally {
                pendingRequests.remove(packet.softwareId)
            }
        }
    }

    private fun writePacket(
        conn: UsbDeviceConnection,
        iface: UsbInterface,
        packet: HidppPacket,
        timeoutMs: Int
    ): Result<Int> {
        val bytes = packet.rawBytes
        val outEp = outEndpoint
        return if (outEp != null) {
            val transferred = conn.bulkTransfer(outEp, bytes, bytes.size, timeoutMs)
            if (transferred < 0) {
                Result.failure(IllegalStateException("Interrupt/Bulk OUT transfer failed (rc=$transferred)"))
            } else {
                Result.success(transferred)
            }
        } else {
            // Standard HID Class SET_REPORT: wValue = (ReportType=0x02 Output << 8) | ReportID
            val wValue = (0x02 shl 8) or (packet.reportId.toInt() and 0xFF)
            val transferred = conn.controlTransfer(
                HidppConstants.USB_HID_REQUEST_TYPE_OUT,
                HidppConstants.USB_HID_SET_REPORT,
                wValue,
                iface.id,
                bytes,
                bytes.size,
                timeoutMs
            )
            if (transferred < 0) {
                Result.failure(
                    IllegalStateException(
                        "HID SET_REPORT controlTransfer failed (rc=$transferred, wValue=0x%04X, wIndex=${iface.id})".format(
                            wValue
                        )
                    )
                )
            } else {
                Result.success(transferred)
            }
        }
    }

    private fun startReaderLoop(
        conn: UsbDeviceConnection,
        ep: UsbEndpoint,
        deviceKey: String
    ) {
        val bufferSize = maxOf(ep.maxPacketSize, HidppConstants.VERY_LONG_REPORT_LENGTH)
        readerJob = ioScope.launch {
            val buffer = ByteArray(bufferSize)
            var consecutiveErrors = 0
            while (isActive && isOpen.get()) {
                val readLen = try {
                    conn.bulkTransfer(ep, buffer, buffer.size, 250)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    -1
                }

                if (readLen > 0) {
                    consecutiveErrors = 0
                    val slice = buffer.copyOf(readLen)
                    val packet = HidppPacket.parse(slice)
                    if (packet != null) {
                        val swId = if (packet.isHidpp20Error && slice.size >= 5) {
                            slice[4].toInt() and 0x0F
                        } else {
                            packet.softwareId
                        }
                        val waiter = pendingRequests[swId]
                        if (waiter != null && !waiter.isCompleted) {
                            waiter.complete(packet)
                        } else {
                            _unsolicitedPackets.tryEmit(packet)
                        }
                    }
                } else if (readLen < 0) {
                    // Android bulkTransfer returns -1 both on timeout and sometimes on disconnect;
                    // check if device is still present in UsbManager.deviceList
                    val stillPresent = usbManager?.deviceList?.containsKey(deviceKey) == true
                    if (!stillPresent) {
                        isOpen.set(false)
                        _disconnectEvents.tryEmit("USB device $deviceKey detached")
                        break
                    }
                    consecutiveErrors++
                    if (consecutiveErrors > 40 && !isOpen.get()) {
                        break
                    }
                }
            }
        }
    }

    private fun tryFetchHidReportDescriptor(
        conn: UsbDeviceConnection,
        interfaceId: Int
    ): HidDescriptorInfo? {
        return try {
            val buf = ByteArray(512)
            val wValue = HidppConstants.USB_DESCRIPTOR_TYPE_HID_REPORT shl 8
            val len = conn.controlTransfer(
                HidppConstants.USB_HID_REQUEST_TYPE_IN_IFACE,
                HidppConstants.USB_REQ_GET_DESCRIPTOR,
                wValue,
                interfaceId,
                buf,
                buf.size,
                500
            )
            if (len > 0) {
                HidReportDescriptorParser.parse(buf.copyOf(len))
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun close() {
        isOpen.set(false)
        pendingRequests.values.forEach { deferred ->
            if (!deferred.isCompleted) {
                deferred.cancel()
            }
        }
        pendingRequests.clear()

        val job = readerJob
        readerJob = null
        if (job != null) {
            try {
                job.cancelAndJoin()
            } catch (_: Exception) {
            }
        }

        withContext(Dispatchers.IO) {
            val conn = connection
            val iface = claimedInterface
            connection = null
            claimedInterface = null
            inEndpoint = null
            outEndpoint = null
            activeDeviceKey = null
            if (conn != null) {
                if (iface != null) {
                    try {
                        conn.releaseInterface(iface)
                    } catch (_: Exception) {
                    }
                }
                try {
                    conn.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun toSummary(
        key: String,
        device: UsbDevice,
        hasPermission: Boolean
    ): UsbDeviceSummary {
        val interfaces = (0 until device.interfaceCount).map { idx ->
            val intf = device.getInterface(idx)
            val endpoints = (0 until intf.endpointCount).map { epIdx ->
                val ep = intf.getEndpoint(epIdx)
                UsbEndpointSummary(
                    address = ep.address,
                    directionLabel = if (ep.direction == UsbConstants.USB_DIR_IN) "IN" else "OUT",
                    isInput = ep.direction == UsbConstants.USB_DIR_IN,
                    transferTypeCode = ep.type,
                    transferTypeLabel = when (ep.type) {
                        UsbConstants.USB_ENDPOINT_XFER_CONTROL -> "Control"
                        UsbConstants.USB_ENDPOINT_XFER_ISOC -> "Isochronous"
                        UsbConstants.USB_ENDPOINT_XFER_BULK -> "Bulk"
                        UsbConstants.USB_ENDPOINT_XFER_INT -> "Interrupt"
                        else -> "Type ${ep.type}"
                    },
                    maxPacketSize = ep.maxPacketSize,
                    intervalMs = ep.interval
                )
            }
            val isHid = intf.interfaceClass == UsbConstants.USB_CLASS_HID
            val isBootMouse = isHid && intf.interfaceSubclass == 1 && intf.interfaceProtocol == 2
            val hasInEp = endpoints.any { it.isInput }
            val isCandidate = isHid && !isBootMouse && hasInEp
            UsbInterfaceSummary(
                id = intf.id,
                alternateSetting = intf.alternateSetting,
                interfaceClass = intf.interfaceClass,
                interfaceSubclass = intf.interfaceSubclass,
                interfaceProtocol = intf.interfaceProtocol,
                classLabel = if (isHid) "HID (0x03)" else "Class 0x%02X".format(intf.interfaceClass),
                isBootMouse = isBootMouse,
                isHidppCandidate = isCandidate,
                endpoints = endpoints
            )
        }

        val recommendedId = interfaces.firstOrNull { it.isHidppCandidate }?.id
            ?: interfaces.firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_HID && it.endpoints.any { ep -> ep.isInput } }?.id

        return UsbDeviceSummary(
            deviceId = device.deviceId,
            deviceKey = key,
            vendorId = device.vendorId,
            productId = device.productId,
            manufacturerName = safeDeviceString { device.manufacturerName },
            productName = safeDeviceString { device.productName },
            serialNumber = if (hasPermission) safeDeviceString { device.serialNumber } else null,
            deviceClass = device.deviceClass,
            deviceSubclass = device.deviceSubclass,
            deviceProtocol = device.deviceProtocol,
            hasPermission = hasPermission,
            isLogitechVendor = device.vendorId == HidppConstants.LOGITECH_VENDOR_ID,
            isKnownG102LightsyncPid = device.productId in HidppConstants.CANDIDATE_G102_LIGHTSYNC_PIDS,
            isLegacyG102ProdigyPid = device.productId == HidppConstants.LEGACY_G102_PRODIGY_PID,
            interfaces = interfaces,
            recommendedInterfaceId = recommendedId
        )
    }

    private inline fun safeDeviceString(block: () -> String?): String? {
        return try {
            block()
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }
}
