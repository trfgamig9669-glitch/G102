package com.example.model

data class UsbEndpointSummary(
    val address: Int,
    val directionLabel: String,
    val isInput: Boolean,
    val transferTypeCode: Int,
    val transferTypeLabel: String,
    val maxPacketSize: Int,
    val intervalMs: Int
)

data class UsbInterfaceSummary(
    val id: Int,
    val alternateSetting: Int,
    val interfaceClass: Int,
    val interfaceSubclass: Int,
    val interfaceProtocol: Int,
    val classLabel: String,
    val isBootMouse: Boolean,
    val isHidppCandidate: Boolean,
    val endpoints: List<UsbEndpointSummary>,
    val hidDescriptor: HidDescriptorInfo? = null
)

data class HidDescriptorInfo(
    val rawHexPreview: String,
    val byteLength: Int,
    val usagePages: List<Int>,
    val hasVendorUsagePage: Boolean,
    val reportIds: List<Int>,
    val supportsShortReport10: Boolean,
    val supportsLongReport11: Boolean
)

data class UsbDeviceSummary(
    val deviceId: Int,
    val deviceKey: String,
    val vendorId: Int,
    val productId: Int,
    val manufacturerName: String?,
    val productName: String?,
    val serialNumber: String?,
    val deviceClass: Int,
    val deviceSubclass: Int,
    val deviceProtocol: Int,
    val hasPermission: Boolean,
    val isLogitechVendor: Boolean,
    val isKnownG102LightsyncPid: Boolean,
    val isLegacyG102ProdigyPid: Boolean,
    val interfaces: List<UsbInterfaceSummary>,
    val recommendedInterfaceId: Int?
) {
    val vidHex: String get() = "0x%04X".format(vendorId)
    val pidHex: String get() = "0x%04X".format(productId)
}

sealed interface ConnectionState {
    data object Disconnected : ConnectionState

    data class DeviceDetectedNeedsPermission(
        val device: UsbDeviceSummary
    ) : ConnectionState

    data class ConnectingHandshake(
        val device: UsbDeviceSummary,
        val stage: String
    ) : ConnectionState

    data class Connected(
        val device: UsbDeviceSummary,
        val claimedInterfaceId: Int,
        val readOnlyMode: Boolean,
        val protocolMajor: Int,
        val protocolMinor: Int,
        val deviceIndexUsed: Int
    ) : ConnectionState

    data class Error(
        val message: String,
        val device: UsbDeviceSummary? = null,
        val recoverable: Boolean = true
    ) : ConnectionState
}
