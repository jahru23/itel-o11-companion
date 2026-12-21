package id.o11.companion.device

import id.o11.protocol.BleTransport
import id.o11.protocol.Command
import id.o11.protocol.ConnectionState
import id.o11.protocol.DeviceCandidate
import id.o11.protocol.FcAuth
import id.o11.protocol.FcFrame
import id.o11.protocol.FcStreamParser
import id.o11.protocol.Frame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

/**
 * Own clean-room equivalent of FitCloudPro's DeviceManager role
 * (observed: `qb.z0`, tag "DeviceManager", StateFlows for device info
 * and connection state, save/rebind device to the local DB).
 */
class DeviceManager(
    private val transport: BleTransport,
    private val scope: CoroutineScope,
) {
    val connectionState: StateFlow<ConnectionState> = transport.state
    val discoveredServices: StateFlow<List<String>> = transport.discoveredServices

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _deviceName = MutableStateFlow<String?>(null)
    val deviceName: StateFlow<String?> = _deviceName.asStateFlow()

    /** Monotonic protocol sequence, mirroring Fc ProtocolQueue's counter. */
    private val fcSeq = AtomicInteger(0)
    private val fcParser = FcStreamParser()

    init {
        scope.launch {
            transport.incomingFrames.collect { frame ->
                // Real dispatch table arrives with the phase0 protocol mapping.
                _message.value = "Frame masuk: type=${frame.type} (${frame.payload.size} B)"
            }
        }
        scope.launch {
            transport.rawIncoming.collect { bytes ->
                val hex = bytes.joinToString(" ") { "%02x".format(it) }
                _message.value = "Notify jam (${bytes.size} B): $hex"
                for (packet in fcParser.feed(bytes)) {
                    val payloadHex = packet.payload.joinToString(" ") { "%02x".format(it) }
                    val tag = if (packet.matches(FcAuth.bindResponseMatcher())) " [bind response]" else ""
                    _message.value =
                        "Paket jam: cmd=${packet.cmdId} key=${packet.keyId} payload=${packet.payload.size}B$tag: $payloadHex"
                    // Transport ACK (mirrors the watch's own ACK format: flags=0x10,
                    // value field = packet seq). Stops the watch retransmitting.
                    runCatching {
                        transport.writeRaw(
                            FcFrame.encodeAck(seq = packet.seq, success = false, value = packet.seq)
                        )
                    }
                }
                for (ack in fcParser.acks) {
                    _message.value = "ACK jam: success=${ack.success} value=${ack.value}"
                }
                fcParser.acks.clear()
            }
        }
    }

    /** Phase-0 bind probe: send the observed bind-auth packet (cmd 3 / key 17). */
    suspend fun sendBindAuth(userId: String = "10000") {
        try {
            val seq = fcSeq.getAndIncrement()
            val wire = FcFrame.encode(FcAuth.bindRequest(userId), seq = seq)
            _message.value = "Kirim bind auth seq=$seq (${wire.size} B)…"
            transport.writeRaw(wire)
            _message.value = "Bind auth terkirim (seq=$seq), menunggu respons jam…"
        } catch (e: Exception) {
            _message.value = "Gagal kirim bind: ${e.message}"
        }
    }

    suspend fun scanAndConnect() {
        try {
            _message.value = "Memindai jam di sekitar…"
            val candidates = transport.scanOnce()
            if (candidates.isEmpty()) {
                _message.value = "Tidak ada perangkat BLE ditemukan. Dekatkan jam O11 ke HP."
                return
            }
            val target = pickTarget(candidates)
            _message.value = "Menghubungkan ke ${target.name ?: target.address}…"
            transport.connect(target)
            _deviceName.value = target.name ?: target.address
            _message.value = "Terhubung ke ${target.name ?: target.address}"
        } catch (e: Exception) {
            _message.value = "Gagal: ${e.message}"
        }
    }

    suspend fun disconnect() {
        runCatching { transport.disconnect() }
        _message.value = "Terputus"
    }

    suspend fun pushNotification(pkg: String, title: String?, text: String?) {
        val payload = listOf(pkg, title.orEmpty(), text.orEmpty())
            .joinToString(separator = "|")
            .toByteArray(Charsets.UTF_8)
        transport.write(Frame(Command.NOTIFICATION_PUSH.typeCode, payload))
    }

    suspend fun sendBindEmpty() {
        sendFcPacket(FcAuth.bindRequest(""), "bind-kosong")
    }

    suspend fun sendHealthProbe(type: Int = 0) {
        sendFcPacket(id.o11.protocol.FcHealth.syncRequest(type), "sync kesehatan type=$type")
    }

    suspend fun sendTimeSync() {
        val packet = id.o11.protocol.FcTime.timeSyncPacket(
            System.currentTimeMillis(), java.time.ZoneId.systemDefault()
        )
        sendFcPacket(packet, "sinkron waktu")
    }

    suspend fun sendUserInfo() {
        val profile = id.o11.protocol.UserProfile.sanitize(true, 20, 170f, 50f)
        sendFcPacket(id.o11.protocol.FcOps.userInfoPacket(profile), "profil")
    }

    suspend fun sendLoginQuery() {
        sendFcPacket(FcAuth.loginQuery(), "login query")
    }

    suspend fun sendLoginRequest(userId: String = "10000") {
        sendFcPacket(FcAuth.loginRequest(userId), "login")
    }

    private suspend fun sendFcPacket(packet: id.o11.protocol.FcPacket, label: String) {
        try {
            val seq = fcSeq.getAndIncrement()
            val wire = FcFrame.encode(packet, seq = seq)
            _message.value = "Kirim $label cmd=${packet.cmdId} key=${packet.keyId} seq=$seq…"
            transport.writeRaw(wire)
            _message.value = "$label terkirim (seq=$seq), menunggu respons jam…"
        } catch (e: Exception) {
            _message.value = "Gagal kirim $label: ${e.message}"
        }
    }

    suspend fun syncTime() {
        val payload = (System.currentTimeMillis() / 1000).toString().toByteArray(Charsets.US_ASCII)
        transport.write(Frame(Command.SYNC_TIME.typeCode, payload))
    }

    private fun pickTarget(candidates: List<DeviceCandidate>): DeviceCandidate {
        val hints = listOf("O11", "ISW", "ICON")
        return candidates.firstOrNull { c ->
            val n = c.name?.uppercase().orEmpty()
            hints.any { n.contains(it) }
        } ?: candidates.first()
    }
}
