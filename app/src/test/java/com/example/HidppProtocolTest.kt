package com.example

import com.example.data.G102Repository
import com.example.model.ConnectionState
import com.example.model.FeatureSupportStatus
import com.example.model.RgbEffectMode
import com.example.model.UsbDeviceSummary
import com.example.model.UsbEndpointSummary
import com.example.model.UsbInterfaceSummary
import com.example.protocol.HidReportDescriptorParser
import com.example.protocol.HidppConstants
import com.example.protocol.HidppPacket
import com.example.protocol.HidppProtocolCodec
import com.example.usb.OpenedInterfaceInfo
import com.example.usb.UsbTransport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HidppProtocolTest {

    @Test
    fun `build and parse HID++ 2_0 long packet and error frame`() {
        val req = HidppProtocolCodec.buildSetSensorDpi(
            deviceIndex = HidppConstants.DEVICE_INDEX_DIRECT_USB,
            featureIndex = 0x05,
            softwareId = 0x0B,
            sensorIndex = 0,
            dpi = 1600
        )
        assertEquals(20, req.rawBytes.size)
        assertEquals(0x11.toByte(), req.rawBytes[0])
        assertEquals(0xFF.toByte(), req.rawBytes[1])
        assertEquals(0x05.toByte(), req.rawBytes[2])
        assertEquals(0x3B.toByte(), req.rawBytes[3])
        assertEquals(0x00.toByte(), req.rawBytes[4])
        assertEquals(0x06.toByte(), req.rawBytes[5])
        assertEquals(0x40.toByte(), req.rawBytes[6])

        val errBytes = ByteArray(20)
        errBytes[0] = 0x11
        errBytes[1] = 0xFF.toByte()
        errBytes[2] = 0xFF.toByte()
        errBytes[3] = 0x05
        errBytes[4] = 0x3B
        errBytes[5] = 0x02 // ERR_INVALID_ARGUMENT
        val parsedErr = HidppPacket.parse(errBytes)?.parseError()
        assertNotNull(parsedErr)
        assertEquals(2, parsedErr!!.errorCode)
        assertTrue(parsedErr.description.contains("INVALID_ARGUMENT"))
    }

    @Test
    fun `parse adjustable DPI range with 0xE000 step encoding`() {
        // Simulates G102 LIGHTSYNC: 200 DPI .. 8000 DPI in steps of 50 (0xE032)
        val raw = ByteArray(20)
        raw[0] = 0x11
        raw[1] = 0xFF.toByte()
        raw[2] = 0x05
        raw[3] = 0x11
        raw[4] = 0x00 // sensor 0
        raw[5] = 0x00; raw[6] = 0xC8.toByte() // 200
        raw[7] = 0xE0.toByte(); raw[8] = 0x32 // step 50
        raw[9] = 0x1F; raw[10] = 0x40 // 8000
        val pkt = HidppPacket.parse(raw)!!
        val dpiList = HidppProtocolCodec.parseSensorDpiList(pkt)
        assertNotNull(dpiList)
        assertEquals(200, dpiList!!.minDpi)
        assertEquals(8000, dpiList.maxDpi)
        assertEquals(50, dpiList.stepDpi)
    }

    @Test
    fun `parse report rate bitmask and current rate`() {
        val listRaw = ByteArray(20)
        listRaw[0] = 0x11; listRaw[1] = 0xFF.toByte(); listRaw[2] = 0x06; listRaw[3] = 0x01
        listRaw[4] = 0b10001011.toByte() // bits 0 (1ms/1000Hz), 1 (2ms/500Hz), 3 (4ms/250Hz), 7 (8ms/125Hz)
        val parsed = HidppProtocolCodec.parseReportRateList(HidppPacket.parse(listRaw)!!)
        assertEquals(listOf(1, 2, 4, 8), parsed)
    }

    @Test
    fun `parse HID report descriptor detects vendor usage page 0xFF00 and report 0x11`() {
        // Usage Page (Vendor 0xFF00): 0x06, 0x00, 0xFF | Report ID (0x11): 0x85, 0x11
        val descBytes = byteArrayOf(0x06, 0x00, 0xFF.toByte(), 0x85.toByte(), 0x11, 0xC0.toByte())
        val info = HidReportDescriptorParser.parse(descBytes)
        assertTrue(info.hasVendorUsagePage)
        assertTrue(info.supportsLongReport11)
        assertFalse(info.supportsShortReport10)
    }

    @Test
    fun `repository handshake discovers features and enforces read-only safety gate`() = runTest {
        val fakeTransport = FakeG102Transport()
        val repo = G102Repository(fakeTransport)

        val result = repo.connectAndInspect("usb-g102")
        assertTrue(result.isSuccess)
        assertTrue(repo.connectionState.value is ConnectionState.Connected)
        assertEquals("G102 LIGHTSYNC Gaming Mouse", repo.deviceInfo.value?.hardwareName)
        assertEquals(800, repo.dpiState.value.currentDpi)
        assertEquals(1000, repo.pollingState.value.currentRateHz)
        assertEquals(FeatureSupportStatus.SUPPORTED, repo.rgbState.value.supportStatus)
        assertEquals(6, repo.buttonsState.value.controls.size)

        // Enable Read-Only Mode and verify writes are blocked without hitting transport
        repo.setReadOnlyMode(true)
        val blockedWrite = repo.setDpi(1600)
        assertTrue(blockedWrite.isFailure)
        assertEquals(800, repo.dpiState.value.currentDpi)

        // Disable Read-Only Mode and verify write + read-back succeeds
        repo.setReadOnlyMode(false)
        val okWrite = repo.setDpi(1600)
        assertTrue(okWrite.isSuccess)
        assertEquals(1600, repo.dpiState.value.currentDpi)

        val rgbWrite = repo.applyRgbConfig(RgbEffectMode.STATIC, 0, 229, 255, 4000, 100)
        assertTrue(rgbWrite.isSuccess)
    }
}

