package id.o11.companion.health

/**
 * Latest health snapshot decoded from the watch. Fields stay null until a
 * metric has actually been received and decoded.
 */
data class HealthSummary(
    val steps: Long? = null,
    val heartRateBpm: Int? = null,
    val spo2Percent: Int? = null,
    val sleepMinutes: Int? = null,
)
