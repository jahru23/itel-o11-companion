package id.o11.protocol

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Platform BLE transport abstraction. The Android implementation lives in
 * the :app module and is backed by the platform GATT APIs.
 * Frame encode/decode stays in this module so it is unit-testable off-device.
 */
interface BleTransport {
    val state: StateFlow<ConnectionState>
    val incomingFrames: SharedFlow<Frame>

    /** Human-readable GATT tree from the last service discovery (phase-0 inspection aid). */
    val discoveredServices: StateFlow<List<String>>

    /** Scan (with timeout inside the implementation) and return nearby candidates. */
    suspend fun scanOnce(timeoutMs: Long = 10_000): List<DeviceCandidate>

    suspend fun connect(candidate: DeviceCandidate)

    /** Encode + write chunked to the device characteristic. */
    suspend fun write(frame: Frame)

    /** Raw notify bytes from the device (before our own framing parser). */
    val rawIncoming: SharedFlow<ByteArray>

    /** Write pre-encoded wire bytes chunked to the device characteristic. */
    suspend fun writeRaw(bytes: ByteArray)

    suspend fun disconnect()
}