private class FakeG102Transport : UsbTransport {
    private var currentDpi = 800
    private var currentPollMs = 1
    private var onboardMode = 1

    private val deviceSummary = UsbDeviceSummary(
        deviceId = 1,
        deviceKey = "usb-g102",
        vendorId = 0x046D,
        productId = 0xC092,
        manufacturerName = "Logitech",
        productName = "G102 LIGHTSYNC Gaming Mouse",
        serialNumber = "TEST1234",
        deviceClass = 0,
        deviceSubclass = 0,
        deviceProtocol = 0,
        hasPermission = true,
        isLogitechVendor = true,
        isKnownG102LightsyncPid = true,
        isLegacyG102ProdigyPid = false,
        interfaces = listOf(
            UsbInterfaceSummary(
                id = 1,
                alternateSetting = 0,
                interfaceClass = 3,
                interfaceSubclass = 0,
                interfaceProtocol = 0,
                classLabel = "HID (0x03)",
                isBootMouse = false,
                isHidppCandidate = true,
                endpoints = listOf(
                    UsbEndpointSummary(0x82, "IN", true, 3, "Interrupt", 20, 1)
                )
            )
        ),
        recommendedInterfaceId = 1
    )

    private val features = listOf(
        0x0001, // idx 1
        0x0003, // idx 2
        0x0005, // idx 3
        0x2201, // idx 4
        0x8060, // idx 5
        0x8071, // idx 6
        0x1B04, // idx 7
        0x8100  // idx 8
    )

    override fun listUsbDevices(): List<UsbDeviceSummary> = listOf(deviceSummary)

    override suspend fun open(deviceKey: String, interfaceId: Int?): Result<OpenedInterfaceInfo> {
        return Result.success(
            OpenedInterfaceInfo(
                device = deviceSummary,
                claimedInterfaceId = 1,
                outputModeLabel = "HID SET_REPORT Control Transfer",
                hidDescriptor = null
            )
        )
    }

