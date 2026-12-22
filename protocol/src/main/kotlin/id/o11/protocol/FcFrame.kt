package id.o11.protocol

import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Clean-room implementation of the wire framing observed in FitCloudPro's
 * connector (`zd.e` ProtocolQueue + `U1.e` TransportPacket):
 *
 * Inner packet:  [cmdId:u8][0x00][keyId:u8][payloadLen:u16 BE][payload]
 * Wire frame:    [0xAB][flags][innerLen:u16 BE][crc:u16 BE][seq:u16 BE][inner...]
 * flags: 0x10 = ACK frame, 0x20 = ACK success, 0x40 = payload encrypted.
 * CRC is CRC-16/ARC (reflected poly 0xA001, init 0) over the *plain* inner
 * packet. ACK frames are exactly 8 bytes (header only, len/crc zero, the
 * seq field carries the result value).
 */
object FcCrc16 {
    fun crc(data: ByteArray, offset: Int = 0, length: Int = data.size): Int {
        var crc = 0
        for (i in offset until offset + length) {
            crc = crc xor (data[i].toInt() and 0xFF)
            repeat(8) {
                crc = if (crc and 1 != 0) (crc shr 1) xor 0xA001 else crc shr 1
            }
        }
        return crc and 0xFFFF
    }
}

class FcPacket(
    val cmdId: Int,
    val keyId: Int,
    val payload: ByteArray = ByteArray(0),
    /** Transport sequence from the wire header (0 for locally built packets). Excluded from equals. */
    val seq: Int = 0,
) {
    /** Response matching used by the original stack: same cmdId + keyId. */
    fun matches(other: FcPacket): Boolean = cmdId == other.cmdId && keyId == other.keyId

    override fun equals(other: Any?): Boolean =
        other is FcPacket && cmdId == other.cmdId && keyId == other.keyId && payload.contentEquals(other.payload)

    override fun hashCode(): Int = 31 * (31 * cmdId + keyId) + payload.contentHashCode()

    override fun toString(): String =
        "FcPacket(cmdId=$cmdId, keyId=$keyId, payload=${payload.size}B)"
}

data class FcAck(val success: Boolean, val value: Int)

object FcFrame {
    const val SYNC: Byte = 0xAB.toByte()
    const val HEADER_SIZE: Int = 8
    const val FLAG_ACK: Int = 0x10
    const val FLAG_ACK_SUCCESS: Int = 0x20
    const val FLAG_ENCRYPTED: Int = 0x40

    fun encodeInner(packet: FcPacket): ByteArray {
        val out = ByteArray(5 + packet.payload.size)
        out[0] = packet.cmdId.toByte()
        out[1] = 0
        out[2] = packet.keyId.toByte()
        out[3] = ((packet.payload.size shr 8) and 0xFF).toByte()
        out[4] = (packet.payload.size and 0xFF).toByte()
        packet.payload.copyInto(out, 5)
        return out
    }

    fun encode(
        packet: FcPacket,
        seq: Int,
        encrypted: Boolean = false,
        cipher: ((Int, ByteArray) -> ByteArray)? = null,
    ): ByteArray {
        val inner = encodeInner(packet)
        val crc = FcCrc16.crc(inner)
        val wirePayload = if (encrypted) {
            requireNotNull(cipher) { "cipher required when encrypted" }
            cipher(seq, inner)
        } else {
            inner
        }
        val out = ByteArray(HEADER_SIZE + wirePayload.size)
        out[0] = SYNC
        out[1] = (if (encrypted) FLAG_ENCRYPTED else 0).toByte()
        out[2] = ((inner.size shr 8) and 0xFF).toByte()
        out[3] = (inner.size and 0xFF).toByte()
        out[4] = ((crc shr 8) and 0xFF).toByte()
        out[5] = (crc and 0xFF).toByte()
        out[6] = ((seq shr 8) and 0xFF).toByte()
        out[7] = (seq and 0xFF).toByte()
        wirePayload.copyInto(out, HEADER_SIZE)
        return out
    }

    fun parseAck(bytes: ByteArray): FcAck? {
        if (bytes.size != HEADER_SIZE) return null
        if (bytes[0] != SYNC) return null
        val flags = bytes[1].toInt() and 0xFF
        if (flags and FLAG_ACK == 0) return null
        if (bytes[2].toInt() != 0 || bytes[3].toInt() != 0 || bytes[4].toInt() != 0 || bytes[5].toInt() != 0) return null
        val value = ((bytes[6].toInt() and 0xFF) shl 8) or (bytes[7].toInt() and 0xFF)
        return FcAck(success = flags and FLAG_ACK_SUCCESS != 0, value = value)
    }

