package io.github.ih8legal.openfreebuds.protocol

/** CRC-16/XMODEM (poly 0x1021, init 0), as used by the Huawei SPP framing. */
object Crc16 {
    private val table =
        IntArray(256) { index ->
            var crc = index shl 8
            repeat(8) {
                crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1
            }
            crc and 0xFFFF
        }

    fun xmodem(data: ByteArray, offset: Int = 0, length: Int = data.size - offset): Int {
        var crc = 0
        for (i in offset until offset + length) {
            val index = ((crc shr 8) xor (data[i].toInt() and 0xFF)) and 0xFF
            crc = ((crc shl 8) and 0xFFFF) xor table[index]
        }
        return crc
    }
}