    override suspend fun sendAndReceive(packet: HidppPacket, timeoutMs: Int): Result<HidppPacket> {
        val resp = ByteArray(20)
        resp[0] = HidppConstants.REPORT_ID_LONG
        resp[1] = packet.deviceIndex
        resp[2] = packet.featureIndex.toByte()
        resp[3] = packet.rawBytes[3]

        when (packet.featureIndex) {
            0x00 -> { // IRoot
                if (packet.functionId == 1) { // ping
                    resp[4] = 0x04; resp[5] = 0x05; resp[6] = packet.params[2]
                } else { // getFeature
                    val targetFid = HidppPacket.u16Be(packet.params[0], packet.params[1])
                    val idx = features.indexOf(targetFid) + 1
                    resp[4] = idx.toByte(); resp[5] = 0x00; resp[6] = 0x01
                }
            }
            0x01 -> { // IFeatureSet
                if (packet.functionId == 0) {
                    resp[4] = features.size.toByte()
                } else {
                    val idx = (packet.params[0].toInt() and 0xFF) - 1
                    val fid = features.getOrNull(idx) ?: 0
                    resp[4] = ((fid ushr 8) and 0xFF).toByte()
                    resp[5] = (fid and 0xFF).toByte()
                    resp[6] = 0x00; resp[7] = 0x01
                }
            }
            0x02 -> { // IFirmwareInfo
                if (packet.functionId == 0) {
                    resp[4] = 0x01 // 1 entity
                } else {
                    resp[4] = 0x00
                    resp[5] = 'U'.code.toByte(); resp[6] = '1'.code.toByte(); resp[7] = '2'.code.toByte()
                    resp[8] = 0x01; resp[9] = 0x02
                    resp[12] = 0x01
                    resp[13] = 0xC0.toByte(); resp[14] = 0x92.toByte()
                }
            }
            0x03 -> { // IDeviceTypeAndName
                val nameBytes = "G102 LIGHTSYNC Gaming Mouse".encodeToByteArray()
                when (packet.functionId) {
                    0 -> resp[4] = nameBytes.size.toByte()
                    1 -> {
                        val off = packet.params[0].toInt() and 0xFF
                        val slice = nameBytes.copyOfRange(off, minOf(off + 16, nameBytes.size))
                        System.arraycopy(slice, 0, resp, 4, slice.size)
                    }
                    2 -> resp[4] = 0x03 // Mouse
                }
            }
            0x04 -> { // IAdjustableDPI
                when (packet.functionId) {
                    0 -> resp[4] = 0x01
                    1 -> {
                        resp[4] = 0x00
                        resp[5] = 0x00; resp[6] = 0xC8.toByte() // 200
                        resp[7] = 0xE0.toByte(); resp[8] = 0x32 // step 50
                        resp[9] = 0x1F; resp[10] = 0x40 // 8000
                    }
                    2 -> {
                        resp[4] = 0x00
                        resp[5] = ((currentDpi ushr 8) and 0xFF).toByte()
                        resp[6] = (currentDpi and 0xFF).toByte()
                        resp[7] = 0x03; resp[8] = 0x20
                    }
                    3 -> {
                        currentDpi = HidppPacket.u16Be(packet.params[1], packet.params[2])
                    }
                }
            }
            0x05 -> { // IReportRate
                when (packet.functionId) {
                    0 -> resp[4] = 0b10001011.toByte()
                    1 -> resp[4] = currentPollMs.toByte()
                    2 -> currentPollMs = packet.params[0].toInt() and 0xFF
                }
            }
            0x06 -> { // IRgbEffects
                if (packet.functionId == 0) resp[4] = 0x01
            }
            0x07 -> { // IReprogControlsV4
                val cids = listOf(0x0050, 0x0051, 0x0052, 0x0053, 0x0056, 0x00FD)
                when (packet.functionId) {
                    0 -> resp[4] = cids.size.toByte()
                    1 -> {
                        val idx = packet.params[0].toInt() and 0xFF
                        val cid = cids[idx]
                        resp[4] = ((cid ushr 8) and 0xFF).toByte()
                        resp[5] = (cid and 0xFF).toByte()
                        resp[6] = 0x00; resp[7] = 0x38
                        resp[8] = if (idx >= 2) 0x21 else 0x01
                    }
                }
            }
            0x08 -> { // IOnboardProfiles
                when (packet.functionId) {
                    0 -> { resp[8] = 1; resp[9] = 5 }
                    1 -> onboardMode = packet.params[0].toInt() and 0xFF
                    2 -> resp[4] = onboardMode.toByte()
                    4 -> { resp[4] = 0x00; resp[5] = 0x00 }
                }
            }
        }
        return Result.success(HidppPacket.parse(resp)!!)
    }

    override suspend fun close() {}
    override val unsolicitedPackets: Flow<HidppPacket> = emptyFlow()
    override val disconnectEvents: Flow<String> = emptyFlow()
}