    fun encodeAck(seq: Int, success: Boolean, value: Int = 0): ByteArray {
        val v = if (success) value else value
        val out = ByteArray(HEADER_SIZE)
        out[0] = SYNC
        out[1] = (FLAG_ACK or if (success) FLAG_ACK_SUCCESS else 0).toByte()
        out[6] = ((v shr 8) and 0xFF).toByte()
        out[7] = (v and 0xFF).toByte()
        return out
    }
}

/**
 * Session cipher observed in `x9.b.o`: keystream block =
 * AES-256-ECB-encrypt(key, IV with last 2 bytes replaced by seq BE),
 * XOR data repeating every 16 bytes. Symmetric (encrypt == decrypt).
 */
class FcCipher(key: ByteArray, iv: ByteArray) {
    private val key: ByteArray = key.copyOf()
    private val iv: ByteArray = iv.copyOf()

    init {
        require(this.key.size == 32) { "key must be 32 bytes" }
        require(this.iv.size == 16) { "IV must be 16 bytes" }
    }

    fun crypt(seq: Int, data: ByteArray): ByteArray {
        val ivCopy = iv.copyOf()
        ivCopy[14] = ((seq shr 8) and 0xFF).toByte()
        ivCopy[15] = (seq and 0xFF).toByte()
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        val keystream = cipher.doFinal(ivCopy)
        return ByteArray(data.size) { i -> (data[i].toInt() xor keystream[i % 16].toInt()).toByte() }
    }
}

/** Streaming parser for wire frames (handles split/joined chunks and ACK frames). */
class FcStreamParser(
    private val cipher: ((Int, ByteArray) -> ByteArray)? = null,
) {
    private var buffer: ByteArray = ByteArray(0)
    val acks = mutableListOf<FcAck>()
    var droppedFrames: Int = 0
        private set

    fun feed(chunk: ByteArray): List<FcPacket> {
        if (chunk.isNotEmpty()) buffer += chunk
        val packets = mutableListOf<FcPacket>()
        while (buffer.size >= FcFrame.HEADER_SIZE) {
            if (buffer[0] != FcFrame.SYNC) {
                buffer = buffer.copyOfRange(1, buffer.size)
                continue
            }
            val flags = buffer[1].toInt() and 0xFF
            val len = ((buffer[2].toInt() and 0xFF) shl 8) or (buffer[3].toInt() and 0xFF)
            val crcExpected = ((buffer[4].toInt() and 0xFF) shl 8) or (buffer[5].toInt() and 0xFF)
            val seq = ((buffer[6].toInt() and 0xFF) shl 8) or (buffer[7].toInt() and 0xFF)
            val total = FcFrame.HEADER_SIZE + len
            if (buffer.size < total) break
            val wirePayload = buffer.copyOfRange(FcFrame.HEADER_SIZE, total)
            val frameBytes = buffer.copyOfRange(0, total)
            buffer = buffer.copyOfRange(total, buffer.size)
            if (flags and FcFrame.FLAG_ACK != 0) {
                FcFrame.parseAck(frameBytes)?.let { acks += it }
                continue
            }
            val encrypted = flags and FcFrame.FLAG_ENCRYPTED != 0
            val inner = if (encrypted) {
                val c = cipher ?: continue
                c(seq, wirePayload)
            } else {
                wirePayload
            }
            if (inner.size < 5 || FcCrc16.crc(inner) != crcExpected) {
                droppedFrames++
                continue
            }
            val payloadLen = ((inner[3].toInt() and 0xFF) shl 8) or (inner[4].toInt() and 0xFF)
            if (5 + payloadLen != inner.size) {
                droppedFrames++
                continue
            }
            packets += FcPacket(
                cmdId = inner[0].toInt() and 0xFF,
                keyId = inner[2].toInt() and 0xFF,
                payload = inner.copyOfRange(5, inner.size),
                seq = seq,
            )
        }
        return packets
    }
}

/** Battery status from cmd2/key28 (reply) or cmd2/key202 subtype 1 (unsolicited). */
data class FcBattery(
    val charging: Boolean,
    val batteryCount: Int,
    val percent: Int,
)

