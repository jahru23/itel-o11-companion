package id.o11.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameCodecTest {
    @Test
    fun roundTrip() {
        val payload = "hello o11".toByteArray(Charsets.UTF_8)
        val encoded = Frame.encode(Command.SYNC_TIME.typeCode, payload)
        val frames = FrameParser().feed(encoded)
        assertEquals(1, frames.size)
        assertEquals(Command.SYNC_TIME.typeCode, frames[0].type)
        assertTrue(payload.contentEquals(frames[0].payload))
    }

    @Test
    fun splitByteByByte() {
        val encoded = Frame.encode(Command.GET_BATTERY.typeCode, byteArrayOf(1, 2, 3, 4))
        val parser = FrameParser()
        var frames: List<Frame> = emptyList()
        for (b in encoded) frames = parser.feed(byteArrayOf(b))
        assertEquals(1, frames.size)
        assertEquals(Command.GET_BATTERY.typeCode, frames[0].type)
    }

    @Test
    fun concatenatedFrames() {
        val a = Frame.encode(0x01, byteArrayOf(9))
        val b = Frame.encode(0x02, byteArrayOf(8, 8))
        val frames = FrameParser().feed(a + b)
        assertEquals(2, frames.size)
        assertEquals(0x01, frames[0].type)
        assertEquals(0x02, frames[1].type)
    }

    @Test
    fun corruptedCrcDropped() {
        val encoded = Frame.encode(0x10, byteArrayOf(1, 2, 3))
        encoded[encoded.size - 1] = (encoded[encoded.size - 1].toInt() xor 0xFF).toByte()
        val parser = FrameParser()
        val frames = parser.feed(encoded)
        assertTrue(frames.isEmpty())
        assertEquals(1, parser.droppedFrames)
    }

    @Test
    fun garbagePrefixResync() {
        val encoded = Frame.encode(0x20, "ping".toByteArray(Charsets.UTF_8))
        val parser = FrameParser()
        val frames = parser.feed(byteArrayOf(0x00, 0x13, 0x37) + encoded)
        assertEquals(1, frames.size)
        assertEquals(0x20, frames[0].type)
        assertTrue(parser.skippedBytes >= 3)
    }

    @Test
    fun emptyPayloadFrame() {
        val frames = FrameParser().feed(Frame.encode(0x03))
        assertEquals(1, frames.size)
        assertEquals(0, frames[0].payload.size)
    }
}
