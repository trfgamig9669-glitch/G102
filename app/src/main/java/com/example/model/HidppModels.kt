package com.example.model

enum class FeatureSupportStatus {
    UNKNOWN,
    SUPPORTED,
    UNSUPPORTED
}

data class HidppFeature(
    val featureId: Int,
    val featureIndex: Int,
    val name: String,
    val version: Int,
    val isObsolete: Boolean,
    val isHidden: Boolean,
    val isInternal: Boolean
) {
    val featureIdHex: String get() = "0x%04X".format(featureId)
    val featureIndexHex: String get() = "0x%02X".format(featureIndex)
}

data class HidppFirmwareEntity(
    val entityIndex: Int,
    val typeLabel: String,
    val prefix: String,
    val version: String,
    val build: Int,
    val isActive: Boolean,
    val transportPid: Int
)

data class HidppDeviceInfo(
    val hardwareName: String?,
    val deviceTypeLabel: String?,
    val unitIdHex: String?,
    val modelIdHex: String?,
    val entityCount: Int,
    val entities: List<HidppFirmwareEntity>
)

data class DpiConfigState(
    val supportStatus: FeatureSupportStatus = FeatureSupportStatus.UNKNOWN,
    val featureVersion: Int? = null,
    val sensorCount: Int = 0,
    val minDpi: Int? = null,
    val maxDpi: Int? = null,
    val stepDpi: Int? = null,
    val discreteDpiValues: List<Int> = emptyList(),
    val currentDpi: Int? = null,
    val defaultDpi: Int? = null,
    val pendingWrite: Boolean = false,
    val lastVerifiedMessage: String? = null
)

enum class RgbEffectMode(val label: String, val description: String) {
    OFF("Off", "Turn off all LIGHTSYNC LEDs"),
    STATIC("Static Color", "Solid constant RGB color across LEDs"),
    BREATHING("Breathing", "Smooth pulsing fade in and out"),
    COLOR_CYCLE("Color Cycle", "Continuous spectrum transition")
}

data class RgbConfigState(
    val supportStatus: FeatureSupportStatus = FeatureSupportStatus.UNKNOWN,
    val activeFeatureId: Int? = null, // 0x8071 or 0x8070
    val featureVersion: Int? = null,
    val zoneOrClusterCount: Int = 0,
    val selectedMode: RgbEffectMode = RgbEffectMode.STATIC,
    val red: Int = 0,
    val green: Int = 229,
    val blue: Int = 255,
    val speedMs: Int = 4000,
    val brightnessPercent: Int = 100,
    val pendingWrite: Boolean = false,
    val lastVerifiedMessage: String? = null
)

data class PollingRateState(
    val supportStatus: FeatureSupportStatus = FeatureSupportStatus.UNKNOWN,
    val featureVersion: Int? = null,
    val supportedIntervalsMs: List<Int> = emptyList(),
    val currentIntervalMs: Int? = null,
    val pendingWrite: Boolean = false,
    val requiresHostModeHint: Boolean = false,
    val lastVerifiedMessage: String? = null
) {
    val supportedRatesHz: List<Int>
        get() = supportedIntervalsMs.filter { it > 0 }.map { 1000 / it }.sorted()
    val currentRateHz: Int?
        get() = currentIntervalMs?.takeIf { it > 0 }?.let { 1000 / it }
}

data class ButtonControlInfo(
    val controlIndex: Int,
    val cid: Int,
    val taskId: Int,
    val isMouseButton: Boolean,
    val isDivertable: Boolean,
    val isPersistable: Boolean,
    val isRemappable: Boolean,
    val isTemporarilyDiverted: Boolean = false,
    val mappedTargetCid: Int? = null,
    val rawFlags: Int
) {
    val cidHex: String get() = "0x%04X".format(cid)
    val taskIdHex: String get() = "0x%04X".format(taskId)
    val defaultName: String
        get() = when (cid) {
            0x0050 -> "Left Click (Primary)"
            0x0051 -> "Right Click (Secondary)"
            0x0052 -> "Middle Click (Wheel)"
            0x0053 -> "Back (Side 4)"
            0x0056 -> "Forward (Side 5)"
            0x00FD -> "DPI Cycle Button"
            else -> "Control $cidHex"
        }
}

data class ButtonsState(
    val supportStatus: FeatureSupportStatus = FeatureSupportStatus.UNKNOWN,
    val featureVersion: Int? = null,
    val controls: List<ButtonControlInfo> = emptyList(),
    val pendingWrite: Boolean = false,
    val lastVerifiedMessage: String? = null
)

data class OnboardProfileState(
    val supportStatus: FeatureSupportStatus = FeatureSupportStatus.UNKNOWN,
    val featureVersion: Int? = null,
    val profileCount: Int = 0,
    val dpiPresetCountPerProfile: Int = 0,
    val activeMode: Int? = null, // 1 = Onboard, 2 = Host
    val currentProfileIndex: Int? = null,
    val lastVerifiedMessage: String? = null
) {
    val modeLabel: String
        get() = when (activeMode) {
            1 -> "Onboard Memory Mode"
            2 -> "Host Software Mode"
            null -> "Unknown"
            else -> "Mode 0x%02X".format(activeMode)
        }
}

enum class LogDirection { TX, RX, INFO, WARN, ERROR }

data class HidppLogEntry(
    val id: Long,
    val timestampMs: Long,
    val direction: LogDirection,
    val tag: String,
    val message: String,
    val rawHex: String? = null
)

data class SavedProfilePreset(
    val id: String,
    val name: String,
    val dpi: Int,
    val pollingRateHz: Int,
    val rgbMode: RgbEffectMode,
    val red: Int,
    val green: Int,
    val blue: Int,
    val speedMs: Int,
    val brightnessPercent: Int
)