/** Numbered capability bits from cmd2/key33 (0x21) device info sub-TLV 0x11. */
object FcFeature {
    const val HEART_RATE_HISTORY: Int = 0
    const val SPO2_HISTORY: Int = 1
    const val BLOOD_PRESSURE_HISTORY: Int = 2
    const val RESPIRATION_HISTORY: Int = 3
    const val ECG: Int = 5
    const val TEMPERATURE_HISTORY: Int = 10
    const val STRESS_HISTORY: Int = 13
    const val BLOOD_PRESSURE_EXTRA_BYTE: Int = 21
    const val MEASURED_HISTORY: Int = 22
    const val STEP_DISTANCE_AND_CALORIES: Int = 259
    const val LONG_NOTIFICATION: Int = 267
    const val TIMED_SLEEP: Int = 268
    const val EVENING_SLEEP_DAY: Int = 522
    const val STOP_FIND_DEVICE: Int = 537
    const val STEP_ACTIVE_MINUTES: Int = 539
    const val HEART_RATE_LIST: Int = 540
    const val EXTRA_FIRMWARE: Int = 552
}

/** Device info decoded from the first sub-TLV (`[0x11][len][info]`) of cmd2/key33. */
class FcDeviceInfo(
    val modelId: ByteArray,
    val firmware: ByteArray,
    val features: Set<Int>,
) {
    fun supports(feature: Int): Boolean = feature in features

    fun firmwareVersion(): String =
        "%x.%x.%x".format(
            firmware[2].toInt() and 0x0F,
            (firmware[3].toInt() and 0xFF) shr 4,
            firmware[3].toInt() and 0x0F,
        )

    fun modelHex(): String = modelId.joinToString("") { "%02X".format(it) }

    fun supportedHealthLabels(): List<String> = buildList {
        if (supports(FcFeature.HEART_RATE_HISTORY)) add("Detak jantung")
        if (supports(FcFeature.SPO2_HISTORY)) add("SpO₂")
        if (supports(FcFeature.BLOOD_PRESSURE_HISTORY)) add("Tekanan darah")
        if (supports(FcFeature.TEMPERATURE_HISTORY)) add("Suhu")
        if (supports(FcFeature.STRESS_HISTORY)) add("Stres")
        if (supports(FcFeature.ECG)) add("EKG")
    }

    override fun equals(other: Any?): Boolean =
        other is FcDeviceInfo &&
            modelId.contentEquals(other.modelId) &&
            firmware.contentEquals(other.firmware) &&
            features == other.features

    override fun hashCode(): Int {
        var result = modelId.contentHashCode()
        result = 31 * result + firmware.contentHashCode()
        result = 31 * result + features.hashCode()
        return result
    }

    override fun toString(): String =
        "FcDeviceInfo(model=${modelHex()}, fw=${firmwareVersion()}, features=${features.size})"
}

/** Operation packet builders observed in FitCloudPro (`be.w` user info, `device` battery/config). */
object FcOps {
    const val CMD_SETTINGS: Int = 2
    const val KEY_BATTERY_REQUEST: Int = 0x1B
    const val KEY_BATTERY_REPLY: Int = 0x1C
    const val KEY_CONFIG_REQUEST: Int = 0x20
    const val KEY_CONFIG_REPLY: Int = 0x21
    const val KEY_FIND_DEVICE: Int = 59
    const val KEY_DEVICE_MESSAGE: Int = 0xCA
    const val KEY_STOP_FIND_DEVICE: Int = 224

    private const val SUB_TLV_DEVICE_INFO: Int = 0x11
    private const val DEVICE_INFO_MIN_LEN: Int = 38
    private val INVERTED_FEATURES = setOf(18, 256, 294)

    /** cmd 2 / key 27: request current battery state. */
    fun batteryRequest(): FcPacket = FcPacket(cmdId = CMD_SETTINGS, keyId = KEY_BATTERY_REQUEST)

    /** cmd 2 / key 59: vibrate/ring the watch to locate it. */
    fun findWatchRequest(): FcPacket = FcPacket(cmdId = CMD_SETTINGS, keyId = KEY_FIND_DEVICE)

    /** cmd 2 / key 224: stop find-watch alert if supported (feature 537). */
    fun stopFindWatchRequest(): FcPacket = FcPacket(cmdId = CMD_SETTINGS, keyId = KEY_STOP_FIND_DEVICE)

    /** cmd 2 / key 32 (0x20): request device info and configuration blocks. */
    fun configRequest(): FcPacket = FcPacket(cmdId = CMD_SETTINGS, keyId = KEY_CONFIG_REQUEST)

