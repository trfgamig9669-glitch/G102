package com.example.protocol

import com.example.model.ButtonControlInfo
import com.example.model.HidppFeature
import com.example.model.HidppFirmwareEntity
import com.example.model.RgbEffectMode

/**
 * Pure Kotlin encoder/decoder functions for Logitech HID++ 2.0 features.
 * Every packet layout matches the Logitech HID++ 2.0 Feature Access Protocol
 * used by libratbag, Solaar, g203-led, and g102-lightsync-control.
 */
object HidppProtocolCodec {

    // -------------------------------------------------------------------------
    // 0x0000 IRoot
    // -------------------------------------------------------------------------
    fun buildRootPing(
        deviceIndex: Byte = HidppConstants.DEVICE_INDEX_DIRECT_USB,
        softwareId: Int,
        pingData: Byte = 0x5A
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = 0x00,
        functionId = 0x01,
        softwareId = softwareId,
        params = byteArrayOf(0x00, 0x00, pingData)
    )

    data class RootPingResult(
        val protocolMajor: Int,
        val protocolMinor: Int,
        val echoedPingData: Byte
    )

    fun parseRootPing(response: HidppPacket): RootPingResult? {
        if (response.params.size < 3) return null
        return RootPingResult(
            protocolMajor = response.params[0].toInt() and 0xFF,
            protocolMinor = response.params[1].toInt() and 0xFF,
            echoedPingData = response.params[2]
        )
    }

    fun buildRootGetFeature(
        deviceIndex: Byte = HidppConstants.DEVICE_INDEX_DIRECT_USB,
        softwareId: Int,
        featureId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = 0x00,
        functionId = 0x00,
        softwareId = softwareId,
        params = byteArrayOf(
            ((featureId ushr 8) and 0xFF).toByte(),
            (featureId and 0xFF).toByte(),
            0x00
        )
    )

    data class FeatureLookupResult(
        val featureIndex: Int,
        val featureTypeFlags: Int,
        val featureVersion: Int
    ) {
        val isPresent: Boolean get() = featureIndex != 0
    }

    fun parseRootGetFeature(response: HidppPacket): FeatureLookupResult? {
        if (response.params.size < 3) return null
        return FeatureLookupResult(
            featureIndex = response.params[0].toInt() and 0xFF,
            featureTypeFlags = response.params[1].toInt() and 0xFF,
            featureVersion = response.params[2].toInt() and 0xFF
        )
    }

    // -------------------------------------------------------------------------
    // 0x0001 IFeatureSet
    // -------------------------------------------------------------------------
    fun buildFeatureSetGetCount(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x00,
        softwareId = softwareId
    )

    fun parseFeatureSetCount(response: HidppPacket): Int? {
        if (response.params.isEmpty()) return null
        return response.params[0].toInt() and 0xFF
    }

    fun buildFeatureSetGetFeatureId(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        tableIndex: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x01,
        softwareId = softwareId,
        params = byteArrayOf((tableIndex and 0xFF).toByte())
    )

    fun parseFeatureSetEntry(tableIndex: Int, response: HidppPacket): HidppFeature? {
        if (response.params.size < 4) return null
        val featureId = HidppPacket.u16Be(response.params[0], response.params[1])
        val typeFlags = response.params[2].toInt() and 0xFF
        val version = response.params[3].toInt() and 0xFF
        return HidppFeature(
            featureId = featureId,
            featureIndex = tableIndex,
            name = HidppConstants.featureName(featureId),
            version = version,
            isObsolete = (typeFlags and 0x80) != 0,
            isHidden = (typeFlags and 0x40) != 0,
            isInternal = (typeFlags and 0x20) != 0
        )
    }

    // -------------------------------------------------------------------------
    // 0x0003 IFirmwareInfo
    // -------------------------------------------------------------------------
    fun buildGetDeviceInfo(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x00,
        softwareId = softwareId
    )

    data class RawDeviceInfo(
        val entityCount: Int,
        val unitIdHex: String,
        val modelIdHex: String
    )

