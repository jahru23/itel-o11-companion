package id.o11.companion.device

import id.o11.protocol.BleTransport
import id.o11.protocol.Command
import id.o11.protocol.ConnectionState
import id.o11.protocol.DeviceCandidate
import id.o11.protocol.Frame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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

    init {
        scope.launch {
            transport.incomingFrames.collect { frame ->
                // Real dispatch table arrives with the phase0 protocol mapping.
                _message.value = "Frame masuk: type=${frame.type} (${frame.payload.size} B)"
            }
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