    /** Decode cmd 2 / key 33 (0x21) first sub-TLV (`0x11`) into [FcDeviceInfo]. */
    fun decodeDeviceInfo(packet: FcPacket): FcDeviceInfo? {
        if (packet.cmdId != CMD_SETTINGS || packet.keyId != KEY_CONFIG_REPLY) return null
        val p = packet.payload
        if (p.size < 2) return null
        if ((p[0].toInt() and 0xFF) != SUB_TLV_DEVICE_INFO) return null
        val length = p[1].toInt() and 0xFF
        if (length < DEVICE_INFO_MIN_LEN || p.size < 2 + length) return null
        val info = p.copyOfRange(2, 2 + length)
        val modelId = info.copyOfRange(0, 6)
        val firmware = info.copyOfRange(24, 28)

        val flagged = mutableSetOf<Int>()
        addFlaggedBits(flagged, info, indices = 9 downTo 6, base = 0)
        addFlaggedBits(flagged, info, indices = 37 downTo 32, base = 256)
        if (info.size > 38) {
            val extCount = info[38].toInt() and 0xFF
            if (39 + extCount > info.size) return null
            addFlaggedBits(flagged, info, indices = 39 until (39 + extCount), base = 512)
        }
        val features = mutableSetOf<Int>()
        for (bit in flagged) {
            if (bit !in INVERTED_FEATURES) features += bit
        }
        for (bit in INVERTED_FEATURES) {
            if (bit !in flagged) features += bit
        }
        return FcDeviceInfo(modelId = modelId, firmware = firmware, features = features)
    }

    private fun addFlaggedBits(out: MutableSet<Int>, info: ByteArray, indices: IntProgression, base: Int) {
        var first = base
        for (idx in indices) {
            val byte = info[idx].toInt() and 0xFF
            for (bit in 0 until 8) {
                if ((byte shr bit) and 1 == 1) out += first + bit
            }
            first += 8
        }
    }

    /** Decode cmd 2 / key 28 reply or cmd 2 / key 202 subtype 1 device message. */
    fun decodeBattery(packet: FcPacket): FcBattery? {
        if (packet.cmdId != CMD_SETTINGS) return null
        val p = packet.payload
        return when (packet.keyId) {
            KEY_BATTERY_REPLY -> {
                if (p.size < 3) return null
                parseBattery(p, 0)
            }
            KEY_DEVICE_MESSAGE -> {
                if (p.size < 5 || (p[0].toInt() and 0xFF) != 1) return null
                parseBattery(p, 2)
            }
            else -> null
        }
    }

    private fun parseBattery(bytes: ByteArray, offset: Int): FcBattery? {
        val percent = bytes[offset + 2].toInt() and 0xFF
        if (percent !in 0..100) return null
        return FcBattery(
            charging = (bytes[offset].toInt() and 0xFF) == 1,
            batteryCount = bytes[offset + 1].toInt() and 0xFF,
            percent = percent,
        )
    }

    /** cmd 2 / key 5: sex+age+height+weight packed bitfield (fire-and-forget). */
    fun userInfoPacket(profile: UserProfile): FcPacket {
        val p = UserProfile.sanitize(profile.sexMale, profile.ageYears, profile.heightCm, profile.weightKg)
        val height2 = (p.heightCm * 10f).toInt() / 5
        val weight10 = Math.round(p.weightKg * 10f)
        val weight2 = (weight10 / 10) * 2
        val payload = byteArrayOf(
            (((if (p.sexMale) 128 else 0) or p.ageYears) and 0xFF).toByte(),
            ((height2 shr 1) and 0xFF).toByte(),
            (((height2 shl 7) or (weight2 shr 3)) and 0xFF).toByte(),
            (((weight10 % 10) or (weight2 shl 5)) and 0xFF).toByte(),
        )
        return FcPacket(cmdId = 2, keyId = 5, payload = payload)
    }
}

/** Notification push packet builder (cmd 4, key = notification type). */
object FcNotification {
    const val CMD_NOTIFICATION: Int = 4

    const val TYPE_SMS: Int = 4
    const val TYPE_FACEBOOK: Int = 7
    const val TYPE_TWITTER: Int = 8
    const val TYPE_INSTAGRAM: Int = 10
    const val TYPE_WHATSAPP: Int = 12
    const val TYPE_LINE: Int = 13
    const val TYPE_MESSENGER: Int = 14
    const val TYPE_EMAIL: Int = 17
    const val TYPE_TELEGRAM: Int = 18
    const val TYPE_YOUTUBE: Int = 34
    const val TYPE_GMAIL: Int = 38
    const val TYPE_OUTLOOK: Int = 39