    fun parseDeviceInfo(response: HidppPacket): RawDeviceInfo? {
        if (response.params.size < 13) return null
        val entityCount = response.params[0].toInt() and 0xFF
        val unitId = (1..4).joinToString("") { "%02X".format(response.params[it].toInt() and 0xFF) }
        val modelId = (7..12).joinToString("") { "%02X".format(response.params[it].toInt() and 0xFF) }
        return RawDeviceInfo(
            entityCount = entityCount,
            unitIdHex = unitId,
            modelIdHex = modelId
        )
    }

    fun buildGetFwInfo(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        entityIndex: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x01,
        softwareId = softwareId,
        params = byteArrayOf((entityIndex and 0xFF).toByte())
    )

    fun parseFwInfo(entityIndex: Int, response: HidppPacket): HidppFirmwareEntity? {
        if (response.params.size < 11) return null
        val typeCode = response.params[0].toInt() and 0x0F
        val typeLabel = when (typeCode) {
            0 -> "Main Application Firmware"
            1 -> "Bootloader"
            2 -> "Hardware"
            3 -> "Touchpad"
            4 -> "Optical Sensor"
            5 -> "SoftDevice"
            else -> "Entity ($typeCode)"
        }
        val prefixBytes = response.params.copyOfRange(1, 4)
        val prefix = prefixBytes
            .takeWhile { it != 0.toByte() }
            .map { it.toInt().toChar() }
            .joinToString("")
            .ifBlank { "FW" }
        val rev = "%02X.%02X".format(
            response.params[4].toInt() and 0xFF,
            response.params[5].toInt() and 0xFF
        )
        val build = HidppPacket.u16Be(response.params[6], response.params[7])
        val active = (response.params[8].toInt() and 0x01) != 0
        val transportPid = HidppPacket.u16Be(response.params[9], response.params[10])
        return HidppFirmwareEntity(
            entityIndex = entityIndex,
            typeLabel = typeLabel,
            prefix = prefix,
            version = rev,
            build = build,
            isActive = active,
            transportPid = transportPid
        )
    }

    // -------------------------------------------------------------------------
    // 0x0005 IDeviceTypeAndName
    // -------------------------------------------------------------------------
    fun buildGetDeviceNameCount(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x00,
        softwareId = softwareId
    )

    fun parseDeviceNameCount(response: HidppPacket): Int? {
        if (response.params.isEmpty()) return null
        return response.params[0].toInt() and 0xFF
    }

    fun buildGetDeviceNameChunk(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        charOffset: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x01,
        softwareId = softwareId,
        params = byteArrayOf((charOffset and 0xFF).toByte())
    )

    fun parseDeviceNameChunk(response: HidppPacket): String {
        val bytes = response.params.takeWhile { it != 0.toByte() }.toByteArray()
        return bytes.decodeToString()
    }

    fun buildGetDeviceType(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x02,
        softwareId = softwareId
    )

    fun parseDeviceType(response: HidppPacket): String? {
        if (response.params.isEmpty()) return null
        return when (response.params[0].toInt() and 0xFF) {
            0 -> "Keyboard"
            1 -> "Remote Control"
            2 -> "Numpad"
            3 -> "Mouse"
            4 -> "Touchpad"
            5 -> "Trackball"
            6 -> "Presenter"
            7 -> "Receiver"
            else -> "Type ${response.params[0].toInt() and 0xFF}"
        }
    }

    // -------------------------------------------------------------------------
    // 0x2201 IAdjustableDPI
    // -------------------------------------------------------------------------
    fun buildGetSensorCount(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x00,
        softwareId = softwareId
    )

    fun parseSensorCount(response: HidppPacket): Int? {
        if (response.params.isEmpty()) return null
        return response.params[0].toInt() and 0xFF
    }

    fun buildGetSensorDpiList(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        sensorIndex: Int = 0
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x01,
        softwareId = softwareId,
        params = byteArrayOf((sensorIndex and 0xFF).toByte())
    )

    data class DpiListResult(
        val minDpi: Int?,
        val maxDpi: Int?,
        val stepDpi: Int?,
        val discreteValues: List<Int>
    )

