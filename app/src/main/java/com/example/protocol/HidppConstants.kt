package com.example.protocol

object HidppConstants {
    const val LOGITECH_VENDOR_ID = 0x046D

    // Candidate USB Product IDs for Logitech G102 / G203 LIGHTSYNC Gen 2
    val CANDIDATE_G102_LIGHTSYNC_PIDS = setOf(0xC092, 0xC09D)

    // Gen 1 Prodigy PID (detected separately so user is warned if Gen 1 is attached)
    const val LEGACY_G102_PRODIGY_PID = 0xC084

    // HID++ Report IDs and lengths
    const val REPORT_ID_SHORT: Byte = 0x10
    const val REPORT_ID_LONG: Byte = 0x11
    const val REPORT_ID_VERY_LONG: Byte = 0x12

    const val SHORT_REPORT_LENGTH = 7
    const val LONG_REPORT_LENGTH = 20
    const val VERY_LONG_REPORT_LENGTH = 64

    // Device indices
    const val DEVICE_INDEX_DIRECT_USB: Byte = 0xFF.toByte()
    const val DEVICE_INDEX_WIRELESS_SLOT_1: Byte = 0x01

    // HID++ Error Sub-IDs
    const val HIDPP20_ERROR_TAG: Byte = 0xFF.toByte()
    const val HIDPP10_ERROR_TAG: Byte = 0x8F.toByte()

    // Standard HID++ 2.0 Feature IDs (16-bit)
    const val FEATURE_ROOT = 0x0000
    const val FEATURE_FEATURE_SET = 0x0001
    const val FEATURE_DEVICE_FW_VERSION = 0x0003
    const val FEATURE_DEVICE_NAME = 0x0005
    const val FEATURE_RESET = 0x0020
    const val FEATURE_BATTERY_STATUS = 0x1000
    const val FEATURE_UNIFIED_BATTERY = 0x1004
    const val FEATURE_REPROG_CONTROLS_V4 = 0x1B04
    const val FEATURE_ADJUSTABLE_DPI = 0x2201
    const val FEATURE_REPORT_RATE = 0x8060
    const val FEATURE_COLOR_LED_EFFECTS = 0x8070
    const val FEATURE_RGB_EFFECTS = 0x8071
    const val FEATURE_ONBOARD_PROFILES = 0x8100
    const val FEATURE_MOUSE_BUTTON_SPY = 0x8110

    // USB HID Class Control Transfer constants
    const val USB_HID_REQUEST_TYPE_OUT = 0x21 // Host->Device | Class | Interface
    const val USB_HID_REQUEST_TYPE_IN_IFACE = 0x81 // Device->Host | Standard | Interface
    const val USB_HID_SET_REPORT = 0x09
    const val USB_REQ_GET_DESCRIPTOR = 0x06
    const val USB_DESCRIPTOR_TYPE_HID_REPORT = 0x22

    fun featureName(featureId: Int): String = when (featureId) {
        FEATURE_ROOT -> "IRoot"
        FEATURE_FEATURE_SET -> "IFeatureSet"
        FEATURE_DEVICE_FW_VERSION -> "IFirmwareInfo"
        FEATURE_DEVICE_NAME -> "IDeviceTypeAndName"
        FEATURE_RESET -> "IReset"
        FEATURE_BATTERY_STATUS -> "IBatteryStatus"
        FEATURE_UNIFIED_BATTERY -> "IUnifiedBattery"
        FEATURE_REPROG_CONTROLS_V4 -> "IReprogControlsV4"
        FEATURE_ADJUSTABLE_DPI -> "IAdjustableDPI"
        FEATURE_REPORT_RATE -> "IReportRate"
        FEATURE_COLOR_LED_EFFECTS -> "IColorLedEffects"
        FEATURE_RGB_EFFECTS -> "IRgbEffects (LIGHTSYNC)"
        FEATURE_ONBOARD_PROFILES -> "IOnboardProfiles"
        FEATURE_MOUSE_BUTTON_SPY -> "IMouseButtonSpy"
        else -> "Feature 0x%04X".format(featureId)
    }

    fun errorCodeMessage(code: Int): String = when (code) {
        0x00 -> "No error"
        0x01 -> "ERR_UNKNOWN (0x01)"
        0x02 -> "ERR_INVALID_ARGUMENT (0x02)"
        0x03 -> "ERR_OUT_OF_RANGE (0x03)"
        0x04 -> "ERR_HARDWARE_ERROR (0x04)"
        0x05 -> "ERR_LOGITECH_INTERNAL (0x05)"
        0x06 -> "ERR_INVALID_FEATURE_INDEX (0x06)"
        0x07 -> "ERR_INVALID_FUNCTION_ID (0x07)"
        0x08 -> "ERR_BUSY (0x08)"
        0x09 -> "ERR_UNSUPPORTED (0x09)"
        else -> "ERR_CODE_0x%02X".format(code)
    }
}
