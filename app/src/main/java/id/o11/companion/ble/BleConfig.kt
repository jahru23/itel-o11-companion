package id.o11.companion.ble

import java.util.UUID

/**
 * GATT configuration for the itel ISW-O11.
 *
 * TODO(phase0): fill these in from the real device — GATT service discovery
 * via nRF Connect and/or an HCI snoop capture of FitCloudPro connecting to
 * the watch. They are intentionally null until then: the transport refuses
 * to guess a profile and fail mysteriously mid-connection.
 *
 * Solved in phase 0 (2026-12-21): `kd.j`'s constructor builds the connector
 * config with mainServiceUUID=000001ff-3c17-d293-8e48-14fe2e4da212,
 * mainWriteUUID=0000ff02-0000-1000-8000-00805f9b34fb and
 * mainNotifyUUID=0000ff03-0000-1000-8000-00805f9b34fb — exactly the profile
 * exposed by the physical ISW-O11 (verified over GATT on device).
 * The other vendor services on the watch (d0ff/6287 profiles, classes
 * `ia.f`/`ia.k`/`oa.d` in classes3.dex) belong to the RealSil BES audio
 * stack and are not used by the watch connector.
 */
object BleConfig {
    val SERVICE_UUID: UUID? = UUID.fromString("000001ff-3c17-d293-8e48-14fe2e4da212")
    val WRITE_CHARACTERISTIC_UUID: UUID? = UUID.fromString("0000ff02-0000-1000-8000-00805f9b34fb")
    val NOTIFY_CHARACTERISTIC_UUID: UUID? = UUID.fromString("0000ff03-0000-1000-8000-00805f9b34fb")

    /** Advertised-name hints to surface first. Unverified until phase0. */
    val CANDIDATE_NAME_HINTS = listOf("O11", "ISW-O11", "ISW_O11", "ISW", "Icon 2", "Icon2")
}
