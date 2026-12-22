package id.o11.companion.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import java.time.Instant
import java.time.ZoneId

/**
 * Health Connect writes. Every record carries a stable [Metadata.clientRecordId]
 * so re-syncs after a crash/retry are de-duplicated by the platform.
 */
object HealthWriter {

    enum class WriteResult {
        WRITTEN,
        UNAVAILABLE,
        PERMISSION_MISSING,
    }

    val REQUIRED_PERMISSIONS: Set<String> = setOf(
        HealthPermission.getWritePermission(StepsRecord::class),
        HealthPermission.getWritePermission(HeartRateRecord::class),
        HealthPermission.getWritePermission(SleepSessionRecord::class),
        HealthPermission.getWritePermission(OxygenSaturationRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
        HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class),
    )

    fun isAvailable(context: Context): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    suspend fun grantedPermissions(context: Context): Set<String> {
        if (!isAvailable(context)) return emptySet()
        return HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
    }

    suspend fun writeSteps(
        context: Context,
        count: Long,
        start: Instant,
        end: Instant,
        clientRecordId: String,
    ): WriteResult {
        if (!isAvailable(context)) return WriteResult.UNAVAILABLE
        val client = HealthConnectClient.getOrCreate(context)
        val granted = client.permissionController.getGrantedPermissions()
        if (HealthPermission.getWritePermission(StepsRecord::class) !in granted) {
            return WriteResult.PERMISSION_MISSING
        }
        val zone = ZoneId.systemDefault()
        client.insertRecords(
            listOf(
                StepsRecord(
                    count = count,
                    startTime = start,
                    endTime = end,
                    startZoneOffset = zone.rules.getOffset(start),
                    endZoneOffset = zone.rules.getOffset(end),
                    metadata = Metadata.unknownRecordingMethodWithId(clientRecordId),
                )
            )
        )
        return WriteResult.WRITTEN
    }
}
