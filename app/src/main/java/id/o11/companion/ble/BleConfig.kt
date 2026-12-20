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
 * Candidate 128-bit UUIDs seen as strings in FitCloudPro (unattributed —
 * may belong to the RealSil audio SDK rather than the watch):
 * 000001ff-, 000002fd-, 00006287-, 00006387-, 00006487-, 00006587-,
 * 00009966-, 0000aa55-, 0000d0ff- all with suffix -3c17-d293-8e48-14fe2e4da212.
 */
object BleConfig {
    val SERVICE_UUID: UUID? = null
    val WRITE_CHARACTERISTIC_UUID: UUID? = null
    val NOTIFY_CHARACTERISTIC_UUID: UUID? = null

    /** Advertised-name hints to surface first. Unverified until phase0. */
    val CANDIDATE_NAME_HINTS = listOf("O11", "ISW-O11", "ISW_O11", "ISW", "Icon 2", "Icon2")
}