    fun parseSensorDpiList(response: HidppPacket): DpiListResult? {
        if (response.params.size < 3) return null
        // params[0] is sensorIndex; DPI words begin at params[1]
        val words = mutableListOf<Int>()
        var offset = 1
        while (offset + 1 < response.params.size) {
            val word = HidppPacket.u16Be(response.params[offset], response.params[offset + 1])
            if (word == 0) break
            words.add(word)
            offset += 2
        }
        val stepWordIndex = words.indexOfFirst { (it and 0xE000) == 0xE000 }
        return if (stepWordIndex > 0 && stepWordIndex + 1 < words.size) {
            val minDpi = words[stepWordIndex - 1]
            val stepDpi = words[stepWordIndex] - 0xE000
            val maxDpi = words[stepWordIndex + 1]
            DpiListResult(
                minDpi = minDpi,
                maxDpi = maxDpi,
                stepDpi = stepDpi.coerceAtLeast(1),
                discreteValues = emptyList()
            )
        } else {
            val validDiscrete = words.filter { (it and 0xE000) == 0 && it > 0 }
            DpiListResult(
                minDpi = validDiscrete.minOrNull(),
                maxDpi = validDiscrete.maxOrNull(),
                stepDpi = null,
                discreteValues = validDiscrete
            )
        }
    }

    fun buildGetSensorDpi(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        sensorIndex: Int = 0
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x02,
        softwareId = softwareId,
        params = byteArrayOf((sensorIndex and 0xFF).toByte())
    )

    data class CurrentDpiResult(
        val currentDpi: Int,
        val defaultDpi: Int?
    )

    fun parseSensorDpi(response: HidppPacket): CurrentDpiResult? {
        if (response.params.size < 3) return null
        val current = HidppPacket.u16Be(response.params[1], response.params[2])
        val default = if (response.params.size >= 5) {
            HidppPacket.u16Be(response.params[3], response.params[4]).takeIf { it > 0 }
        } else null
        return CurrentDpiResult(currentDpi = current, defaultDpi = default)
    }

    fun buildSetSensorDpi(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        sensorIndex: Int = 0,
        dpi: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x03,
        softwareId = softwareId,
        params = byteArrayOf(
            (sensorIndex and 0xFF).toByte(),
            ((dpi ushr 8) and 0xFF).toByte(),
            (dpi and 0xFF).toByte()
        )
    )

    // -------------------------------------------------------------------------
    // 0x8060 IReportRate
    // -------------------------------------------------------------------------
    fun buildGetReportRateList(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x00,
        softwareId = softwareId
    )

    fun parseReportRateList(response: HidppPacket): List<Int> {
        if (response.params.isEmpty()) return emptyList()
        val mask = response.params[0].toInt() and 0xFF
        val intervals = mutableListOf<Int>()
        for (bit in 0..7) {
            if ((mask and (1 shl bit)) != 0) {
                intervals.add(bit + 1) // bit 0 -> 1ms (1000Hz), bit 1 -> 2ms (500Hz), bit 3 -> 4ms (250Hz), bit 7 -> 8ms (125Hz)
            }
        }
        return intervals
    }

    fun buildGetReportRate(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x01,
        softwareId = softwareId
    )

    fun parseReportRate(response: HidppPacket): Int? {
        if (response.params.isEmpty()) return null
        return response.params[0].toInt() and 0xFF
    }

    fun buildSetReportRate(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        intervalMs: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x02,
        softwareId = softwareId,
        params = byteArrayOf((intervalMs and 0xFF).toByte())
    )

    // -------------------------------------------------------------------------
    // 0x8070 IColorLedEffects & 0x8071 IRgbEffects (LIGHTSYNC)
    // -------------------------------------------------------------------------
    fun buildRgbGetInfo(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x00,
        softwareId = softwareId
    )

    fun parseRgbZoneOrClusterCount(response: HidppPacket): Int? {
        if (response.params.isEmpty()) return null
        return response.params[0].toInt() and 0xFF
    }

