package id.o11.companion.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import id.o11.protocol.BleTransport
import id.o11.protocol.ConnectionState
import id.o11.protocol.DeviceCandidate
import id.o11.protocol.Frame
import id.o11.protocol.FrameParser
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Android GATT transport. Skeleton-grade on purpose:
 * - scan / connect / discover / MTU / chunked write / notification intake work,
 * - but the concrete service/characteristic UUIDs come from [BleConfig]
 *   (phase 0 capture), and connect() fails loudly while they are unset.
 */
@SuppressLint("MissingPermission")
class AndroidBleTransport(private val context: Context) : BleTransport {

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager?
    private val adapter get() = bluetoothManager?.adapter

    private val _state = MutableStateFlow(ConnectionState.NO_DEVICE)
    override val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private val _incoming = MutableSharedFlow<Frame>(extraBufferCapacity = 64)
    override val incomingFrames: SharedFlow<Frame> = _incoming.asSharedFlow()

    private val _discovered = MutableStateFlow<List<String>>(emptyList())
    override val discoveredServices: StateFlow<List<String>> = _discovered.asStateFlow()

    private val _raw = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    override val rawIncoming: SharedFlow<ByteArray> = _raw.asSharedFlow()

    private val parser = FrameParser()
    private val writeMutex = Mutex()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var gatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null
    private var mtu: Int = 23
    private var connectContinuation: CancellableContinuation<Unit>? = null

    // Serialized GATT operation tracking: the Android stack accepts one
    // outstanding operation; issuing while busy makes calls return false.
    private val opLock = Any()
    @Volatile private var gattBusy: Boolean = false
    private var opContinuation: CancellableContinuation<Unit>? = null

    private fun beginOp(): Boolean = synchronized(opLock) {
        if (gattBusy) false else {
            gattBusy = true
            true
        }
    }

    private fun endOp() {
        val cont: CancellableContinuation<Unit>?
        synchronized(opLock) {
            gattBusy = false
            cont = opContinuation
            opContinuation = null
        }
        if (cont != null && cont.isActive) cont.resume(Unit)
    }

    private suspend fun awaitIdle(timeoutMs: Long = 8000) {
        val start = System.currentTimeMillis()
        while (gattBusy && System.currentTimeMillis() - start < timeoutMs) {
            kotlinx.coroutines.delay(50)
        }
        if (gattBusy) Log.w("O11Transport", "awaitIdle timeout, proceeding anyway")
    }

    private suspend fun awaitOpDone(timeoutMs: Long = 6000) {
        var myCont: CancellableContinuation<Unit>? = null
        val awaited = suspendCancellableCoroutine<Unit> { c ->
            myCont = c
            synchronized(opLock) {
                if (!gattBusy) c.resume(Unit) else opContinuation = c
            }
        }
        val completed = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { awaited }
        if (completed == null) Log.w("O11Transport", "GATT op completion timeout after ${timeoutMs}ms")
        synchronized(opLock) {
            if (opContinuation === myCont) opContinuation = null
            gattBusy = false
        }
    }

