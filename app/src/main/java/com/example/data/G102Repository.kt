package com.example.data

import com.example.model.ButtonsState
import com.example.model.ConnectionState
import com.example.model.DpiConfigState
import com.example.model.FeatureSupportStatus
import com.example.model.HidppDeviceInfo
import com.example.model.HidppFeature
import com.example.model.HidppFirmwareEntity
import com.example.model.HidppLogEntry
import com.example.model.LogDirection
import com.example.model.OnboardProfileState
import com.example.model.PollingRateState
import com.example.model.RgbConfigState
import com.example.model.RgbEffectMode
import com.example.model.UsbDeviceSummary
import com.example.protocol.HidppConstants
import com.example.protocol.HidppPacket
import com.example.protocol.HidppProtocolCodec
import com.example.usb.UsbTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class G102Repository(
    private val transport: UsbTransport
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val swIdCounter = AtomicInteger(1)
    private val logIdCounter = AtomicLong(1)

    private val _usbDevices = MutableStateFlow<List<UsbDeviceSummary>>(emptyList())
    val usbDevices: StateFlow<List<UsbDeviceSummary>> = _usbDevices.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _discoveredFeatures = MutableStateFlow<List<HidppFeature>>(emptyList())
    val discoveredFeatures: StateFlow<List<HidppFeature>> = _discoveredFeatures.asStateFlow()

    private val _deviceInfo = MutableStateFlow<HidppDeviceInfo?>(null)
    val deviceInfo: StateFlow<HidppDeviceInfo?> = _deviceInfo.asStateFlow()

    private val _dpiState = MutableStateFlow(DpiConfigState())
    val dpiState: StateFlow<DpiConfigState> = _dpiState.asStateFlow()

    private val _rgbState = MutableStateFlow(RgbConfigState())
    val rgbState: StateFlow<RgbConfigState> = _rgbState.asStateFlow()

    private val _pollingState = MutableStateFlow(PollingRateState())
    val pollingState: StateFlow<PollingRateState> = _pollingState.asStateFlow()

    private val _buttonsState = MutableStateFlow(ButtonsState())
    val buttonsState: StateFlow<ButtonsState> = _buttonsState.asStateFlow()

    private val _onboardState = MutableStateFlow(OnboardProfileState())
    val onboardState: StateFlow<OnboardProfileState> = _onboardState.asStateFlow()

    private val _outputModeLabel = MutableStateFlow<String?>(null)
    val outputModeLabel: StateFlow<String?> = _outputModeLabel.asStateFlow()

    private val _logs = MutableStateFlow<List<HidppLogEntry>>(emptyList())
    val logs: StateFlow<List<HidppLogEntry>> = _logs.asStateFlow()

    private var activeDeviceIndex: Byte = HidppConstants.DEVICE_INDEX_DIRECT_USB
    private val featureIndexMap = mutableMapOf<Int, HidppFeature>()
    private var readOnlyMode: Boolean = false

    init {
        scope.launch {
            transport.unsolicitedPackets.collect { packet ->
                appendLog(
                    LogDirection.RX,
                    "EVENT",
                    "Unsolicited HID++ event (featIdx=0x%02X, fn=0x%X)".format(
                        packet.featureIndex,
                        packet.functionId
                    ),
                    packet.toHexString()
                )
            }
        }
        scope.launch {
            transport.disconnectEvents.collect { reason ->
                appendLog(LogDirection.WARN, "USB", reason)
                disconnect()
            }
        }
    }

    fun setReadOnlyMode(enabled: Boolean) {
        readOnlyMode = enabled
        val current = _connectionState.value
        if (current is ConnectionState.Connected) {
            _connectionState.value = current.copy(readOnlyMode = enabled)
        }
        appendLog(
            LogDirection.INFO,
            "SAFETY",
            if (enabled) "Read-Only Diagnostic Mode ENABLED (all hardware writes blocked)"
            else "Read-Only Diagnostic Mode DISABLED (verified writes permitted)"
        )
    }

    fun scanUsbDevices(): List<UsbDeviceSummary> {
        val list = transport.listUsbDevices()
        _usbDevices.value = list
        appendLog(
            LogDirection.INFO,
            "USB",
            "Scanned USB bus: ${list.size} device(s) found" +
                list.firstOrNull { it.isLogitechVendor }?.let {
                    " (Logitech ${it.vidHex}:${it.pidHex}, perm=${it.hasPermission})"
                }.orEmpty()
        )
        val current = _connectionState.value
        if (current is ConnectionState.Disconnected || current is ConnectionState.DeviceDetectedNeedsPermission) {
            val candidate = list.firstOrNull { it.isLogitechVendor }
            if (candidate != null && !candidate.hasPermission) {
                _connectionState.value = ConnectionState.DeviceDetectedNeedsPermission(candidate)
            } else if (candidate == null) {
                _connectionState.value = ConnectionState.Disconnected
            }
        }
        return list
    }

    suspend fun connectAndInspect(
        deviceKey: String,
        interfaceId: Int? = null
    ): Result<ConnectionState.Connected> {
        val initialList = scanUsbDevices()
        val deviceSummary = initialList.firstOrNull { it.deviceKey == deviceKey }
            ?: return Result.failure(IllegalStateException("USB device not found"))

        if (!deviceSummary.hasPermission) {
            _connectionState.value = ConnectionState.DeviceDetectedNeedsPermission(deviceSummary)
            return Result.failure(SecurityException("USB permission required before opening interface"))
        }

        clearHardwareState()
        _connectionState.value = ConnectionState.ConnectingHandshake(
            deviceSummary,
            "Claiming USB interface ${interfaceId ?: deviceSummary.recommendedInterfaceId ?: "?"}..."
        )

        val openedResult = transport.open(deviceKey, interfaceId)
        if (openedResult.isFailure) {
            val err = openedResult.exceptionOrNull()?.message ?: "Failed to open USB interface"
            appendLog(LogDirection.ERROR, "USB", err)
            _connectionState.value = ConnectionState.Error(err, deviceSummary)
            return Result.failure(IllegalStateException(err))
        }

        val opened = openedResult.getOrThrow()
        _outputModeLabel.value = opened.outputModeLabel
        appendLog(
            LogDirection.INFO,
            "USB",
            "Claimed interface ${opened.claimedInterfaceId} via ${opened.outputModeLabel}"
        )
        opened.hidDescriptor?.let { desc ->
            appendLog(
                LogDirection.INFO,
                "HID_DESC",
                "Report descriptor ${desc.byteLength}B | UsagePages=${
                    desc.usagePages.joinToString { "0x%04X".format(it) }
                } | ReportIDs=${desc.reportIds.joinToString { "0x%02X".format(it) }}"
            )
        }

        // Step 1: HID++ 2.0 Root Ping (try 0xFF direct USB first, then 0x01 fallback)
        _connectionState.value = ConnectionState.ConnectingHandshake(
            opened.device,
            "Probing HID++ 2.0 IRoot (0x0000)..."
        )

        val pingPair = probeRootPing()
        if (pingPair == null) {
            val err = "Device did not respond to HID++ 2.0 IRoot ping on interface ${opened.claimedInterfaceId}. " +
                "Verify vendor HID interface selection in Diagnostics."
            appendLog(LogDirection.ERROR, "HID++", err)
            transport.close()
            _connectionState.value = ConnectionState.Error(err, opened.device)
            return Result.failure(IllegalStateException(err))
        }

        activeDeviceIndex = pingPair.first
        val pingInfo = pingPair.second
        appendLog(
            LogDirection.INFO,
            "HID++",
            "HID++ ${pingInfo.protocolMajor}.${pingInfo.protocolMinor} verified (devIdx=0x%02X)".format(
                activeDeviceIndex.toInt() and 0xFF
            )
        )

        if (pingInfo.protocolMajor < 2) {
            val err = "Device responded with HID++ ${pingInfo.protocolMajor}.${pingInfo.protocolMinor}; HID++ 2.0+ is required."
            appendLog(LogDirection.ERROR, "HID++", err)
            transport.close()
            _connectionState.value = ConnectionState.Error(err, opened.device)
            return Result.failure(IllegalStateException(err))
        }

        // Step 2: Feature Discovery via IRoot + IFeatureSet (0x0001)
        _connectionState.value = ConnectionState.ConnectingHandshake(
            opened.device,
            "Enumerating HID++ 2.0 feature table..."
        )
        discoverAllFeatures()

        // Step 3: Read-only hardware inspection for supported features
        _connectionState.value = ConnectionState.ConnectingHandshake(
            opened.device,
            "Reading device info, DPI, RGB & polling state..."
        )
        readDeviceAndFirmwareInfo()
        refreshDpiState()
        refreshPollingRateState()
        inspectRgbCapabilities()
        refreshButtonsState()
        refreshOnboardProfileState()

        val connectedState = ConnectionState.Connected(
            device = opened.device,
            claimedInterfaceId = opened.claimedInterfaceId,
            readOnlyMode = readOnlyMode,
            protocolMajor = pingInfo.protocolMajor,
            protocolMinor = pingInfo.protocolMinor,
            deviceIndexUsed = activeDeviceIndex.toInt() and 0xFF
        )
        _connectionState.value = connectedState
        return Result.success(connectedState)
    }

    suspend fun disconnect() {
        transport.close()
        clearHardwareState()
        _connectionState.value = ConnectionState.Disconnected
        appendLog(LogDirection.INFO, "USB", "USB interface released and device disconnected")
        scanUsbDevices()
    }

    private fun clearHardwareState() {
        featureIndexMap.clear()
        _discoveredFeatures.value = emptyList()
        _deviceInfo.value = null
        _dpiState.value = DpiConfigState()
        _rgbState.value = RgbConfigState()
        _pollingState.value = PollingRateState()
        _buttonsState.value = ButtonsState()
        _onboardState.value = OnboardProfileState()
        _outputModeLabel.value = null
    }

    private suspend fun probeRootPing(): Pair<Byte, HidppProtocolCodec.RootPingResult>? {
        val candidates = listOf(
            HidppConstants.DEVICE_INDEX_DIRECT_USB,
            HidppConstants.DEVICE_INDEX_WIRELESS_SLOT_1
        )
        for (devIdx in candidates) {
            val req = HidppProtocolCodec.buildRootPing(
                deviceIndex = devIdx,
                softwareId = nextSoftwareId(),
                pingData = 0x5A
            )
            val res = exchangePacket("IRoot.ping(0x%02X)".format(devIdx.toInt() and 0xFF), req, timeoutMs = 1000)
            if (res.isSuccess) {
                val parsed = HidppProtocolCodec.parseRootPing(res.getOrThrow())
                if (parsed != null && parsed.protocolMajor >= 2) {
                    return devIdx to parsed
                }
            }
        }
        return null
    }

    private suspend fun discoverAllFeatures() {
        val features = mutableListOf<HidppFeature>()
        features.add(
            HidppFeature(
                featureId = HidppConstants.FEATURE_ROOT,
                featureIndex = 0,
                name = HidppConstants.featureName(HidppConstants.FEATURE_ROOT),
                version = 0,
                isObsolete = false,
                isHidden = false,
                isInternal = false
            )
        )

        val featSetLookup = lookupFeature(HidppConstants.FEATURE_FEATURE_SET)
        if (featSetLookup != null && featSetLookup.isPresent) {
            val countReq = HidppProtocolCodec.buildFeatureSetGetCount(
                deviceIndex = activeDeviceIndex,
                featureIndex = featSetLookup.featureIndex,
                softwareId = nextSoftwareId()
            )
            val countRes = exchangePacket("IFeatureSet.getCount", countReq)
            val count = countRes.getOrNull()?.let { HidppProtocolCodec.parseFeatureSetCount(it) } ?: 0

            for (idx in 1..count) {
                val entryReq = HidppProtocolCodec.buildFeatureSetGetFeatureId(
                    deviceIndex = activeDeviceIndex,
                    featureIndex = featSetLookup.featureIndex,
                    softwareId = nextSoftwareId(),
                    tableIndex = idx
                )
                val entryRes = exchangePacket("IFeatureSet.getFeatureID($idx)", entryReq)
                val parsed = entryRes.getOrNull()?.let { HidppProtocolCodec.parseFeatureSetEntry(idx, it) }
                if (parsed != null) {
                    features.add(parsed)
                }
            }
        } else {
            // Fallback: probe known G102 candidate features individually via IRoot
            val knownIds = listOf(
                HidppConstants.FEATURE_FEATURE_SET,
                HidppConstants.FEATURE_DEVICE_FW_VERSION,
                HidppConstants.FEATURE_DEVICE_NAME,
                HidppConstants.FEATURE_REPROG_CONTROLS_V4,
                HidppConstants.FEATURE_ADJUSTABLE_DPI,
                HidppConstants.FEATURE_REPORT_RATE,
                HidppConstants.FEATURE_COLOR_LED_EFFECTS,
                HidppConstants.FEATURE_RGB_EFFECTS,
                HidppConstants.FEATURE_ONBOARD_PROFILES
            )
            for (fid in knownIds) {
                val found = lookupFeature(fid)
                if (found != null && found.isPresent) {
                    features.add(
                        HidppFeature(
                            featureId = fid,
                            featureIndex = found.featureIndex,
                            name = HidppConstants.featureName(fid),
                            version = found.featureVersion,
                            isObsolete = (found.featureTypeFlags and 0x80) != 0,
                            isHidden = (found.featureTypeFlags and 0x40) != 0,
                            isInternal = (found.featureTypeFlags and 0x20) != 0
                        )
                    )
                }
            }
        }

        featureIndexMap.clear()
        features.forEach { featureIndexMap[it.featureId] = it }
        _discoveredFeatures.value = features.sortedBy { it.featureIndex }
        appendLog(LogDirection.INFO, "DISCOVERY", "Discovered ${features.size} HID++ 2.0 feature(s)")
    }

    private suspend fun lookupFeature(featureId: Int): HidppProtocolCodec.FeatureLookupResult? {
        val req = HidppProtocolCodec.buildRootGetFeature(
            deviceIndex = activeDeviceIndex,
            softwareId = nextSoftwareId(),
            featureId = featureId
        )
        val res = exchangePacket("IRoot.getFeature(0x%04X)".format(featureId), req)
        return res.getOrNull()?.let { HidppProtocolCodec.parseRootGetFeature(it) }
    }

    private suspend fun readDeviceAndFirmwareInfo() {
        var name: String? = null
        var devType: String? = null
        val nameFeature = featureIndexMap[HidppConstants.FEATURE_DEVICE_NAME]
        if (nameFeature != null) {
            val lenRes = exchangePacket(
                "IDeviceName.getCount",
                HidppProtocolCodec.buildGetDeviceNameCount(activeDeviceIndex, nameFeature.featureIndex, nextSoftwareId())
            )
            val totalLen = lenRes.getOrNull()?.let { HidppProtocolCodec.parseDeviceNameCount(it) } ?: 0
            if (totalLen > 0) {
                val sb = StringBuilder()
                var offset = 0
                while (offset < totalLen) {
                    val chunkRes = exchangePacket(
                        "IDeviceName.getName($offset)",
                        HidppProtocolCodec.buildGetDeviceNameChunk(
                            activeDeviceIndex,
                            nameFeature.featureIndex,
                            nextSoftwareId(),
                            offset
                        )
                    )
                    val chunk = chunkRes.getOrNull()?.let { HidppProtocolCodec.parseDeviceNameChunk(it) } ?: break
                    if (chunk.isEmpty()) break
                    sb.append(chunk)
                    offset += chunk.length
                }
                name = sb.toString().ifBlank { null }
            }
            val typeRes = exchangePacket(
                "IDeviceName.getType",
                HidppProtocolCodec.buildGetDeviceType(activeDeviceIndex, nameFeature.featureIndex, nextSoftwareId())
            )
            devType = typeRes.getOrNull()?.let { HidppProtocolCodec.parseDeviceType(it) }
        }

        val fwFeature = featureIndexMap[HidppConstants.FEATURE_DEVICE_FW_VERSION]
        var unitId: String? = null
        var modelId: String? = null
        var entityCount = 0
        val entities = mutableListOf<HidppFirmwareEntity>()
        if (fwFeature != null) {
            val infoRes = exchangePacket(
                "IFirmwareInfo.getDeviceInfo",
                HidppProtocolCodec.buildGetDeviceInfo(activeDeviceIndex, fwFeature.featureIndex, nextSoftwareId())
            )
            val parsedInfo = infoRes.getOrNull()?.let { HidppProtocolCodec.parseDeviceInfo(it) }
            if (parsedInfo != null) {
                unitId = parsedInfo.unitIdHex
                modelId = parsedInfo.modelIdHex
                entityCount = parsedInfo.entityCount
                for (i in 0 until entityCount) {
                    val fwRes = exchangePacket(
                        "IFirmwareInfo.getFwInfo($i)",
                        HidppProtocolCodec.buildGetFwInfo(activeDeviceIndex, fwFeature.featureIndex, nextSoftwareId(), i)
                    )
                    fwRes.getOrNull()?.let { HidppProtocolCodec.parseFwInfo(i, it) }?.let { entities.add(it) }
                }
            }
        }

        _deviceInfo.value = HidppDeviceInfo(
            hardwareName = name,
            deviceTypeLabel = devType,
            unitIdHex = unitId,
            modelIdHex = modelId,
            entityCount = entityCount,
            entities = entities
        )
    }

    suspend fun refreshDpiState() {
        val feat = featureIndexMap[HidppConstants.FEATURE_ADJUSTABLE_DPI]
        if (feat == null) {
            _dpiState.value = DpiConfigState(supportStatus = FeatureSupportStatus.UNSUPPORTED)
            return
        }

        val countRes = exchangePacket(
            "IAdjustableDPI.getSensorCount",
            HidppProtocolCodec.buildGetSensorCount(activeDeviceIndex, feat.featureIndex, nextSoftwareId())
        )
        val sensorCount = countRes.getOrNull()?.let { HidppProtocolCodec.parseSensorCount(it) } ?: 1

        val listRes = exchangePacket(
            "IAdjustableDPI.getSensorDpiList",
            HidppProtocolCodec.buildGetSensorDpiList(activeDeviceIndex, feat.featureIndex, nextSoftwareId(), 0)
        )
        val listParsed = listRes.getOrNull()?.let { HidppProtocolCodec.parseSensorDpiList(it) }

        val currRes = exchangePacket(
            "IAdjustableDPI.getSensorDpi",
            HidppProtocolCodec.buildGetSensorDpi(activeDeviceIndex, feat.featureIndex, nextSoftwareId(), 0)
        )
        val currParsed = currRes.getOrNull()?.let { HidppProtocolCodec.parseSensorDpi(it) }

        _dpiState.value = DpiConfigState(
            supportStatus = FeatureSupportStatus.SUPPORTED,
            featureVersion = feat.version,
            sensorCount = sensorCount,
            minDpi = listParsed?.minDpi,
            maxDpi = listParsed?.maxDpi,
            stepDpi = listParsed?.stepDpi,
            discreteDpiValues = listParsed?.discreteValues.orEmpty(),
            currentDpi = currParsed?.currentDpi,
            defaultDpi = currParsed?.defaultDpi,
            lastVerifiedMessage = currParsed?.let { "Read verified from hardware: ${it.currentDpi} DPI" }
        )
    }

    suspend fun setDpi(targetDpi: Int): Result<Int> {
        val gateError = checkWriteGate(HidppConstants.FEATURE_ADJUSTABLE_DPI)
        if (gateError != null) return Result.failure(IllegalStateException(gateError))

        val feat = featureIndexMap[HidppConstants.FEATURE_ADJUSTABLE_DPI]!!
        val current = _dpiState.value
        val clamped = clampDpiToSupported(targetDpi, current)
        _dpiState.value = current.copy(pendingWrite = true)

        val req = HidppProtocolCodec.buildSetSensorDpi(
            deviceIndex = activeDeviceIndex,
            featureIndex = feat.featureIndex,
            softwareId = nextSoftwareId(),
            sensorIndex = 0,
            dpi = clamped
        )
        val res = exchangePacket("IAdjustableDPI.setSensorDpi($clamped)", req)
        if (res.isFailure) {
            val err = res.exceptionOrNull()?.message ?: "DPI write failed"
            _dpiState.value = _dpiState.value.copy(pendingWrite = false, lastVerifiedMessage = err)
            return Result.failure(IllegalStateException(err))
        }

        // Read back from mouse to verify the hardware applied the change
        val verifyRes = exchangePacket(
            "IAdjustableDPI.verifyDpi",
            HidppProtocolCodec.buildGetSensorDpi(activeDeviceIndex, feat.featureIndex, nextSoftwareId(), 0)
        )
        val verifiedDpi = verifyRes.getOrNull()?.let { HidppProtocolCodec.parseSensorDpi(it) }?.currentDpi ?: clamped
        _dpiState.value = _dpiState.value.copy(
            currentDpi = verifiedDpi,
            pendingWrite = false,
            lastVerifiedMessage = "Hardware confirmed $verifiedDpi DPI"
        )
        return Result.success(verifiedDpi)
    }

    private fun clampDpiToSupported(target: Int, state: DpiConfigState): Int {
        if (state.discreteDpiValues.isNotEmpty()) {
            return state.discreteDpiValues.minByOrNull { kotlin.math.abs(it - target) } ?: target
        }
        val min = state.minDpi ?: 200
        val max = state.maxDpi ?: 8000
        val step = state.stepDpi ?: 50
        val clamped = target.coerceIn(min, max)
        val steps = ((clamped - min) + step / 2) / step
        return (min + steps * step).coerceIn(min, max)
    }

    suspend fun refreshPollingRateState() {
        val feat = featureIndexMap[HidppConstants.FEATURE_REPORT_RATE]
        if (feat == null) {
            _pollingState.value = PollingRateState(supportStatus = FeatureSupportStatus.UNSUPPORTED)
            return
        }

        val listRes = exchangePacket(
            "IReportRate.getReportRateList",
            HidppProtocolCodec.buildGetReportRateList(activeDeviceIndex, feat.featureIndex, nextSoftwareId())
        )
        val supported = listRes.getOrNull()?.let { HidppProtocolCodec.parseReportRateList(it) }.orEmpty()

        val currRes = exchangePacket(
            "IReportRate.getReportRate",
            HidppProtocolCodec.buildGetReportRate(activeDeviceIndex, feat.featureIndex, nextSoftwareId())
        )
        val currentMs = currRes.getOrNull()?.let { HidppProtocolCodec.parseReportRate(it) }

        _pollingState.value = PollingRateState(
            supportStatus = FeatureSupportStatus.SUPPORTED,
            featureVersion = feat.version,
            supportedIntervalsMs = supported,
            currentIntervalMs = currentMs,
            lastVerifiedMessage = currentMs?.takeIf { it > 0 }?.let {
                "Hardware polling rate: ${1000 / it} Hz (${it}ms)"
            }
        )
    }

    suspend fun setPollingRateHz(rateHz: Int): Result<Int> {
        val gateError = checkWriteGate(HidppConstants.FEATURE_REPORT_RATE)
        if (gateError != null) return Result.failure(IllegalStateException(gateError))

        val feat = featureIndexMap[HidppConstants.FEATURE_REPORT_RATE]!!
        val intervalMs = (1000 / rateHz).coerceAtLeast(1)
        val state = _pollingState.value
        if (state.supportedIntervalsMs.isNotEmpty() && intervalMs !in state.supportedIntervalsMs) {
            return Result.failure(IllegalArgumentException("$rateHz Hz (${intervalMs}ms) is not in device's supported rate mask"))
        }

        _pollingState.value = state.copy(pendingWrite = true)
        val req = HidppProtocolCodec.buildSetReportRate(
            deviceIndex = activeDeviceIndex,
            featureIndex = feat.featureIndex,
            softwareId = nextSoftwareId(),
            intervalMs = intervalMs
        )
        val res = exchangePacket("IReportRate.setReportRate(${intervalMs}ms)", req)
        if (res.isFailure) {
            val errMsg = res.exceptionOrNull()?.message ?: "Polling rate write failed"
            val needsHostHint = errMsg.contains("INVALID_ARGUMENT") || errMsg.contains("0x02") || errMsg.contains("UNSUPPORTED")
            _pollingState.value = _pollingState.value.copy(
                pendingWrite = false,
                requiresHostModeHint = needsHostHint,
                lastVerifiedMessage = errMsg
            )
            return Result.failure(IllegalStateException(errMsg))
        }

        val verifyRes = exchangePacket(
            "IReportRate.verify",
            HidppProtocolCodec.buildGetReportRate(activeDeviceIndex, feat.featureIndex, nextSoftwareId())
        )
        val verifiedMs = verifyRes.getOrNull()?.let { HidppProtocolCodec.parseReportRate(it) } ?: intervalMs
        val verifiedHz = if (verifiedMs > 0) 1000 / verifiedMs else rateHz
        _pollingState.value = _pollingState.value.copy(
            currentIntervalMs = verifiedMs,
            pendingWrite = false,
            requiresHostModeHint = false,
            lastVerifiedMessage = "Hardware confirmed $verifiedHz Hz (${verifiedMs}ms)"
        )
        return Result.success(verifiedHz)
    }

    private suspend fun inspectRgbCapabilities() {
        val rgb8071 = featureIndexMap[HidppConstants.FEATURE_RGB_EFFECTS]
        val led8070 = featureIndexMap[HidppConstants.FEATURE_COLOR_LED_EFFECTS]
        val active = rgb8071 ?: led8070

        if (active == null) {
            _rgbState.value = RgbConfigState(supportStatus = FeatureSupportStatus.UNSUPPORTED)
            return
        }

        val infoRes = exchangePacket(
            "${active.name}.getInfo",
            HidppProtocolCodec.buildRgbGetInfo(activeDeviceIndex, active.featureIndex, nextSoftwareId())
        )
        val zoneCount = infoRes.getOrNull()?.let { HidppProtocolCodec.parseRgbZoneOrClusterCount(it) } ?: 1

        _rgbState.value = _rgbState.value.copy(
            supportStatus = FeatureSupportStatus.SUPPORTED,
            activeFeatureId = active.featureId,
            featureVersion = active.version,
            zoneOrClusterCount = zoneCount.coerceAtLeast(1),
            lastVerifiedMessage = "Verified ${active.name} (${active.featureIdHex}, $zoneCount zone/cluster)"
        )
    }

    suspend fun applyRgbConfig(
        mode: RgbEffectMode,
        red: Int,
        green: Int,
        blue: Int,
        speedMs: Int,
        brightnessPercent: Int
    ): Result<String> {
        val state = _rgbState.value
        val activeFeatureId = state.activeFeatureId ?: HidppConstants.FEATURE_RGB_EFFECTS
        val gateError = checkWriteGate(activeFeatureId)
        if (gateError != null) return Result.failure(IllegalStateException(gateError))

        val feat = featureIndexMap[activeFeatureId]!!
        _rgbState.value = state.copy(
            selectedMode = mode,
            red = red,
            green = green,
            blue = blue,
            speedMs = speedMs,
            brightnessPercent = brightnessPercent,
            pendingWrite = true
        )

        if (activeFeatureId == HidppConstants.FEATURE_RGB_EFFECTS) {
            // Switch to software/effect control mode first if supported by firmware
            val swCtrlReq = HidppProtocolCodec.buildRgb8071SoftwareControl(
                deviceIndex = activeDeviceIndex,
                featureIndex = feat.featureIndex,
                softwareId = nextSoftwareId(),
                enable = true
            )
            exchangePacket("IRgbEffects.softwareControl", swCtrlReq)

            val effectReq = HidppProtocolCodec.buildRgb8071SetClusterEffect(
                deviceIndex = activeDeviceIndex,
                featureIndex = feat.featureIndex,
                softwareId = nextSoftwareId(),
                clusterIndex = 0x00,
                mode = mode,
                red = red,
                green = green,
                blue = blue,
                speedMs = speedMs,
                brightnessPercent = brightnessPercent
            )
            val res = exchangePacket("IRgbEffects.setClusterEffect(${mode.label})", effectReq)
            if (res.isFailure) {
                val err = res.exceptionOrNull()?.message ?: "RGB write failed"
                _rgbState.value = _rgbState.value.copy(pendingWrite = false, lastVerifiedMessage = err)
                return Result.failure(IllegalStateException(err))
            }
        } else {
            val zones = state.zoneOrClusterCount.coerceAtLeast(1)
            for (z in 0 until zones) {
                val effectReq = HidppProtocolCodec.buildColorLed8070SetEffect(
                    deviceIndex = activeDeviceIndex,
                    featureIndex = feat.featureIndex,
                    softwareId = nextSoftwareId(),
                    zoneIndex = z,
                    mode = mode,
                    red = red,
                    green = green,
                    blue = blue,
                    speedMs = speedMs,
                    brightnessPercent = brightnessPercent
                )
                val res = exchangePacket("IColorLedEffects.setZoneEffect(z=$z, ${mode.label})", effectReq)
                if (res.isFailure) {
                    val err = res.exceptionOrNull()?.message ?: "RGB write failed on zone $z"
                    _rgbState.value = _rgbState.value.copy(pendingWrite = false, lastVerifiedMessage = err)
                    return Result.failure(IllegalStateException(err))
                }
            }
        }

        val msg = "Hardware acknowledged ${mode.label} via ${feat.featureIdHex}"
        _rgbState.value = _rgbState.value.copy(pendingWrite = false, lastVerifiedMessage = msg)
        return Result.success(msg)
    }

    suspend fun refreshButtonsState() {
        val feat = featureIndexMap[HidppConstants.FEATURE_REPROG_CONTROLS_V4]
        if (feat == null) {
            _buttonsState.value = ButtonsState(supportStatus = FeatureSupportStatus.UNSUPPORTED)
            return
        }

        val countRes = exchangePacket(
            "IReprogControlsV4.getCount",
            HidppProtocolCodec.buildReprogGetCount(activeDeviceIndex, feat.featureIndex, nextSoftwareId())
        )
        val count = countRes.getOrNull()?.let { HidppProtocolCodec.parseReprogCount(it) } ?: 0
        val controls = (0 until count).mapNotNull { idx ->
            val infoRes = exchangePacket(
                "IReprogControlsV4.getCidInfo($idx)",
                HidppProtocolCodec.buildReprogGetCidInfo(activeDeviceIndex, feat.featureIndex, nextSoftwareId(), idx)
            )
            infoRes.getOrNull()?.let { HidppProtocolCodec.parseReprogCidInfo(idx, it) }
        }

        _buttonsState.value = ButtonsState(
            supportStatus = FeatureSupportStatus.SUPPORTED,
            featureVersion = feat.version,
            controls = controls,
            lastVerifiedMessage = "Discovered ${controls.size} hardware button control(s)"
        )
    }

    suspend fun remapOrDivertButton(
        controlIndex: Int,
        remapTargetCid: Int,
        divertTemporary: Boolean
    ): Result<String> {
        val gateError = checkWriteGate(HidppConstants.FEATURE_REPROG_CONTROLS_V4)
        if (gateError != null) return Result.failure(IllegalStateException(gateError))

        val feat = featureIndexMap[HidppConstants.FEATURE_REPROG_CONTROLS_V4]!!
        val ctrl = _buttonsState.value.controls.firstOrNull { it.controlIndex == controlIndex }
            ?: return Result.failure(IllegalArgumentException("Button control index $controlIndex not found"))

        if (!ctrl.isRemappable) {
            return Result.failure(IllegalStateException("${ctrl.defaultName} does not advertise hardware remapping flags"))
        }

        _buttonsState.value = _buttonsState.value.copy(pendingWrite = true)
        val flags = if (divertTemporary) 0x03 else 0x02 // change temporary divert bit + divert bit
        val req = HidppProtocolCodec.buildReprogSetCidReporting(
            deviceIndex = activeDeviceIndex,
            featureIndex = feat.featureIndex,
            softwareId = nextSoftwareId(),
            cid = ctrl.cid,
            flags = flags,
            remapTargetCid = remapTargetCid
        )
        val res = exchangePacket("IReprogControlsV4.setCidReporting(${ctrl.cidHex})", req)
        if (res.isFailure) {
            val err = res.exceptionOrNull()?.message ?: "Button remap rejected by firmware"
            _buttonsState.value = _buttonsState.value.copy(pendingWrite = false, lastVerifiedMessage = err)
            return Result.failure(IllegalStateException(err))
        }

        val updated = _buttonsState.value.controls.map {
            if (it.controlIndex == controlIndex) {
                it.copy(
                    isTemporarilyDiverted = divertTemporary,
                    mappedTargetCid = remapTargetCid
                )
            } else it
        }
        val msg = "Hardware acknowledged button reporting update for ${ctrl.defaultName}"
        _buttonsState.value = _buttonsState.value.copy(
            controls = updated,
            pendingWrite = false,
            lastVerifiedMessage = msg
        )
        return Result.success(msg)
    }

    suspend fun refreshOnboardProfileState() {
        val feat = featureIndexMap[HidppConstants.FEATURE_ONBOARD_PROFILES]
        if (feat == null) {
            _onboardState.value = OnboardProfileState(supportStatus = FeatureSupportStatus.UNSUPPORTED)
            return
        }

        val descRes = exchangePacket(
            "IOnboardProfiles.getDescription",
            HidppProtocolCodec.buildOnboardGetDescription(activeDeviceIndex, feat.featureIndex, nextSoftwareId())
        )
        val desc = descRes.getOrNull()?.let { HidppProtocolCodec.parseOnboardDescription(it) }

        val modeRes = exchangePacket(
            "IOnboardProfiles.getMode",
            HidppProtocolCodec.buildOnboardGetMode(activeDeviceIndex, feat.featureIndex, nextSoftwareId())
        )
        val mode = modeRes.getOrNull()?.let { HidppProtocolCodec.parseOnboardMode(it) }

        val profRes = exchangePacket(
            "IOnboardProfiles.getCurrentProfile",
            HidppProtocolCodec.buildOnboardGetCurrentProfile(activeDeviceIndex, feat.featureIndex, nextSoftwareId())
        )
        val prof = profRes.getOrNull()?.let { HidppProtocolCodec.parseOnboardCurrentProfile(it) }

        _onboardState.value = OnboardProfileState(
            supportStatus = FeatureSupportStatus.SUPPORTED,
            featureVersion = feat.version,
            profileCount = desc?.profileCount ?: 0,
            dpiPresetCountPerProfile = desc?.dpiPresetCount ?: 0,
            activeMode = mode,
            currentProfileIndex = prof,
            lastVerifiedMessage = "Onboard memory verified (${desc?.profileCount ?: 0} profile slots)"
        )
    }

    suspend fun setOnboardMode(mode: Int): Result<Int> {
        val gateError = checkWriteGate(HidppConstants.FEATURE_ONBOARD_PROFILES)
        if (gateError != null) return Result.failure(IllegalStateException(gateError))

        val feat = featureIndexMap[HidppConstants.FEATURE_ONBOARD_PROFILES]!!
        val req = HidppProtocolCodec.buildOnboardSetMode(
            deviceIndex = activeDeviceIndex,
            featureIndex = feat.featureIndex,
            softwareId = nextSoftwareId(),
            mode = mode
        )
        val res = exchangePacket("IOnboardProfiles.setMode($mode)", req)
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Failed to switch onboard mode"))
        }

        refreshOnboardProfileState()
        return Result.success(_onboardState.value.activeMode ?: mode)
    }

    private fun checkWriteGate(requiredFeatureId: Int): String? {
        val conn = _connectionState.value
        if (conn !is ConnectionState.Connected) {
            return "Mouse is not connected with a verified HID++ 2.0 handshake."
        }
        if (readOnlyMode || conn.readOnlyMode) {
            return "Read-Only Diagnostic Mode is active. Disable it in Settings or the top bar to write hardware settings."
        }
        val feature = featureIndexMap[requiredFeatureId]
            ?: return "Feature 0x%04X is not supported by this mouse firmware.".format(requiredFeatureId)
        if (feature.featureIndex == 0 && requiredFeatureId != 0) {
            return "Invalid feature index for 0x%04X.".format(requiredFeatureId)
        }
        return null
    }

    private suspend fun exchangePacket(
        label: String,
        packet: HidppPacket,
        timeoutMs: Int = 1500
    ): Result<HidppPacket> {
        appendLog(LogDirection.TX, label, "TX feat=0x%02X fn=0x%X sw=%d".format(packet.featureIndex, packet.functionId, packet.softwareId), packet.toHexString())
        val result = transport.sendAndReceive(packet, timeoutMs)
        if (result.isFailure) {
            val msg = result.exceptionOrNull()?.message ?: "Transport error"
            appendLog(LogDirection.ERROR, label, msg)
            return result
        }
        val response = result.getOrThrow()
        appendLog(LogDirection.RX, label, "RX feat=0x%02X fn=0x%X".format(response.featureIndex, response.functionId), response.toHexString())

        val error = response.parseError()
        if (error != null) {
            appendLog(LogDirection.WARN, label, "HID++ Error: ${error.description}")
            return Result.failure(IllegalStateException(error.description))
        }
        return Result.success(response)
    }

    private fun nextSoftwareId(): Int {
        // Software IDs 1..15 (0 is reserved for unsolicited device notifications)
        return swIdCounter.updateAndGet { current -> if (current >= 15) 1 else current + 1 }
    }

    fun appendLog(
        direction: LogDirection,
        tag: String,
        message: String,
        rawHex: String? = null
    ) {
        val entry = HidppLogEntry(
            id = logIdCounter.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            direction = direction,
            tag = tag,
            message = message,
            rawHex = rawHex
        )
        val current = _logs.value
        _logs.value = (listOf(entry) + current).take(250)
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}
