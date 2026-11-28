package com.example.protocol

import com.example.model.HidDescriptorInfo

/**
 * Lightweight USB HID Report Descriptor parser.
 * Scans short HID items for Usage Page (0x04 / Global) and Report ID (0x84 / Global)
 * to verify whether an interface exposes Logitech Vendor Usage Pages (0xFF00..0xFFFF)
 * and HID++ Report IDs (0x10 / 0x11).
 */
object HidReportDescriptorParser {

    fun parse(bytes: ByteArray): HidDescriptorInfo {
        val usagePages = mutableListOf<Int>()
        val reportIds = mutableListOf<Int>()

        var idx = 0
        while (idx < bytes.size) {
            val prefix = bytes[idx].toInt() and 0xFF
            if (prefix == 0xFE) {
                // Long item: bSize at idx+1, bLongItemTag at idx+2
                if (idx + 2 >= bytes.size) break
                val dataSize = bytes[idx + 1].toInt() and 0xFF
                idx += 3 + dataSize
                continue
            }

            val sizeCode = prefix and 0x03
            val dataLen = when (sizeCode) {
                0 -> 0
                1 -> 1
                2 -> 2
                else -> 4
            }
            val itemType = (prefix ushr 2) and 0x03 // 0=Main, 1=Global, 2=Local
            val itemTag = (prefix ushr 4) and 0x0F

            if (idx + 1 + dataLen > bytes.size) break

            val value = readLittleEndianValue(bytes, idx + 1, dataLen)
            if (itemType == 1) { // Global item
                when (itemTag) {
                    0x00 -> if (value !in usagePages) usagePages.add(value) // Usage Page
                    0x08 -> if (value !in reportIds) reportIds.add(value) // Report ID
                }
            }
            idx += 1 + dataLen
        }

        val previewLen = minOf(bytes.size, 64)
        val previewHex = bytes.take(previewLen).joinToString(" ") { "%02X".format(it.toInt() and 0xFF) } +
            if (bytes.size > previewLen) " … (+${bytes.size - previewLen}B)" else ""

        return HidDescriptorInfo(
            rawHexPreview = previewHex,
            byteLength = bytes.size,
            usagePages = usagePages,
            hasVendorUsagePage = usagePages.any { it in 0xFF00..0xFFFF },
            reportIds = reportIds,
            supportsShortReport10 = 0x10 in reportIds,
            supportsLongReport11 = 0x11 in reportIds
        )
    }

    private fun readLittleEndianValue(bytes: ByteArray, offset: Int, len: Int): Int {
        var result = 0
        for (i in 0 until len) {
            result = result or ((bytes[offset + i].toInt() and 0xFF) shl (8 * i))
        }
        return result
    }
}
