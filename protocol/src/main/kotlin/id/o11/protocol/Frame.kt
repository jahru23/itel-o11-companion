package id.o11.protocol

/**
 * Our own generic frame format for the phone side of the link.
 *
 * Layout: [0x49 'I'][0x4F 'O'][version=1][type:u8][payloadLen:u16 LE][payload][crc16:u16 LE]
 * CRC covers version..payload.
 *
 * NOTE: This is the framing WE define between our app and our transport
 * abstraction. It is NOT yet known to be the TopStep wire format; the real
 * itel ISW-O11 frame format must be confirmed in REA phase 0 (GATT config +
 * HCI capture) before these bytes are sent to a real watch.
 */
class Frame(val type: Int, val payload: ByteArray) {
    override fun equals(other: Any?): Boolean =
        other is Frame && type == other.type && payload.contentEquals(other.payload)

    override fun hashCode(): Int = 31 * type + payload.contentHashCode()

    override fun toString(): String = "Frame(type=$type, payload=${payload.size}B)"

    companion object {
        const val MAGIC_0: Byte = 0x49 // 'I'
        const val MAGIC_1: Byte = 0x4F // 'O'
        const val VERSION: Byte = 1
        const val HEADER_SIZE: Int = 6
        const val CRC_SIZE: Int = 2
        const val MAX_PAYLOAD: Int = 4096

        fun encode(type: Int, payload: ByteArray = ByteArray(0)): ByteArray {
            require(payload.size <= MAX_PAYLOAD) { "payload too large: ${payload.size}" }
            val out = ByteArray(HEADER_SIZE + payload.size + CRC_SIZE)
            out[0] = MAGIC_0
            out[1] = MAGIC_1
            out[2] = VERSION
            out[3] = type.toByte()
            out[4] = (payload.size and 0xFF).toByte()
            out[5] = ((payload.size shr 8) and 0xFF).toByte()
            payload.copyInto(out, HEADER_SIZE)
            val crc = Crc16Modbus.crc(out, 2, 4 + payload.size)
            out[HEADER_SIZE + payload.size] = (crc and 0xFF).toByte()
            out[HEADER_SIZE + payload.size + 1] = ((crc shr 8) and 0xFF).toByte()
            return out
        }
    }
}

/** Streaming parser: tolerates split chunks, concatenated frames, garbage prefix, bad CRC. */
class FrameParser {
    private var buffer: ByteArray = ByteArray(0)
    var droppedFrames: Int = 0
        private set
    var skippedBytes: Int = 0
        private set

    fun feed(chunk: ByteArray): List<Frame> {
        if (chunk.isNotEmpty()) buffer += chunk
        val frames = mutableListOf<Frame>()
        while (buffer.size >= Frame.HEADER_SIZE) {
            if (buffer[0] != Frame.MAGIC_0 || buffer[1] != Frame.MAGIC_1) {
                buffer = buffer.copyOfRange(1, buffer.size)
                skippedBytes++
                continue
            }
            val len = (buffer[4].toInt() and 0xFF) or ((buffer[5].toInt() and 0xFF) shl 8)
            if (len > Frame.MAX_PAYLOAD) {
                buffer = buffer.copyOfRange(1, buffer.size)
                skippedBytes++
                droppedFrames++
                continue
            }
            val total = Frame.HEADER_SIZE + len + Frame.CRC_SIZE
            if (buffer.size < total) break
            val type = buffer[3].toInt() and 0xFF
            val expected = (buffer[Frame.HEADER_SIZE + len].toInt() and 0xFF) or
                ((buffer[Frame.HEADER_SIZE + len + 1].toInt() and 0xFF) shl 8)
            val actual = Crc16Modbus.crc(buffer, 2, 4 + len)
            val payload = buffer.copyOfRange(Frame.HEADER_SIZE, Frame.HEADER_SIZE + len)
            buffer = buffer.copyOfRange(total, buffer.size)
            if (actual != expected) {
                droppedFrames++
                continue
            }
            frames += Frame(type, payload)
        }
        return frames
    }
}