    /**
     * 0x8071 fn 0x05: Switch RGB controller into software effect control mode
     * when required by LIGHTSYNC firmware (e.g., G102/G203 LIGHTSYNC).
     */
    fun buildRgb8071SoftwareControl(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        enable: Boolean = true
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x05,
        softwareId = softwareId,
        params = if (enable) byteArrayOf(0x01, 0x03, 0x05) else byteArrayOf(0x00, 0x00, 0x00)
    )

    /**
     * 0x8070 fn 0x03 setZoneEffect:
     * params[0] = zoneIdx, params[1] = effectId (0=Off, 1=Fixed, 2=Pulse/Breathing, 3=Cycle)
     * Fixed (1): [zone, 0x01, R, G, B, 0x02]
     * Breathing (2): [zone, 0x02, R, G, B, periodHi, periodLo, 0x00, brightness]
     * Cycle (3): [zone, 0x03, 0, 0, 0, 0, 0, periodHi, periodLo, brightness]
     */
    fun buildColorLed8070SetEffect(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        zoneIndex: Int,
        mode: RgbEffectMode,
        red: Int,
        green: Int,
        blue: Int,
        speedMs: Int,
        brightnessPercent: Int
    ): HidppPacket {
        val period = speedMs.coerceIn(1000, 20000)
        val periodHi = ((period ushr 8) and 0xFF).toByte()
        val periodLo = (period and 0xFF).toByte()
        val brightness = brightnessPercent.coerceIn(1, 100).toByte()
        val r = red.coerceIn(0, 255).toByte()
        val g = green.coerceIn(0, 255).toByte()
        val b = blue.coerceIn(0, 255).toByte()

        val params = when (mode) {
            RgbEffectMode.OFF -> byteArrayOf(zoneIndex.toByte(), 0x00)
            RgbEffectMode.STATIC -> byteArrayOf(zoneIndex.toByte(), 0x01, r, g, b, 0x02)
            RgbEffectMode.BREATHING -> byteArrayOf(
                zoneIndex.toByte(), 0x02, r, g, b, periodHi, periodLo, 0x00, brightness
            )
            RgbEffectMode.COLOR_CYCLE -> byteArrayOf(
                zoneIndex.toByte(), 0x03, 0x00, 0x00, 0x00, 0x00, 0x00, periodHi, periodLo, brightness
            )
        }
        return HidppPacket.build(
            reportId = HidppConstants.REPORT_ID_LONG,
            deviceIndex = deviceIndex,
            featureIndex = featureIndex,
            functionId = 0x03,
            softwareId = softwareId,
            params = params
        )
    }

    /**
     * 0x8071 fn 0x01 setClusterEffect:
     * Applies cluster-wide RGB effect on LIGHTSYNC `0x8071` firmware.
     */
    fun buildRgb8071SetClusterEffect(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        clusterIndex: Int = 0x00,
        mode: RgbEffectMode,
        red: Int,
        green: Int,
        blue: Int,
        speedMs: Int,
        brightnessPercent: Int
    ): HidppPacket {
        val period = speedMs.coerceIn(1000, 20000)
        val periodHi = ((period ushr 8) and 0xFF).toByte()
        val periodLo = (period and 0xFF).toByte()
        val brightness = brightnessPercent.coerceIn(1, 100).toByte()
        val r = red.coerceIn(0, 255).toByte()
        val g = green.coerceIn(0, 255).toByte()
        val b = blue.coerceIn(0, 255).toByte()

        val params = when (mode) {
            RgbEffectMode.OFF -> byteArrayOf(clusterIndex.toByte(), 0x00)
            RgbEffectMode.STATIC -> byteArrayOf(clusterIndex.toByte(), 0x01, r, g, b, 0x02)
            RgbEffectMode.COLOR_CYCLE -> byteArrayOf(
                clusterIndex.toByte(), 0x02, 0x00, 0x00, 0x00, 0x00, 0x00, periodHi, periodLo, brightness
            )
            RgbEffectMode.BREATHING -> byteArrayOf(
                clusterIndex.toByte(), 0x03, r, g, b, periodHi, periodLo, 0x00, brightness
            )
        }
        return HidppPacket.build(
            reportId = HidppConstants.REPORT_ID_LONG,
            deviceIndex = deviceIndex,
            featureIndex = featureIndex,
            functionId = 0x01,
            softwareId = softwareId,
            params = params
        )
    }

