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
 * The vendor 128-bit UUIDs found in FitCloudPro (suffix
 * -3c17-d293-8e48-14fe2e4da212, classes `ia.f`/`ia.k`/`oa.d` in classes3.dex,
 * plus standard FFD3/FFD4/FFD5/FFD8 in `oa.e`/`ka.e`) belong to the RealSil
 * BES audio profile hierarchy — do NOT use them for the watch. The watch
 * connector (`ud.b`) holds a single discovered BluetoothGattCharacteristic;
 * its concrete UUIDs still need the phase-0 capture.
 */
object BleConfig {
    val SERVICE_UUID: UUID? = null
    val WRITE_CHARACTERISTIC_UUID: UUID? = null
    val NOTIFY_CHARACTERISTIC_UUID: UUID? = null

    /** Advertised-name hints to surface first. Unverified until phase0. */
    val CANDIDATE_NAME_HINTS = listOf("O11", "ISW-O11", "ISW_O11", "ISW", "Icon 2", "Icon2")
}
