package id.o11.companion.device

import id.o11.companion.health.HealthSummary
import id.o11.protocol.BleTransport
import id.o11.protocol.Command
import id.o11.protocol.ConnectionState
import id.o11.protocol.DeviceCandidate
import id.o11.protocol.FcAuth
import id.o11.protocol.FcFrame
import id.o11.protocol.FcHealth
import id.o11.protocol.FcOps
import id.o11.protocol.FcPacket
import id.o11.protocol.FcStreamParser
import id.o11.protocol.FcTime
import id.o11.protocol.Frame
import id.o11.protocol.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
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

    /** Rolling packet log shown in the Diagnostik console. */
    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val _deviceName = MutableStateFlow<String?>(null)
    val deviceName: StateFlow<String?> = _deviceName.asStateFlow()

    private val _address = MutableStateFlow<String?>(null)
    val address: StateFlow<String?> = _address.asStateFlow()

    private val _health = MutableStateFlow(HealthSummary())
    val health: StateFlow<HealthSummary> = _health.asStateFlow()

    private val _healthSyncActive = MutableStateFlow(false)
    val healthSyncActive: StateFlow<Boolean> = _healthSyncActive.asStateFlow()

    private val _healthType = MutableStateFlow<Int?>(null)
    private val healthAssembler = FcHealth.Assembler()

    /** Monotonic protocol sequence, mirroring Fc ProtocolQueue's counter. */
    private val fcSeq = AtomicInteger(0)
    private val fcParser = FcStreamParser()
    private val connectMutex = Mutex()
    private val sweepRunning = java.util.concurrent.atomic.AtomicBoolean(false)

    init {
        scope.launch {
            transport.incomingFrames.collect { frame ->
                log("Frame masuk: type=${frame.type} (${frame.payload.size} B)")
            }
        }
        scope.launch {
            transport.rawIncoming.collect { bytes ->
                for (packet in fcParser.feed(bytes)) {
                    handlePacket(packet)
                }
                for (ack in fcParser.acks) {
                    log("← ACK jam seq=${ack.value} success=${ack.success}")
                }
                fcParser.acks.clear()
            }
        }
    }

    private fun log(line: String) {
        android.util.Log.d("O11Fc", line)
        _message.value = line
        _logs.update { (it + line).takeLast(160) }
    }

    private fun hex(bytes: ByteArray, max: Int = Int.MAX_VALUE): String {
        val shown = bytes.take(max).joinToString(" ") { "%02x".format(it) }
        return if (bytes.size > max) "$shown …" else shown
    }

    fun clearLog() {
        _logs.value = emptyList()
        _message.value = null
    }

    private suspend fun handlePacket(packet: FcPacket) {
        // Transport ACK (mirrors the watch's own ACK format: flags=0x10,
        // value field = packet seq). Stops the watch retransmitting.
        runCatching {
            transport.writeRaw(
                FcFrame.encodeAck(seq = packet.seq, success = false, value = packet.seq)
            )
        }
        if (packet.cmdId == 5) {
            when (val ev = healthAssembler.onPacket(packet)) {
                is FcHealth.Assembler.Event.Started -> {
                    _healthSyncActive.value = true
                    log("← cmd5/key7 mulai (tipe ${_healthType.value ?: "?"}) · ${hex(packet.payload)}")
                }
                is FcHealth.Assembler.Event.Chunk -> {
                    log("← cmd5/key48 chunk ${ev.size} B")
                }
                is FcHealth.Assembler.Event.Complete -> {
                    _healthSyncActive.value = false
                    val preview = hex(ev.data, 160)
                    log("← cmd5/key8 selesai tipe ${_healthType.value ?: "?"} total ${ev.total} B · ${if (ev.ok) "lengkap" else "tidak cocok"} · $preview")
                    if (ev.data.size > 160) log("← data lengkap: ${hex(ev.data)}")
                    runCatching { sendPacket(FcHealth.syncAck(ev.ok), "ack kesehatan") }
                        .onFailure { log("Gagal kirim ack kesehatan: ${it.message}") }
                }
                is FcHealth.Assembler.Event.Ignored -> {
                    log("← cmd5/key${packet.keyId} ${packet.payload.size} B · ${hex(packet.payload)}")
                }
            }
            return
        }
        val preview = hex(packet.payload, 20)
        val suffix = if (packet.payload.size > 20) " …" else ""
        val line = "← cmd${packet.cmdId}/key${packet.keyId} ${packet.payload.size} B · $preview$suffix"
        if (packet.cmdId == 5 && (packet.keyId == 34 || packet.keyId == 6)) {
            log("← cmd5/key${packet.keyId} ${packet.payload.size} B · ${hex(packet.payload)}")
        } else {
            log(line)
        }
    }

    private suspend fun sendPacket(packet: FcPacket, label: String) {
        val seq = fcSeq.getAndIncrement()
        val wire = FcFrame.encode(packet, seq = seq)
        transport.writeRaw(wire)
        log("→ cmd${packet.cmdId}/key${packet.keyId} $label · seq=$seq")
    }

    private suspend fun probe(label: String, build: () -> FcPacket) {
        try {
            sendPacket(build(), label)
        } catch (e: Exception) {
            log("Gagal kirim $label: ${e.message}")
        }
    }

    suspend fun scanAndConnect() = connectMutex.withLock {
        val current = connectionState.value
        if (current == ConnectionState.CONNECTED ||
            current == ConnectionState.CONNECTING ||
            current == ConnectionState.PRE_CONNECTING
        ) {
            log("Sudah terhubung / sedang menyambung")
            return@withLock
        }
        try {
            log("Memindai jam di sekitar…")
            val candidates = transport.scanOnce()
            if (candidates.isEmpty()) {
                log("Tidak ada perangkat BLE ditemukan. Dekatkan jam O11 ke HP.")
                return@withLock
            }
            val target = pickTarget(candidates)
            log("Menghubungkan ke ${target.name ?: target.address}…")
            transport.connect(target)
            _deviceName.value = target.name ?: "itel ISW-O11"
            _address.value = target.address
            log("Terhubung ke ${target.name ?: target.address}")
        } catch (e: Exception) {
            log("Gagal: ${e.message}")
        }
    }

    suspend fun disconnect() = connectMutex.withLock {
        runCatching { transport.disconnect() }
        log("Terputus")
    }

    suspend fun pushNotification(pkg: String, title: String?, text: String?) {
        try {
            val payload = listOf(pkg, title.orEmpty(), text.orEmpty())
                .joinToString(separator = "|")
                .toByteArray(Charsets.UTF_8)
            transport.write(Frame(Command.NOTIFICATION_PUSH.typeCode, payload))
            log("→ notifikasi $pkg: ${title.orEmpty()} — ${text.orEmpty()}")
        } catch (e: Exception) {
            log("Gagal kirim notifikasi: ${e.message}")
        }
    }

    suspend fun sendBindEmpty() = probe("bind kosong") { FcAuth.bindRequest("") }

    suspend fun sendBindAuth(userId: String = "10000") = probe("bind $userId") { FcAuth.bindRequest(userId) }

    suspend fun sendLoginQuery() = probe("login query") { FcAuth.loginQuery() }

    suspend fun sendLoginRequest(userId: String = "10000") = probe("login $userId") { FcAuth.loginRequest(userId) }

    suspend fun sendUserInfo() = probe("profil") {
        FcOps.userInfoPacket(UserProfile.sanitize(true, 20, 170f, 50f))
    }

    suspend fun sendTimeSync() = probe("sinkron waktu") {
        FcTime.timeSyncPacket(System.currentTimeMillis(), ZoneId.systemDefault())
    }

    suspend fun sendHealthProbe(type: Int = 0) {
        _healthType.value = type
        probe("sync kesehatan type=$type") { FcHealth.syncRequest(type) }
    }

    /**
     * One tap: request each historical health type (steps/sleep/HR/SpO2/BP/respiration/
     * temperature/stress and measured HR/SpO2), waiting for the transfer to finish
     * between requests, then today's running totals. Raw payloads go to Logcat tag O11Fc.
     */
    suspend fun sendHealthSweep() {
        if (!sweepRunning.compareAndSet(false, true)) {
            log("Sync kesehatan masih berjalan")
            return
        }
        try {
        val types = listOf(1, 2, 3, 4, 5, 6, 17, 18, 131, 132)
        for (type in types) {
            sendHealthProbe(type)
            delay(500)
            var waited = 0
            while (_healthSyncActive.value && waited < 8000) {
                delay(200)
                waited += 200
            }
            delay(250)
        }
        _healthType.value = null
        probe("total hari ini") { FcHealth.todayTotalsRequest() }
        delay(600)
        probe("ukuran data") { FcHealth.syncSizeRequest() }
        } finally {
            sweepRunning.set(false)
        }
    }

    private fun pickTarget(candidates: List<DeviceCandidate>): DeviceCandidate {
        val hints = listOf("O11", "ISW", "ICON")
        return candidates.firstOrNull { c ->
            val n = c.name?.uppercase().orEmpty()
            hints.any { n.contains(it) }
        } ?: candidates.first()
    }
}