    // -------------------------------------------------------------------------
    // 0x1B04 IReprogControlsV4
    // -------------------------------------------------------------------------
    fun buildReprogGetCount(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x00,
        softwareId = softwareId
    )

    fun parseReprogCount(response: HidppPacket): Int? {
        if (response.params.isEmpty()) return null
        return response.params[0].toInt() and 0xFF
    }

    fun buildReprogGetCidInfo(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        controlIndex: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x01,
        softwareId = softwareId,
        params = byteArrayOf((controlIndex and 0xFF).toByte())
    )

    fun parseReprogCidInfo(controlIndex: Int, response: HidppPacket): ButtonControlInfo? {
        if (response.params.size < 5) return null
        val cid = HidppPacket.u16Be(response.params[0], response.params[1])
        val tid = HidppPacket.u16Be(response.params[2], response.params[3])
        val flags = response.params[4].toInt() and 0xFF
        val additionalFlags = if (response.params.size >= 9) response.params[8].toInt() and 0xFF else 0
        return ButtonControlInfo(
            controlIndex = controlIndex,
            cid = cid,
            taskId = tid,
            isMouseButton = (flags and 0x01) != 0,
            isDivertable = (flags and 0x20) != 0,
            isPersistable = (flags and 0x40) != 0,
            isRemappable = (flags and 0x20) != 0 || (flags and 0x40) != 0 || (additionalFlags and 0x01) != 0,
            rawFlags = flags
        )
    }

    fun buildReprogSetCidReporting(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        cid: Int,
        flags: Int,
        remapTargetCid: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x03,
        softwareId = softwareId,
        params = byteArrayOf(
            ((cid ushr 8) and 0xFF).toByte(),
            (cid and 0xFF).toByte(),
            (flags and 0xFF).toByte(),
            ((remapTargetCid ushr 8) and 0xFF).toByte(),
            (remapTargetCid and 0xFF).toByte()
        )
    )

    // -------------------------------------------------------------------------
    // 0x8100 IOnboardProfiles
    // -------------------------------------------------------------------------
    fun buildOnboardGetDescription(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x00,
        softwareId = softwareId
    )

    data class OnboardDescription(
        val profileCount: Int,
        val dpiPresetCount: Int
    )

    fun parseOnboardDescription(response: HidppPacket): OnboardDescription? {
        if (response.params.size < 6) return null
        return OnboardDescription(
            profileCount = response.params[4].toInt() and 0xFF,
            dpiPresetCount = response.params[5].toInt() and 0xFF
        )
    }

    fun buildOnboardGetMode(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x02,
        softwareId = softwareId
    )

    fun parseOnboardMode(response: HidppPacket): Int? {
        if (response.params.isEmpty()) return null
        return response.params[0].toInt() and 0xFF
    }

    fun buildOnboardSetMode(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        mode: Int // 1 = Onboard, 2 = Host
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x01,
        softwareId = softwareId,
        params = byteArrayOf((mode and 0xFF).toByte())
    )

    fun buildOnboardGetCurrentProfile(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x04,
        softwareId = softwareId
    )

    fun parseOnboardCurrentProfile(response: HidppPacket): Int? {
        if (response.params.size < 2) return null
        return HidppPacket.u16Be(response.params[0], response.params[1])
    }

    fun buildOnboardSetCurrentProfile(
        deviceIndex: Byte,
        featureIndex: Int,
        softwareId: Int,
        profileAddress: Int
    ): HidppPacket = HidppPacket.build(
        reportId = HidppConstants.REPORT_ID_LONG,
        deviceIndex = deviceIndex,
        featureIndex = featureIndex,
        functionId = 0x03,
        softwareId = softwareId,
        params = byteArrayOf(
            ((profileAddress ushr 8) and 0xFF).toByte(),
            (profileAddress and 0xFF).toByte()
        )
    )
}
