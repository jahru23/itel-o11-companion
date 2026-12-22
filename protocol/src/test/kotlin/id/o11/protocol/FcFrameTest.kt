package id.o11.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FcFrameTest {
    @Test
    fun crcArcCheckValue() {
        // CRC-16/ARC check value for ASCII "123456789".
        assertEquals(0xBB3D, FcCrc16.crc("123456789".toByteArray(Charsets.US_ASCII)))
    }

    @Test
    fun encodeBindAuthHeader() {
        val packet = FcAuth.bindRequest("o11-test-user")
        val bytes = FcFrame.encode(packet, seq = 0)
        assertEquals(8 + 37, bytes.size) // header + (cmd,0,key,len2 + 32 payload)
        assertEquals(0xAB.toByte(), bytes[0])
        assertEquals(0, bytes[1].toInt())
        assertEquals(37, ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF))
        assertEquals(3, bytes[8].toInt())
        assertEquals(0, bytes[9].toInt())
        assertEquals(17, bytes[10].toInt())
        assertEquals(32, ((bytes[11].toInt() and 0xFF) shl 8) or (bytes[12].toInt() and 0xFF))
    }

    @Test
    fun roundTripPlain() {
        val packet = FcPacket(cmdId = 8, keyId = 42, payload = byteArrayOf(1, 2, 3, 4, 5))
        val wire = FcFrame.encode(packet, seq = 7)
        val parsed = FcStreamParser().feed(wire)
        assertEquals(1, parsed.size)
        assertEquals(packet, parsed[0])
    }

    @Test
    fun splitChunksAndJoinedFrames() {
        val a = FcFrame.encode(FcPacket(1, 2, byteArrayOf(9)), seq = 0)
        val b = FcFrame.encode(FcPacket(3, 18, byteArrayOf(7, 7, 7)), seq = 1)
        val parser = FcStreamParser()
        var out: List<FcPacket> = emptyList()
        for (byte in a) out = parser.feed(byteArrayOf(byte))
        assertEquals(1, out.size)
        val both = parser.feed(b)
        assertEquals(1, both.size)
        assertEquals(18, both[0].keyId)
    }

    @Test
    fun ackParse() {
        val ack = FcFrame.encodeAck(seq = 0, success = true, value = 0x1234)
        val parsed = FcFrame.parseAck(ack)
        assertNotNull(parsed)
        assertTrue(parsed!!.success)
        assertEquals(0x1234, parsed.value)
        assertNull(FcFrame.parseAck(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun encryptedRoundTrip() {
        val key = ByteArray(32) { it.toByte() }
        val iv = ByteArray(16) { (it * 3).toByte() }
        val cipher = FcCipher(key, iv)
        val packet = FcPacket(3, 18, ByteArray(48) { (it + 1).toByte() })
        val wire = FcFrame.encode(packet, seq = 5, encrypted = true, cipher = cipher::crypt)
        assertEquals(FcFrame.FLAG_ENCRYPTED, wire[1].toInt() and 0xFF)
        val parsed = FcStreamParser(cipher = cipher::crypt).feed(wire)
        assertEquals(1, parsed.size)
        assertEquals(packet, parsed[0])
        // Symmetric: crypt twice returns the original bytes.
        assertArrayEquals(packet.payload, cipher.crypt(5, cipher.crypt(5, packet.payload)))
    }

    @Test
    fun bindRequestPayloadShape() {
        val p = FcAuth.bindRequest("abcdefghijklmnopqrstuvwxyz0123456789")
        assertEquals(3, p.cmdId)
        assertEquals(17, p.keyId)
        assertEquals(32, p.payload.size)
        assertEquals('a'.code.toByte(), p.payload[0])
        assertEquals('0'.code.toByte(), p.payload[26])
        assertEquals('1'.code.toByte(), p.payload[27])
        assertEquals(0, p.payload[28].toInt())
        assertEquals(0, p.payload[31].toInt())
        assertEquals(19, FcAuth.loginRequest("u").keyId)
        assertEquals(20, FcAuth.loginQuery().keyId)
        assertEquals(0, FcAuth.loginQuery().payload.size)
    }

    @Test
    fun userInfoPacketVector() {
        val p = FcOps.userInfoPacket(UserProfile.sanitize(true, 20, 170f, 50f))
        assertEquals(2, p.cmdId)
        assertEquals(5, p.keyId)
        assertArrayEquals(byteArrayOf(148.toByte(), 170.toByte(), 12, 128.toByte()), p.payload)
    }

    @Test
    fun timeSyncPackingVector() {
        // 2026-12-21 08:32:23 +07:00 packed with the x9.b.n bitfield formulas.
        val payload = FcTime.pack(
            epochMillis = java.time.OffsetDateTime.parse("2026-12-21T08:32:23+07:00").toInstant().toEpochMilli(),
            zone = java.time.ZoneId.of("Asia/Jakarta"),
        )
        assertArrayEquals(byteArrayOf(107, 42, 136.toByte(), 23), payload)
        val packet = FcTime.timeSyncPacket(
            java.time.OffsetDateTime.parse("2026-12-21T08:32:23+07:00").toInstant().toEpochMilli(),
            java.time.ZoneId.of("Asia/Jakarta"),
        )
        assertEquals(2, packet.cmdId)
        assertEquals(1, packet.keyId)
    }

    @Test
    fun healthAssemblerFlow() {
        val asm = FcHealth.Assembler()
        assertEquals(FcHealth.Assembler.Event.Started, asm.onPacket(FcPacket(5, 7, byteArrayOf())))
        assertEquals(FcHealth.Assembler.Event.Chunk(3), asm.onPacket(FcPacket(5, 48, byteArrayOf(1, 2, 3))))
        assertEquals(FcHealth.Assembler.Event.Chunk(2), asm.onPacket(FcPacket(5, 48, byteArrayOf(4, 5))))
        val end = asm.onPacket(FcPacket(5, 8, byteArrayOf(0, 0, 0, 5)))
        assertTrue(end is FcHealth.Assembler.Event.Complete && end.ok && end.total == 5)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5), (end as FcHealth.Assembler.Event.Complete).data)
        assertArrayEquals(byteArrayOf(0), FcHealth.syncAck(true).payload)
        assertArrayEquals(byteArrayOf(1), FcHealth.syncAck(false).payload)
        assertEquals(171, FcHealth.syncRequest(0x1AB).payload[0].toInt() and 0xFF)
    }

    @Test
    fun healthAssemblerAutoCompletesAtDeclaredLength() {
        // Type 1 on the physical watch sends 05/07 with BE32 size, one 05/30
        // chunk of exactly that size, then no 05/08.
        val asm = FcHealth.Assembler()
        assertEquals(FcHealth.Assembler.Event.Started, asm.onPacket(FcPacket(5, 7, byteArrayOf(0, 0, 0, 5))))
        assertEquals(FcHealth.Assembler.Event.Chunk(3), asm.onPacket(FcPacket(5, 48, byteArrayOf(1, 2, 3))))
        val end = asm.onPacket(FcPacket(5, 48, byteArrayOf(4, 5)))
        assertTrue(end is FcHealth.Assembler.Event.Complete && end.ok && end.total == 5)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5), (end as FcHealth.Assembler.Event.Complete).data)
        assertTrue(asm.onPacket(FcPacket(5, 8, byteArrayOf(0, 0, 0, 5))) is FcHealth.Assembler.Event.Ignored)
    }

    @Test
    fun healthAssemblerAcceptsEndWithoutStart() {
        // Types 17/18 answered with only 05/08 total 0 on the physical watch.
        val asm = FcHealth.Assembler()
        val end = asm.onPacket(FcPacket(5, 8, byteArrayOf(0, 0, 0, 0)))
        assertTrue(end is FcHealth.Assembler.Event.Complete && end.ok && end.total == 0)
        assertArrayEquals(ByteArray(0), (end as FcHealth.Assembler.Event.Complete).data)
    }

    @Test
    fun batteryRequestAndDecode() {
        val req = FcOps.batteryRequest()
        assertEquals(2, req.cmdId)
        assertEquals(0x1B, req.keyId)
        assertEquals(0, req.payload.size)

        val reply = FcOps.decodeBattery(FcPacket(2, 0x1C, byteArrayOf(1, 0, 84)))
        assertEquals(FcBattery(charging = true, batteryCount = 0, percent = 84), reply)

        val msg = FcOps.decodeBattery(FcPacket(2, 0xCA, byteArrayOf(1, 0, 0, 2, 67)))
        assertEquals(FcBattery(charging = false, batteryCount = 2, percent = 67), msg)

        assertNull(FcOps.decodeBattery(FcPacket(2, 0xCA, byteArrayOf(2, 0, 0, 0, 50))))
        assertNull(FcOps.decodeBattery(FcPacket(2, 0x1C, byteArrayOf(0, 1))))
        assertNull(FcOps.decodeBattery(FcPacket(2, 0x1C, byteArrayOf(0, 1, 105))))
        assertNull(FcOps.decodeBattery(FcPacket(5, 0x1C, byteArrayOf(0, 1, 50))))
    }

    @Test
    fun deviceInfoRequestAndDecode() {
        val req = FcOps.configRequest()
        assertEquals(2, req.cmdId)
        assertEquals(0x20, req.keyId)
        assertEquals(0, req.payload.size)

        val hex = "112b01020304050600040003000000000000000000000000000000000123" +
            "000000000000000010080400080018140100"
        val bytes = ByteArray(hex.length / 2) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val info = FcOps.decodeDeviceInfo(FcPacket(2, 0x21, bytes))
        assertNotNull(info)
        info!!
        assertEquals("1.2.3", info.firmwareVersion())
        assertEquals("010203040506", info.modelHex())
        assertTrue(info.supports(FcFeature.HEART_RATE_HISTORY))
        assertTrue(info.supports(FcFeature.SPO2_HISTORY))
        assertTrue(!info.supports(FcFeature.BLOOD_PRESSURE_HISTORY))
        assertTrue(!info.supports(18))
        assertTrue(info.supports(256))
        assertTrue(info.supports(294))

        assertNull(FcOps.decodeDeviceInfo(FcPacket(5, 0x21, bytes)))
        assertNull(FcOps.decodeDeviceInfo(FcPacket(2, 0x20, bytes)))
        assertNull(FcOps.decodeDeviceInfo(FcPacket(2, 0x21, byteArrayOf(0x12, 40) + ByteArray(40))))
        assertNull(FcOps.decodeDeviceInfo(FcPacket(2, 0x21, byteArrayOf(0x11, 37) + ByteArray(37))))
        assertNull(FcOps.decodeDeviceInfo(FcPacket(2, 0x21, byteArrayOf(0x11, 40) + ByteArray(10))))
    }

    @Test
    fun notificationPacketShortAndLong() {
        assertEquals(FcNotification.TYPE_WHATSAPP, FcNotification.typeForPackage("com.whatsapp"))
        assertEquals(FcNotification.TYPE_WHATSAPP, FcNotification.typeForPackage("com.whatsapp.w4b"))
        assertEquals(FcNotification.TYPE_TELEGRAM, FcNotification.typeForPackage("org.telegram.messenger"))
        assertEquals(FcNotification.TYPE_GMAIL, FcNotification.typeForPackage("com.google.android.gm"))
        assertEquals(FcNotification.TYPE_SMS, FcNotification.typeForPackage("com.google.android.apps.messaging"))
        assertEquals(FcNotification.TYPE_SMS, FcNotification.typeForPackage("id.unknown.app"))

        val longPkt = FcNotification.packet(
            type = FcNotification.TYPE_WHATSAPP,
            title = "Budi",
            content = "Halo!",
            longFormat = true,
        )
        assertEquals(4, longPkt.cmdId)
        assertEquals(12, longPkt.keyId)
        assertArrayEquals(
            byteArrayOf(4, 'B'.code.toByte(), 'u'.code.toByte(), 'd'.code.toByte(), 'i'.code.toByte(), 0, 5, 'H'.code.toByte(), 'a'.code.toByte(), 'l'.code.toByte(), 'o'.code.toByte(), '!'.code.toByte()),
            longPkt.payload,
        )

        val shortPkt = FcNotification.packet(
            type = FcNotification.TYPE_SMS,
            title = "SMS",
            content = "Hi",
            longFormat = false,
        )
        assertEquals(4, shortPkt.cmdId)
        assertEquals(4, shortPkt.keyId)
        assertEquals(24, shortPkt.payload.size)
        assertEquals("SMS" + " ".repeat(17), String(shortPkt.payload.copyOfRange(0, 20), Charsets.UTF_8))
        assertEquals(0, shortPkt.payload[20].toInt())
        assertEquals(2, shortPkt.payload[21].toInt())
        assertEquals("Hi", String(shortPkt.payload.copyOfRange(22, 24), Charsets.UTF_8))

        // Multi-byte UTF-8 boundary: "a😀" is 1 + 4 = 5 bytes; cutting at 3 must keep only "a".
        assertArrayEquals("a".toByteArray(Charsets.UTF_8), FcNotification.utf8Prefix("a😀", 3))
        assertArrayEquals("a😀".toByteArray(Charsets.UTF_8), FcNotification.utf8Prefix("a😀", 5))
    }

    @Test
    fun findWatchRequests() {
        val find = FcOps.findWatchRequest()
        assertEquals(2, find.cmdId)
        assertEquals(59, find.keyId)
        assertEquals(0, find.payload.size)

        val stop = FcOps.stopFindWatchRequest()
        assertEquals(2, stop.cmdId)
        assertEquals(224, stop.keyId)
        assertEquals(0, stop.payload.size)
    }

    @Test
    fun corruptedPayloadDropped() {
        val wire = FcFrame.encode(FcPacket(1, 1, byteArrayOf(1, 2, 3)), seq = 0)
        wire[wire.size - 1] = (wire[wire.size - 1].toInt() xor 0xFF).toByte()
        val parser = FcStreamParser()
        assertTrue(parser.feed(wire).isEmpty())
        assertEquals(1, parser.droppedFrames)
    }
}
