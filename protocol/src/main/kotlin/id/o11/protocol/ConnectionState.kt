package id.o11.protocol

/**
 * Connection state of the companion device.
 *
 * The first six values mirror the state names observed in FitCloudPro's
 * obfuscated enum `Sa.b` during static REA (ordinals 0..5):
 * NO_DEVICE, BT_DISABLED, DISCONNECTED, PRE_CONNECTING, CONNECTING, CONNECTED.
 * Names here are our own clean-room equivalents.
 */
enum class ConnectionState {
    NO_DEVICE,
    BT_DISABLED,
    DISCONNECTED,
    PRE_CONNECTING,
    CONNECTING,
    CONNECTED,
    ERROR,
}
