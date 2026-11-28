package com.example.usb

import com.example.model.HidDescriptorInfo
import com.example.model.UsbDeviceSummary
import com.example.protocol.HidppPacket
import kotlinx.coroutines.flow.Flow

interface UsbTransport {
    fun listUsbDevices(): List<UsbDeviceSummary>

    suspend fun open(deviceKey: String, interfaceId: Int? = null): Result<OpenedInterfaceInfo>

    suspend fun sendAndReceive(
        packet: HidppPacket,
        timeoutMs: Int = 1500
    ): Result<HidppPacket>

    suspend fun close()

    val unsolicitedPackets: Flow<HidppPacket>
    val disconnectEvents: Flow<String>
}

data class OpenedInterfaceInfo(
    val device: UsbDeviceSummary,
    val claimedInterfaceId: Int,
    val outputModeLabel: String,
    val hidDescriptor: HidDescriptorInfo?
)
