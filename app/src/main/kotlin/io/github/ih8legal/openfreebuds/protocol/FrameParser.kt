package io.github.ih8legal.openfreebuds.protocol

/**
 * Reassembles Huawei SPP frames from an arbitrary chunked byte stream and resynchronises
 * after garbage or a corrupted frame.
 */
class FrameParser {
    private var buffer = ByteArray(0)

    fun feed(chunk: ByteArray, count: Int = chunk.size): List<HuaweiPacket> {
        buffer += chunk.copyOf(count)
        val out = ArrayList<HuaweiPacket>()
        while (true) {
            val start = buffer.indexOfFirst { (it.toInt() and 0xFF) == HuaweiPacket.START }
            if (start < 0) {
                buffer = ByteArray(0)
                break
            }
            if (start > 0) buffer = buffer.copyOfRange(start, buffer.size)
            if (buffer.size < 4) break
            val length = ((buffer[1].toInt() and 0xFF) shl 8) or (buffer[2].toInt() and 0xFF)
            val total = length + 5
            if (length < 3 || buffer[3].toInt() != 0) {
                buffer = buffer.copyOfRange(1, buffer.size)
                continue
            }
            if (buffer.size < total) break
            val packet = HuaweiPacket.fromBytes(buffer.copyOf(total))
            if (packet == null) {
                // Bad checksum: this 0x5A was not a real frame start.
                buffer = buffer.copyOfRange(1, buffer.size)
                continue
            }
            out += packet
            buffer = buffer.copyOfRange(total, buffer.size)
        }
        return out
    }
}