    override suspend fun scanOnce(timeoutMs: Long): List<DeviceCandidate> {
        val btAdapter = adapter
        if (btAdapter == null) {
            _state.value = ConnectionState.NO_DEVICE
            return emptyList()
        }
        if (!btAdapter.isEnabled) {
            _state.value = ConnectionState.BT_DISABLED
            return emptyList()
        }
        if (Build.VERSION.SDK_INT >= 31 &&
            context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("BLUETOOTH_SCAN not granted")
        }
        val scanner = btAdapter.bluetoothLeScanner ?: return emptyList()
        val found = linkedMapOf<String, DeviceCandidate>()
        return suspendCancellableCoroutine { cont ->
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val device = result.device
                    found[device.address] = DeviceCandidate(
                        address = device.address,
                        name = result.scanRecord?.deviceName ?: device.name,
                        rssi = result.rssi,
                    )
                }

                override fun onScanFailed(errorCode: Int) {
                    if (cont.isActive) cont.resumeWithException(
                        IllegalStateException("BLE scan failed: $errorCode")
                    )
                }
            }
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner.startScan(null, settings, callback)
            val stopRunnable = Runnable {
                runCatching { scanner.stopScan(callback) }
                if (cont.isActive) {
                    val sorted = found.values.sortedByDescending { it.rssi }
                    _state.value = ConnectionState.DISCONNECTED
                    cont.resume(sorted)
                }
            }
            mainHandler.postDelayed(stopRunnable, timeoutMs)
            cont.invokeOnCancellation {
                mainHandler.removeCallbacks(stopRunnable)
                runCatching { scanner.stopScan(callback) }
            }
        }
    }

    override suspend fun connect(candidate: DeviceCandidate) {
        // Only one GATT client per watch: a second connect while one is open
        // makes Android deliver every notification once per client (4x with
        // four taps on Pindai), corrupting the Fc stream parser.
        gatt?.let { old ->
            runCatching { old.disconnect(); old.close() }
        }
        gatt = null
        val btAdapter = adapter ?: throw IllegalStateException("Bluetooth unavailable")
        val serviceUuid = BleConfig.SERVICE_UUID
        val writeUuid = BleConfig.WRITE_CHARACTERISTIC_UUID
        _state.value = ConnectionState.PRE_CONNECTING
        val device: BluetoothDevice = btAdapter.getRemoteDevice(candidate.address)
        return suspendCancellableCoroutine { cont ->
            connectContinuation = cont
            _state.value = ConnectionState.CONNECTING
            gatt = if (Build.VERSION.SDK_INT >= 23) {
                device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                @Suppress("DEPRECATION")
                device.connectGatt(context, false, gattCallback)
            }
            cont.invokeOnCancellation {
                connectContinuation = null
                gatt?.close()
                gatt = null
            }
        }.also {
            // Reached only when services were discovered.
            if (serviceUuid == null || writeUuid == null) {
                throw IllegalStateException(
                    "GATT profile not configured yet (phase0: capture from FitCloudPro/O11 needed)"
                )
            }
        }
    }

    override suspend fun write(frame: Frame) {
        writeRaw(Frame.encode(frame.type, frame.payload))
    }

    override suspend fun writeRaw(bytes: ByteArray) {
        val g = gatt ?: throw IllegalStateException("Not connected")
        val characteristic = writeCharacteristic
            ?: throw IllegalStateException("Write characteristic not configured (phase0)")
        writeMutex.withLock {
            val chunkSize = (mtu - 3).coerceAtLeast(20)
            var offset = 0
            while (offset < bytes.size) {
                val end = minOf(offset + chunkSize, bytes.size)
                @Suppress("DEPRECATION")
                characteristic.value = bytes.copyOfRange(offset, end)
                var submitted = false
                var tries = 0
                while (!submitted && tries < 4) {
                    awaitIdle()
                    if (beginOp()) {
                        @Suppress("DEPRECATION")
                        submitted = g.writeCharacteristic(characteristic)
                        if (!submitted) endOp()
                    }
                    if (!submitted) {
                        tries++
                        kotlinx.coroutines.delay(300)
                    }
                }
                if (!submitted) throw IllegalStateException("GATT write refused at offset $offset")
                awaitOpDone()
                offset = end
            }
        }
    }

    override suspend fun disconnect() {
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        writeCharacteristic = null
        _state.value = ConnectionState.DISCONNECTED
    }

    private val gattCallback = object : BluetoothGattCallback() {
        private fun isCurrent(g: BluetoothGatt): Boolean {
            if (gatt !== g) {
                runCatching { g.close() }
                return false
            }
            return true
        }

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (!isCurrent(g)) return
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                _state.value = ConnectionState.CONNECTING
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                endOp()
                writeCharacteristic = null
                gatt = null
                connectContinuation?.let {
                    if (it.isActive) it.resumeWithException(
                        IllegalStateException("Disconnected during connect (status=$status)")
                    )
                }
                connectContinuation = null
                _state.value = ConnectionState.DISCONNECTED
                g.close()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (!isCurrent(g)) return
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _state.value = ConnectionState.ERROR
                connectContinuation?.let {
                    if (it.isActive) it.resumeWithException(
                        IllegalStateException("Service discovery failed: $status")
                    )
                }
                connectContinuation = null
                return
            }
            val tree = g.services.flatMap { svc ->
                val chars = svc.characteristics.map { ch ->
                    "  CHAR ${ch.uuid} props=${describeProps(ch.properties)}"
                }
                listOf("SERVICE ${svc.uuid}") + chars
            }
            _discovered.value = tree
            tree.forEach { Log.i("O11Transport", it) }
            // NOTE: no requestMtu here — issuing MTU+CCCD+reads concurrently left
            // the Android stack busy forever (observed on device). Default MTU
            // negotiation by the stack is fine; writeRaw chunks accordingly.
            val serviceUuid = BleConfig.SERVICE_UUID
            val writeUuid = BleConfig.WRITE_CHARACTERISTIC_UUID
            val notifyUuid = BleConfig.NOTIFY_CHARACTERISTIC_UUID
            if (serviceUuid != null && writeUuid != null) {
                val service = g.getService(serviceUuid)
                writeCharacteristic = service?.getCharacteristic(writeUuid)
                if (notifyUuid != null) {
                    service?.getCharacteristic(notifyUuid)?.let { ch ->
                        g.setCharacteristicNotification(ch, true)
                        val cccd = ch.getDescriptor(
                            java.util.UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
                        )
                        if (cccd != null && beginOp()) {
                            @Suppress("DEPRECATION")
                            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            @Suppress("DEPRECATION")
                            val descSubmitted = g.writeDescriptor(cccd)
                            if (!descSubmitted) endOp()
                            Log.i("O11Transport", "CCCD write submitted=$descSubmitted for ${ch.uuid}")
                        }
                    }
                }
            }
            _state.value = ConnectionState.CONNECTED
            connectContinuation?.let { if (it.isActive) it.resume(Unit) }
            connectContinuation = null
            // Phase-0 read probe (read-only, harmless): device name, then notify-char
            // value chained from its callback. Retry while the GATT queue is busy.
            val probe = object : Runnable {
                var attempts: Int = 0
                override fun run() {
                    if (gatt !== g) return
                    val ok = runCatching {
                        val nameChar = g.getService(
                            java.util.UUID.fromString("00001800-0000-1000-8000-00805f9b34fb")
                        )?.getCharacteristic(
                            java.util.UUID.fromString("00002a00-0000-1000-8000-00805f9b34fb")
                        )
                        if (nameChar == null || !beginOp()) {
                            false
                        } else {
                            val submitted = g.readCharacteristic(nameChar)
                            if (!submitted) endOp()
                            submitted
                        }
                    }.getOrDefault(false)
                    Log.i("O11Transport", "probe read 2a00 submitted=$ok attempt=$attempts")
                    if (!ok && attempts < 4) {
                        attempts++
                        mainHandler.postDelayed(this, 1500)
                    }
                }
            }
            mainHandler.postDelayed(probe, 1200)
        }

        override fun onMtuChanged(g: BluetoothGatt, mtuValue: Int, status: Int) {
            if (!isCurrent(g)) return
            if (status == BluetoothGatt.GATT_SUCCESS) mtu = mtuValue
            endOp()
        }

        override fun onDescriptorWrite(
            g: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            if (!isCurrent(g)) return
            Log.i("O11Transport", "descriptorWrite ${descriptor.uuid} status=$status")
            endOp()
        }

        override fun onCharacteristicWrite(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (!isCurrent(g)) return
            Log.i("O11Transport", "charWrite ${characteristic.uuid} status=$status")
            endOp()
        }

        override fun onCharacteristicRead(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            if (!isCurrent(g)) return
            endOp()
            val hex = value.joinToString(" ") { "%02x".format(it) }
            val text = value.toString(Charsets.UTF_8).filter { it.code in 32..126 }
            val line = "VALUE ${characteristic.uuid} = $hex  text=\"$text\""
            Log.i("O11Transport", line)
            _discovered.value = _discovered.value + line
            // Chain: after the device-name read completes, read the notify char value.
            if (characteristic.uuid == java.util.UUID.fromString("00002a00-0000-1000-8000-00805f9b34fb")) {
                val notifyChar = BleConfig.NOTIFY_CHARACTERISTIC_UUID?.let { u ->
                    g.getService(BleConfig.SERVICE_UUID)?.getCharacteristic(u)
                }
                val submitted = if (notifyChar != null && beginOp()) {
                    val s = g.readCharacteristic(notifyChar)
                    if (!s) endOp()
                    s
                } else {
                    false
                }
                Log.i("O11Transport", "probe read ff03 submitted=$submitted")
            }
        }

        override fun onCharacteristicChanged(
            g: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (!isCurrent(g)) return
            val hex = value.joinToString(" ") { "%02x".format(it) }
            Log.i("O11Transport", "NOTIFY ${characteristic.uuid}: $hex")
            _raw.tryEmit(value.copyOf())
            for (frame in parser.feed(value)) {
                _incoming.tryEmit(frame)
            }
        }
    }

    private fun describeProps(properties: Int): String {
        val p = BluetoothGattCharacteristic.PROPERTY_READ
        val parts = mutableListOf<String>()
        if (properties and p != 0) parts += "READ"
        if (properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) parts += "WRITE_NR"
        if (properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) parts += "WRITE"
        if (properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) parts += "NOTIFY"
        if (properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) parts += "INDICATE"
        return if (parts.isEmpty()) "0x${properties.toString(16)}" else parts.joinToString("+")
    }
}
