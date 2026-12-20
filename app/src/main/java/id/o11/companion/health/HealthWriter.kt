package id.o11.companion.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.records.StepsRecord
import java.time.Instant
import java.time.ZoneOffset

/**
 * Health Connect writes. Every record carries a stable [Metadata.clientRecordId]
 * so re-syncs after a crash/retry are de-duplicated by the platform.
 */
object HealthWriter {

    fun isAvailable(context: Context): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    suspend fun writeSteps(
        context: Context,
        count: Long,
        start: Instant,
        end: Instant,
        clientRecordId: String,
    ): Boolean {
        if (!isAvailable(context)) return false
        val client = HealthConnectClient.getOrCreate(context)
        client.insertRecords(
            listOf(
                StepsRecord(
                    count = count,
                    startTime = start,
                    endTime = end,
                    startZoneOffset = ZoneOffset.UTC,
                    endZoneOffset = ZoneOffset.UTC,
                    metadata = Metadata.unknownRecordingMethodWithId(clientRecordId),
                )
            )
        )
        return true
    }
}
