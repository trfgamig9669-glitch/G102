package com.example.protocol

data class HidppPacket(
    val reportId: Byte,
    val deviceIndex: Byte,
    val featureIndex: Int,
    val functionId: Int,
    val softwareId: Int,
    val params: ByteArray,
    val rawBytes: ByteArray
) {
    val isShort: Boolean get() = reportId == HidppConstants.REPORT_ID_SHORT
    val isLong: Boolean get() = reportId == HidppConstants.REPORT_ID_LONG

    val isHidpp20Error: Boolean
        get() = rawBytes.size >= 6 && rawBytes[2] == HidppConstants.HIDPP20_ERROR_TAG

    val isHidpp10Error: Boolean
        get() = rawBytes.size >= 6 && rawBytes[2] == HidppConstants.HIDPP10_ERROR_TAG

    fun parseError(): HidppError? {
        if (isHidpp20Error) {
            val origFeatureIdx = rawBytes[3].toInt() and 0xFF
            val origFuncSw = rawBytes[4].toInt() and 0xFF
            val errorCode = rawBytes[5].toInt() and 0xFF
            return HidppError(
                isHidpp20 = true,
                originalFeatureIndex = origFeatureIdx,
                originalFunctionId = (origFuncSw ushr 4) and 0x0F,
                softwareId = origFuncSw and 0x0F,
                errorCode = errorCode,
                description = HidppConstants.errorCodeMessage(errorCode)
            )
        }
        if (isHidpp10Error) {
            val errorCode = rawBytes[5].toInt() and 0xFF
            return HidppError(
                isHidpp20 = false,
                originalFeatureIndex = rawBytes[3].toInt() and 0xFF,
                originalFunctionId = 0,
                softwareId = 0,
                errorCode = errorCode,
                description = "HID++ 1.0 Error 0x%02X".format(errorCode)
            )
        }
        return null
    }

    fun toHexString(): String = rawBytes.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HidppPacket) return false
        return rawBytes.contentEquals(other.rawBytes)
    }

    override fun hashCode(): Int = rawBytes.contentHashCode()

    companion object {
        fun build(
            reportId: Byte = HidppConstants.REPORT_ID_LONG,
            deviceIndex: Byte = HidppConstants.DEVICE_INDEX_DIRECT_USB,
            featureIndex: Int,
            functionId: Int,
            softwareId: Int,
            params: ByteArray = byteArrayOf()
        ): HidppPacket {
            val totalLen = when (reportId) {
                HidppConstants.REPORT_ID_SHORT -> HidppConstants.SHORT_REPORT_LENGTH
                HidppConstants.REPORT_ID_VERY_LONG -> HidppConstants.VERY_LONG_REPORT_LENGTH
                else -> HidppConstants.LONG_REPORT_LENGTH
            }
            val bytes = ByteArray(totalLen)
            bytes[0] = reportId
            bytes[1] = deviceIndex
            bytes[2] = (featureIndex and 0xFF).toByte()
            bytes[3] = (((functionId and 0x0F) shl 4) or (softwareId and 0x0F)).toByte()
            val copyCount = minOf(params.size, totalLen - 4)
            System.arraycopy(params, 0, bytes, 4, copyCount)

            return HidppPacket(
                reportId = reportId,
                deviceIndex = deviceIndex,
                featureIndex = featureIndex and 0xFF,
                functionId = functionId and 0x0F,
                softwareId = softwareId and 0x0F,
                params = bytes.copyOfRange(4, totalLen),
                rawBytes = bytes
            )
        }

        fun parse(raw: ByteArray): HidppPacket? {
            if (raw.size < 6) return null
            val reportId = raw[0]
            if (reportId != HidppConstants.REPORT_ID_SHORT &&
                reportId != HidppConstants.REPORT_ID_LONG &&
                reportId != HidppConstants.REPORT_ID_VERY_LONG
            ) {
                return null
            }
            val featureIdx = raw[2].toInt() and 0xFF
            val funcSw = raw[3].toInt() and 0xFF
            return HidppPacket(
                reportId = reportId,
                deviceIndex = raw[1],
                featureIndex = featureIdx,
                functionId = (funcSw ushr 4) and 0x0F,
                softwareId = funcSw and 0x0F,
                params = raw.copyOfRange(4, raw.size),
                rawBytes = raw.copyOf()
            )
        }

        fun u16Be(high: Byte, low: Byte): Int {
            return ((high.toInt() and 0xFF) shl 8) or (low.toInt() and 0xFF)
        }
    }
}

data class HidppError(
    val isHidpp20: Boolean,
    val originalFeatureIndex: Int,
    val originalFunctionId: Int,
    val softwareId: Int,
    val errorCode: Int,
    val description: String
)
