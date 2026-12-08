package io.github.ih8legal.openfreebuds.protocol

import java.io.ByteArrayOutputStream

/**
 * One Huawei SPP packet: a two byte command id followed by TLV parameters.
 *
 * Wire layout: `5A | len(2, big endian) | 00 | command(2) | (type, length, value)* | crc16(2)`,
 * where `len` counts the `00` byte plus the body. Port of `HuaweiSppPackage` from OpenFreebuds.
 *
 * @param expectedResponse command id of the reply to wait for, or null to fire and forget.
 */
class HuaweiPacket(
    val command: Int,
    entries: List<Pair<Int, ByteArray>> = emptyList(),
    val expectedResponse: Int? = null,
) {
    val params: Map<Int, ByteArray> = LinkedHashMap<Int, ByteArray>().apply { entries.forEach { put(it.first, it.second) } }

    /** First parameter present among [types], or an empty array. */
    fun find(vararg types: Int): ByteArray {
        for (type in types) params[type]?.let { return it }
        return EMPTY
    }

    fun has(type: Int): Boolean = params.containsKey(type)

    fun toBytes(): ByteArray {
        val body = ByteArrayOutputStream()
        body.write(command shr 8)
        body.write(command and 0xFF)
        for ((type, value) in params) {
            require(value.size <= 0xFF) { "parameter $type too long" }
            body.write(type)
            body.write(value.size)
            body.write(value)
        }
        val bodyBytes = body.toByteArray()
        val length = bodyBytes.size + 1
        val frame = ByteArrayOutputStream()
        frame.write(START)
        frame.write(length shr 8)
        frame.write(length and 0xFF)
        frame.write(0)
        frame.write(bodyBytes)
        val withoutCrc = frame.toByteArray()
        val crc = Crc16.xmodem(withoutCrc)
        return withoutCrc + byteArrayOf((crc shr 8).toByte(), crc.toByte())
    }

    override fun toString(): String =
        buildString {
            append("cmd=").append("%04x".format(command))
            for ((type, value) in params) append(" p$type=").append(value.toHex())
        }

    companion object {
        const val START = 0x5A
        val EMPTY = ByteArray(0)

        /** Request that waits for a reply with the same command id. */
        fun change(command: Int, vararg params: Pair<Int, Any>) = HuaweiPacket(command, params.map { it.first to toBytes(it.second) }, command)

        /** Request that does not wait for any reply. */
        fun changeNoWait(command: Int, vararg params: Pair<Int, Any>) = HuaweiPacket(command, params.map { it.first to toBytes(it.second) }, null)

        /** Read request: the listed parameter types are sent empty. */
        fun read(command: Int, vararg types: Int) = HuaweiPacket(command, types.map { it to EMPTY }, command)

        /** Notification/response as sent by the device (used in tests). */
        fun response(command: Int, vararg params: Pair<Int, Any>) = HuaweiPacket(command, params.map { it.first to toBytes(it.second) })

        private fun toBytes(value: Any): ByteArray =
            when (value) {
                is ByteArray -> value
                is Int -> byteArrayOf(value.toByte())
                is String -> value.toByteArray(Charsets.UTF_8)
                else -> error("unsupported parameter value $value")
            }

        /**
         * Parse one complete frame. Returns null when the frame is malformed or, with [validateChecksum],
         * when the CRC does not match.
         */
        fun fromBytes(data: ByteArray, validateChecksum: Boolean = true): HuaweiPacket? {
            if (data.size < 8 || (data[0].toInt() and 0xFF) != START || data[3].toInt() != 0) return null
            val length = ((data[1].toInt() and 0xFF) shl 8) or (data[2].toInt() and 0xFF)
            if (data.size < length + 5) return null
            if (validateChecksum) {
                val expected = Crc16.xmodem(data, 0, length + 3)
                val actual = ((data[length + 3].toInt() and 0xFF) shl 8) or (data[length + 4].toInt() and 0xFF)
                if (expected != actual) return null
            }
            val command = ((data[4].toInt() and 0xFF) shl 8) or (data[5].toInt() and 0xFF)
            val parsed = ArrayList<Pair<Int, ByteArray>>()
            var position = 6
            val end = length + 3
            while (position + 2 <= end) {
                val type = data[position].toInt() and 0xFF
                val size = data[position + 1].toInt() and 0xFF
                if (position + 2 + size > end) break
                parsed += type to data.copyOfRange(position + 2, position + 2 + size)
                position += size + 2
            }
            return HuaweiPacket(command, parsed)
        }
    }
}

fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

fun String.hexToBytes(): ByteArray {
    require(length % 2 == 0) { "odd hex length" }
    return ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
