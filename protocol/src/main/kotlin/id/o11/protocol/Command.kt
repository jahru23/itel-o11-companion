package id.o11.protocol

/**
 * Command types for OUR framing (see [Frame]).
 *
 * Codes below are provisional assignments for our own app design.
 * TODO(phase0): replace/confirm against the real ISW-O11 wire protocol once
 * the GATT configuration and a capture from FitCloudPro are available.
 * Do not send these bytes to a real watch before that mapping exists.
 */
enum class Command(val typeCode: Int) {
    DEVICE_INFO(0x01),
    SYNC_TIME(0x02),
    GET_BATTERY(0x03),
    SET_USER_PROFILE(0x04),
    HEALTH_SYNC(0x10),
    HEALTH_REALTIME(0x11),
    NOTIFICATION_PUSH(0x20),
    FIND_DEVICE(0x30),
    FIND_PHONE(0x31),
    MUSIC_COMMAND(0x40),
    ACK(0x7F),
    ERROR(0x7E),
}

data class DeviceCandidate(
    val address: String,
    val name: String?,
    val rssi: Int = 0,
)