    fun typeForPackage(packageName: String): Int = when (packageName) {
        "com.whatsapp", "com.whatsapp.w4b" -> TYPE_WHATSAPP
        "org.telegram.messenger", "org.telegram.messenger.web" -> TYPE_TELEGRAM
        "com.google.android.apps.messaging", "com.android.mms" -> TYPE_SMS
        "com.google.android.gm" -> TYPE_GMAIL
        "com.microsoft.office.outlook" -> TYPE_OUTLOOK
        "com.instagram.android" -> TYPE_INSTAGRAM
        "com.facebook.orca" -> TYPE_MESSENGER
        "com.facebook.katana" -> TYPE_FACEBOOK
        "com.twitter.android", "com.x.android" -> TYPE_TWITTER
        "jp.naver.line.android" -> TYPE_LINE
        "com.google.android.youtube" -> TYPE_YOUTUBE
        else -> TYPE_SMS
    }

    /** Truncate [text] to at most [maxBytes] UTF-8 bytes without splitting code points. */
    fun utf8Prefix(text: String, maxBytes: Int): ByteArray {
        if (maxBytes <= 0 || text.isEmpty()) return ByteArray(0)
        val raw = text.toByteArray(Charsets.UTF_8)
        if (raw.size <= maxBytes) return raw
        var end = maxBytes
        while (end > 0 && (raw[end].toInt() and 0xC0) == 0x80) {
            end--
        }
        return raw.copyOfRange(0, end)
    }

    fun packet(type: Int, title: String, content: String, longFormat: Boolean): FcPacket {
        val payload = if (longFormat) {
            val nameBytes = utf8Prefix(title, 64)
            val contentBytes = utf8Prefix(content, (240 - nameBytes.size).coerceAtLeast(0))
            ByteArray(nameBytes.size + 3 + contentBytes.size).also { out ->
                out[0] = nameBytes.size.toByte()
                nameBytes.copyInto(out, 1)
                out[nameBytes.size + 1] = ((contentBytes.size shr 8) and 0xFF).toByte()
                out[nameBytes.size + 2] = (contentBytes.size and 0xFF).toByte()
                contentBytes.copyInto(out, nameBytes.size + 3)
            }
        } else {
            val nameBytes = utf8Prefix(title, 20)
            val contentBytes = utf8Prefix(content, 221)
            ByteArray(22 + contentBytes.size).also { out ->
                nameBytes.copyInto(out, 0)
                for (i in nameBytes.size until 20) {
                    out[i] = ' '.code.toByte()
                }
                out[20] = ((contentBytes.size shr 8) and 0xFF).toByte()
                out[21] = (contentBytes.size and 0xFF).toByte()
                contentBytes.copyInto(out, 22)
            }
        }
        return FcPacket(cmdId = CMD_NOTIFICATION, keyId = type, payload = payload)
    }
}

/** Time-sync packet (cmd 2 / key 1) with the 4-byte datetime packing of `x9.b.n`. */
object FcTime {
    fun pack(epochMillis: Long, zone: java.time.ZoneId): ByteArray {
        val dt = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMillis), zone)
        val year2 = dt.year - 2000
        val month = dt.monthValue
        val day = dt.dayOfMonth
        val hour = dt.hour
        val minute = dt.minute
        val second = dt.second
        return byteArrayOf(
            (((year2 shl 2) or (month shr 2)) and 0xFF).toByte(),
            (((month shl 6) or (day shl 1) or (hour shr 4)) and 0xFF).toByte(),
            (((hour shl 4) or (minute shr 2)) and 0xFF).toByte(),
            ((second or (minute shl 6)) and 0xFF).toByte(),
        )
    }

    fun timeSyncPacket(epochMillis: Long, zone: java.time.ZoneId): FcPacket =
        FcPacket(cmdId = 2, keyId = 1, payload = pack(epochMillis, zone))
}

/**
 * Health-data sync (cmd 5), reimplemented from the observed operation flow:
 * request = cmd5/key1 with a 1-byte type selector; the watch replies with
 * cmd5 packets keyed 7 (start), 48 (data chunk) and 8 (end + BE32 total
 * length); the phone finishes with cmd5/key32 payload {0=ok, 1=retry}.
 */
