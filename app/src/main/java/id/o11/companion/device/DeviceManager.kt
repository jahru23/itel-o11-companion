package id.o11.companion.device

import android.content.Context
import androidx.health.connect.client.records.SleepSessionRecord
import id.o11.companion.data.SyncPrefs
import id.o11.companion.health.HealthSummary
import id.o11.companion.health.HealthWriter
import id.o11.protocol.BleTransport
import id.o11.protocol.ConnectionState
import id.o11.protocol.DeviceCandidate
import id.o11.protocol.FcAuth
import id.o11.protocol.FcBattery
import id.o11.protocol.FcDeviceInfo
import id.o11.protocol.FcFeature
import id.o11.protocol.FcFrame
import id.o11.protocol.FcHealth
import id.o11.protocol.FcHealthDecode
import id.o11.protocol.FcNotification
import id.o11.protocol.FcOps
import id.o11.protocol.FcPacket
import id.o11.protocol.FcStreamParser
import id.o11.protocol.FcTime
import id.o11.protocol.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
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
    private val appContext: Context,
    private val prefs: SyncPrefs,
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

    private val _battery = MutableStateFlow<FcBattery?>(null)
    val battery: StateFlow<FcBattery?> = _battery.asStateFlow()

    private val _deviceInfo = MutableStateFlow<FcDeviceInfo?>(null)
    val deviceInfo: StateFlow<FcDeviceInfo?> = _deviceInfo.asStateFlow()

    private var lastBatteryAtMs: Long = 0L

    private val _healthSyncActive = MutableStateFlow(false)
    val healthSyncActive: StateFlow<Boolean> = _healthSyncActive.asStateFlow()

    private val _healthType = MutableStateFlow<Int?>(null)
    private val healthAssembler = FcHealth.Assembler()
    private val healthCompletions = MutableStateFlow(0)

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
                    val type = _healthType.value
                    val preview = hex(ev.data, 160)
                    log("← cmd5 selesai tipe ${type ?: "?"} total ${ev.total} B · ${if (ev.ok) "lengkap" else "tidak cocok"} · $preview")
                    if (ev.data.size > 160) log("← data lengkap: ${hex(ev.data)}")
                    if (ev.ok) {
                        runCatching { applyHealthPayload(type, ev.data) }
                            .onFailure { log("Decode kesehatan gagal (tipe $type): ${it.message}") }
                    }
                    runCatching { sendPacket(FcHealth.syncAck(ev.ok), "ack kesehatan") }
                        .onFailure { log("Gagal kirim ack kesehatan: ${it.message}") }
                    healthCompletions.update { it + 1 }
                }
                is FcHealth.Assembler.Event.Ignored -> {
                    log("← cmd5/key${packet.keyId} ${packet.payload.size} B · ${hex(packet.payload)}")
                    if (packet.keyId == 34) handleTodayTotals(packet.payload)
                }
            }
            return
        }
        FcOps.decodeBattery(packet)?.let { bat ->
            _battery.value = bat
            lastBatteryAtMs = System.currentTimeMillis()
            log("✓ Baterai: ${bat.percent}%${if (bat.charging) " (mengisi)" else ""}")
        }
        FcOps.decodeDeviceInfo(packet)?.let { info ->
            _deviceInfo.value = info
            val labels = info.supportedHealthLabels().joinToString(", ").ifEmpty { "dasar" }
            log("✓ Info perangkat: FW ${info.firmwareVersion()} · fitur: $labels (${info.features.size} flag)")
        }
        val preview = hex(packet.payload, 20)
        val suffix = if (packet.payload.size > 20) " …" else ""
        val line = "← cmd${packet.cmdId}/key${packet.keyId} ${packet.payload.size} B · $preview$suffix"
        log(line)
    }

    private suspend fun applyHealthPayload(type: Int?, data: ByteArray) {
        when (type) {
            1 -> {
                val records = FcHealthDecode.decodeStepHistory(data)
                if (records == null) {
                    log("✗ Langkah: payload tidak bisa didecode (${data.size} B)")
                } else if (records.isEmpty()) {
                    log("Langkah: tidak ada record")
                } else {
                    val latestDay = records.maxOf { it.epochDay }
                    val daySteps = records.filter { it.epochDay == latestDay }.sumOf { it.steps.toLong() }
                    _health.update { it.copy(steps = daySteps) }
                    log("✓ Langkah: ${records.size} record, hari terakhir $daySteps langkah")
                }
            }
            2 -> {
                val slots = FcHealthDecode.decodeSleepSlots(data)
                if (slots == null) {
                    log("✗ Tidur: payload tidak bisa didecode (${data.size} B)")
                } else {
                    val night = FcHealthDecode.latestNightSlots(slots)
                    val minutes = FcHealthDecode.sleepMinutesLatestNight(slots)
                    if (minutes != null) {
                        val deep = night.filter { it.stage == 1 }.sumOf { it.intervalMinutes }
                        val light = night.filter { it.stage == 2 }.sumOf { it.intervalMinutes }
                        val rem = night.filter { it.stage == 4 }.sumOf { it.intervalMinutes }
                        val awake = night.filter { it.stage == 3 }.sumOf { it.intervalMinutes }
                        _health.update {
                            it.copy(
                                sleepMinutes = minutes,
                                sleepDeepMinutes = deep,
                                sleepLightMinutes = light,
                                sleepRemMinutes = rem,
                                sleepAwakeMinutes = awake,
                            )
                        }
                        log("✓ Tidur: $minutes menit (dalam $deep, ringan $light, REM $rem, terjaga $awake)")
                        writeSleepToHealthConnect(night)
                    } else {
                        log("Tidur: tidak ada slot tidur")
                    }
                }
            }
            3 -> {
                val readings = FcHealthDecode.decodeByteHistory(data)
                val bpm = readings?.maxByOrNull { it.order }?.value
                if (bpm != null) {
                    _health.update { it.copy(heartRateBpm = bpm) }
                    log("✓ Detak jantung: $bpm bpm (${readings.size} sampel)")
                    writeHeartRateToHealthConnect(type, readings)
                } else {
                    log("Detak jantung: tidak ada data")
                }
            }
            4 -> {
                val readings = FcHealthDecode.decodeByteHistory(data)
                val percent = readings?.maxByOrNull { it.order }?.value
                if (percent != null) {
                    _health.update { it.copy(spo2Percent = percent) }
                    log("✓ SpO₂: $percent% (${readings.size} sampel)")
                    writeSpo2ToHealthConnect(type, readings)
                } else {
                    log("SpO₂: tidak ada data")
                }
            }
            131 -> {
                val readings = FcHealthDecode.decodeMeasuredHistory(data)
                val bpm = readings?.maxByOrNull { it.order }?.value
                if (bpm != null) {
                    _health.update { it.copy(heartRateBpm = bpm) }
                    log("✓ Detak jantung terukur: $bpm bpm (${readings.size} sampel)")
                    writeHeartRateToHealthConnect(type, readings)
                } else {
                    log("Detak jantung terukur: tidak ada data")
                }
            }
            132 -> {
                val readings = FcHealthDecode.decodeMeasuredHistory(data)
                val percent = readings?.maxByOrNull { it.order }?.value
                if (percent != null) {
                    _health.update { it.copy(spo2Percent = percent) }
                    log("✓ SpO₂ terukur: $percent% (${readings.size} sampel)")
                    writeSpo2ToHealthConnect(type, readings)
                } else {
                    log("SpO₂ terukur: tidak ada data")
                }
            }
            else -> Unit
        }
    }

    private suspend fun handleTodayTotals(payload: ByteArray) {
        val totals = FcHealthDecode.decodeTodayTotals(payload)
        if (totals == null) {
            log("Total hari ini tidak bisa didecode (${payload.size} B)")
            return
        }
        _health.update {
            it.copy(
                steps = totals.steps,
                distanceMeters = totals.distanceMeters,
                caloriesKcal = totals.caloriesMilli / 1000.0,
                activeMinutes = totals.activeMinutes,
            )
        }
        log(
            "✓ Total hari ini: ${totals.steps} langkah · ${totals.distanceMeters} m · " +
                "${totals.caloriesMilli / 1000.0} kkal" +
                (totals.activeMinutes?.let { " · $it mnt aktif" } ?: "")
        )
        writeStepsToHealthConnect(totals.steps)
        if (totals.distanceMeters > 0L) {
            writeDistanceToHealthConnect(totals.distanceMeters)
        }
        if (totals.caloriesMilli > 0L) {
            writeCaloriesToHealthConnect(totals.caloriesMilli / 1000.0)
        }
    }

    private fun logHealthWrite(label: String, result: HealthWriter.WriteResult?) {
        if (result == null) return
        when (result) {
            HealthWriter.WriteResult.WRITTEN ->
                log("✓ Health Connect: $label")
            HealthWriter.WriteResult.UNAVAILABLE ->
                log("Health Connect: belum terpasang / tidak tersedia")
            HealthWriter.WriteResult.PERMISSION_MISSING ->
                log("Health Connect: izin $label belum diberikan (buka tab Kesehatan)")
        }
    }

    private suspend fun writeStepsToHealthConnect(steps: Long) {
        if (steps <= 0L) {
            log("Health Connect: langkah 0, tidak ditulis")
            return
        }
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = today.atStartOfDay(zone).toInstant()
        val end = Instant.now()
        val clientId = "o11-steps-$today"
        val result = runCatching {
            HealthWriter.writeSteps(appContext, steps, start, end, clientId)
        }.onFailure {
            log("Health Connect gagal (${it.javaClass.simpleName}): ${it.message}")
        }.getOrNull()
        logHealthWrite("$steps langkah ditulis ($clientId)", result)
    }

    private suspend fun writeDistanceToHealthConnect(meters: Long) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = today.atStartOfDay(zone).toInstant()
        val end = Instant.now()
        val clientId = "o11-dist-$today"
        val result = runCatching {
            HealthWriter.writeDistance(appContext, meters, start, end, clientId)
        }.onFailure {
            log("Health Connect jarak gagal (${it.javaClass.simpleName}): ${it.message}")
        }.getOrNull()
        logHealthWrite("$meters m jarak ditulis ($clientId)", result)
    }

    private suspend fun writeCaloriesToHealthConnect(kcal: Double) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = today.atStartOfDay(zone).toInstant()
        val end = Instant.now()
        val clientId = "o11-cal-$today"
        val result = runCatching {
            HealthWriter.writeActiveCalories(appContext, kcal, start, end, clientId)
        }.onFailure {
            log("Health Connect kalori gagal (${it.javaClass.simpleName}): ${it.message}")
        }.getOrNull()
        logHealthWrite("$kcal kkal ditulis ($clientId)", result)
    }

    private suspend fun writeHeartRateToHealthConnect(type: Int, readings: List<id.o11.protocol.FcTimedValue>) {
        val zone = ZoneId.systemDefault()
        val byDay = readings.groupBy { it.epochDay }
        for ((epochDay, list) in byDay) {
            val day = LocalDate.ofEpochDay(epochDay)
            val samples = list.map { r ->
                day.atStartOfDay(zone).plusMinutes(r.minuteOfDay.toLong()).toInstant() to r.value.toLong()
            }
            val clientId = "o11-hr-$type-$day"
            val result = runCatching {
                HealthWriter.writeHeartRate(appContext, samples, clientId)
            }.onFailure {
                log("Health Connect HR gagal (${it.javaClass.simpleName}): ${it.message}")
            }.getOrNull()
            logHealthWrite("HR ${samples.size} sampel ditulis ($clientId)", result)
        }
    }

    private suspend fun writeSpo2ToHealthConnect(type: Int, readings: List<id.o11.protocol.FcTimedValue>) {
        val zone = ZoneId.systemDefault()
        val latest = readings.maxByOrNull { it.order } ?: return
        val day = LocalDate.ofEpochDay(latest.epochDay)
        val time = day.atStartOfDay(zone).plusMinutes(latest.minuteOfDay.toLong()).toInstant()
        val clientId = "o11-spo2-$type-$day-${latest.minuteOfDay}"
        val result = runCatching {
            HealthWriter.writeOxygenSaturation(appContext, time, latest.value.toDouble(), clientId)
        }.onFailure {
            log("Health Connect SpO₂ gagal (${it.javaClass.simpleName}): ${it.message}")
        }.getOrNull()
        logHealthWrite("SpO₂ ${latest.value}% ditulis ($clientId)", result)
    }

    private suspend fun writeSleepToHealthConnect(nightSlots: List<id.o11.protocol.FcSleepSlot>) {
        if (nightSlots.isEmpty()) return
        val zone = ZoneId.systemDefault()
        val stages = nightSlots.map { slot ->
            val start = LocalDate.ofEpochDay(slot.epochDay).atStartOfDay(zone)
                .plusMinutes(slot.minuteOfDay.toLong()).toInstant()
            val end = start.plusSeconds(slot.intervalMinutes.toLong() * 60L)
            SleepSessionRecord.Stage(start, end, HealthWriter.mapSleepStage(slot.stage))
        }
        val sessionStart = stages.minOf { it.startTime }
        val sessionEnd = stages.maxOf { it.endTime }
        val firstDay = LocalDate.ofEpochDay(nightSlots.minOf { it.epochDay })
        val clientId = "o11-sleep-$firstDay"
        val result = runCatching {
            HealthWriter.writeSleepSession(appContext, sessionStart, sessionEnd, stages, clientId)
        }.onFailure {
            log("Health Connect tidur gagal (${it.javaClass.simpleName}): ${it.message}")
        }.getOrNull()
        logHealthWrite("tidur ${stages.size} tahap ditulis ($clientId)", result)
    }

    private suspend fun sendPacket(packet: FcPacket, label: String) = withContext(Dispatchers.IO) {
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

    suspend fun scanAndConnect(syncAfterConnect: Boolean = true) = withContext(Dispatchers.IO) {
        connectMutex.withLock {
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
                runPostConnectSetup(syncAfterConnect)
            } catch (e: Exception) {
                log("Gagal: ${e.message}")
            }
        }
    }

    /** Apply the user's connection preferences after the GATT link is up. */
    private suspend fun runPostConnectSetup(syncAfterConnect: Boolean) {
        val state = prefs.state.value
        requestBattery()
        delay(200)
        requestDeviceConfig()
        if (state.autoBind) {
            delay(200)
            sendBindEmpty()
            delay(150)
            sendBindAuth(state.userId)
        }
        if (state.autoLogin) {
            delay(200)
            sendLoginRequest(state.userId)
        }
        delay(150)
        sendTimeSync()
        if (syncAfterConnect && state.syncOnConnect) {
            scope.launch {
                delay(300)
                sendHealthSweep()
            }
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        connectMutex.withLock {
            runCatching { transport.disconnect() }
            log("Terputus")
        }
    }

    suspend fun pushNotification(pkg: String, title: String?, text: String?) {
        if (connectionState.value != ConnectionState.CONNECTED) {
            log("Belum terhubung — notifikasi tidak dikirim")
            return
        }
        val type = FcNotification.typeForPackage(pkg)
        val longFormat = _deviceInfo.value?.supports(FcFeature.LONG_NOTIFICATION) == true
        val name = title.orEmpty().ifBlank { "O11" }
        val body = text.orEmpty()
        try {
            sendPacket(
                FcNotification.packet(type, name, body, longFormat),
                "notifikasi $pkg (type=$type, long=$longFormat)",
            )
        } catch (e: Exception) {
            log("Gagal kirim notifikasi: ${e.message}")
        }
    }

    suspend fun findWatch() = probe("cari jam") { FcOps.findWatchRequest() }

    suspend fun sendBindEmpty() = probe("bind kosong") { FcAuth.bindRequest("") }

    suspend fun sendBindAuth(userId: String = "10000") = probe("bind $userId") { FcAuth.bindRequest(userId) }

    suspend fun sendLoginQuery() = probe("login query") { FcAuth.loginQuery() }

    suspend fun sendLoginRequest(userId: String = "10000") = probe("login $userId") { FcAuth.loginRequest(userId) }

    suspend fun sendUserInfo() = probe("profil") {
        FcOps.userInfoPacket(UserProfile.sanitize(true, 20, 170f, 50f))
    }

    suspend fun requestBattery() = probe("baterai") { FcOps.batteryRequest() }

    suspend fun requestDeviceConfig() = probe("info perangkat") { FcOps.configRequest() }

    suspend fun sendTimeSync() = probe("sinkron waktu") {
        FcTime.timeSyncPacket(System.currentTimeMillis(), ZoneId.systemDefault())
    }

    suspend fun sendHealthProbe(type: Int = 0) {
        _healthType.value = type
        probe("sync kesehatan type=$type") { FcHealth.syncRequest(type) }
    }

    /**
     * One tap: request each historical health type and wait for its stream to
     * complete before the next request (the watch cannot handle overlapping
     * syncs). Type 6 (respiration) is skipped because this watch floods 05/30
     * chunks with zeros and never closes that stream. Raw payloads go to
     * Logcat tag O11Fc.
     */
    suspend fun sendHealthSweep() = withContext(Dispatchers.IO) {
        if (!sweepRunning.compareAndSet(false, true)) {
            log("Sync kesehatan masih berjalan")
            return@withContext
        }
        if (connectionState.value != ConnectionState.CONNECTED) {
            sweepRunning.set(false)
            log("Belum terhubung — sync kesehatan dibatalkan")
            return@withContext
        }
        try {
            if (System.currentTimeMillis() - lastBatteryAtMs > 10_000L) {
                requestBattery()
                delay(300)
            }
            val types = listOf(1, 2, 3, 4, 5, 17, 18, 131, 132)
            for (type in types) {
                requestHealthType(type)
            }
            _healthType.value = null
            healthAssembler.reset()
            probe("total hari ini") { FcHealth.todayTotalsRequest() }
            delay(1200)
            probe("ukuran data") { FcHealth.syncSizeRequest() }
            delay(500)
            runCatching { prefs.markSynced() }
                .onFailure { log("Gagal menyimpan waktu sync: ${it.message}") }
        } finally {
            _healthType.value = null
            _healthSyncActive.value = false
            sweepRunning.set(false)
        }
    }

    private suspend fun requestHealthType(type: Int) {
        val before = healthCompletions.value
        healthAssembler.reset()
        _healthSyncActive.value = false
        _healthType.value = type
        try {
            sendPacket(FcHealth.syncRequest(type), "sync kesehatan type=$type")
        } catch (e: Exception) {
            log("Gagal kirim sync kesehatan type=$type: ${e.message}")
            _healthType.value = null
            return
        }
        val done = withTimeoutOrNull(6000L) {
            healthCompletions.first { it != before }
        }
        if (done == null) {
            log("Timeout sync kesehatan tipe $type")
            healthAssembler.reset()
            _healthSyncActive.value = false
        }
        _healthType.value = null
        delay(150)
    }

    private fun pickTarget(candidates: List<DeviceCandidate>): DeviceCandidate {
        val hints = listOf("O11", "ISW", "ICON")
        return candidates.firstOrNull { c ->
            val n = c.name?.uppercase().orEmpty()
            hints.any { n.contains(it) }
        } ?: candidates.first()
    }
}