object FcHealth {
    fun syncRequest(type: Int): FcPacket =
        FcPacket(cmdId = 5, keyId = 1, payload = byteArrayOf((type and 0xFF).toByte()))

    /** 05/21 -> 05/22: today's running totals (steps/distance/calories). */
    fun todayTotalsRequest(): FcPacket = FcPacket(cmdId = 5, keyId = 33)

    fun syncSizeRequest(): FcPacket = FcPacket(cmdId = 5, keyId = 5)

    fun syncAck(ok: Boolean): FcPacket =
        FcPacket(cmdId = 5, keyId = 32, payload = byteArrayOf(if (ok) 0 else 1))

    class Assembler {
        private val chunks = mutableListOf<ByteArray>()
        private var expected: Int? = null
        private var lastAutoCompleted: Int? = null

        var started: Boolean = false
            private set

        sealed interface Event {
            data object Started : Event
            data class Chunk(val size: Int) : Event
            data class Complete(val ok: Boolean, val total: Int, val data: ByteArray) : Event
            data object Ignored : Event
        }

        fun reset() {
            chunks.clear()
            expected = null
            lastAutoCompleted = null
            started = false
        }

        fun onPacket(packet: FcPacket): Event {
            if (packet.cmdId != 5) return Event.Ignored
            return when (packet.keyId) {
                7 -> {
                    started = true
                    expected = if (packet.payload.size >= 4) u32(packet.payload) else null
                    lastAutoCompleted = null
                    chunks.clear()
                    Event.Started
                }
                48 -> {
                    if (!started) return Event.Ignored
                    val payload = packet.payload.copyOf()
                    chunks += payload
                    val target = expected
                    val received = chunks.sumOf { it.size }
                    if (target != null && target > 0 && received >= target) {
                        val joined = joinChunks()
                        started = false
                        expected = null
                        lastAutoCompleted = target
                        Event.Complete(ok = joined.size == target, total = target, data = joined)
                    } else {
                        Event.Chunk(payload.size)
                    }
                }
                8 -> {
                    if (packet.payload.size != 4) return Event.Ignored
                    val total = u32(packet.payload)
                    if (!started) {
                        if (total == 0) {
                            return Event.Complete(ok = true, total = 0, data = ByteArray(0))
                        }
                        if (lastAutoCompleted == total) return Event.Ignored
                        return Event.Complete(ok = false, total = total, data = ByteArray(0))
                    }
                    val joined = joinChunks()
                    started = false
                    expected = null
                    lastAutoCompleted = null
                    Event.Complete(ok = joined.size == total, total = total, data = joined)
                }
                else -> Event.Ignored
            }
        }

        private fun joinChunks(): ByteArray {
            val joined = ByteArray(chunks.sumOf { it.size })
            var off = 0
            for (c in chunks) {
                c.copyInto(joined, off)
                off += c.size
            }
            return joined
        }

        private fun u32(bytes: ByteArray): Int =
            ((bytes[0].toInt() and 0xFF) shl 24) or
                ((bytes[1].toInt() and 0xFF) shl 16) or
                ((bytes[2].toInt() and 0xFF) shl 8) or
                (bytes[3].toInt() and 0xFF)
    }
}

/** Auth packet builders observed in FitCloudPro (`be.f` + `x9.b.k`). */
object FcAuth {
    const val CMD_AUTH: Int = 3
    const val KEY_BIND_REQUEST: Int = 17
    const val KEY_BIND_RESPONSE: Int = 18
    const val KEY_LOGIN_REQUEST: Int = 19
    const val KEY_LOGIN_QUERY: Int = 20

    fun bindRequest(userId: String): FcPacket = userPacket(KEY_BIND_REQUEST, userId)
    fun loginRequest(userId: String): FcPacket = userPacket(KEY_LOGIN_REQUEST, userId)
    fun loginQuery(): FcPacket = FcPacket(CMD_AUTH, KEY_LOGIN_QUERY)
    fun bindResponseMatcher(): FcPacket = FcPacket(CMD_AUTH, KEY_BIND_RESPONSE)

    private fun userPacket(keyId: Int, userId: String): FcPacket {
        val payload = ByteArray(32)
        val bytes = userId.toByteArray(Charsets.UTF_8)
        bytes.copyInto(payload, 0, 0, minOf(bytes.size, 28))
        return FcPacket(CMD_AUTH, keyId, payload)
    }
}
