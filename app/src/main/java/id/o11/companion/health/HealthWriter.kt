package id.o11.companion.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Percentage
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

    private suspend fun writeIfPermitted(
        context: Context,
        permission: String,
        record: Record,
    ): WriteResult {
        if (!isAvailable(context)) return WriteResult.UNAVAILABLE
        val client = HealthConnectClient.getOrCreate(context)
        val granted = client.permissionController.getGrantedPermissions()
        if (permission !in granted) return WriteResult.PERMISSION_MISSING
        client.insertRecords(listOf(record))
        return WriteResult.WRITTEN
    }

    suspend fun writeSteps(
        context: Context,
        count: Long,
        start: Instant,
        end: Instant,
        clientRecordId: String,
    ): WriteResult {
        val safeEnd = maxOf(end, start.plusSeconds(1))
        val zone = ZoneId.systemDefault()
        return writeIfPermitted(
            context,
            HealthPermission.getWritePermission(StepsRecord::class),
            StepsRecord(
                count = count,
                startTime = start,
                endTime = safeEnd,
                startZoneOffset = zone.rules.getOffset(start),
                endZoneOffset = zone.rules.getOffset(safeEnd),
                metadata = Metadata.unknownRecordingMethodWithId(clientRecordId),
            ),
        )
    }

    suspend fun writeDistance(
        context: Context,
        meters: Long,
        start: Instant,
        end: Instant,
        clientRecordId: String,
    ): WriteResult {
        val safeEnd = maxOf(end, start.plusSeconds(1))
        val zone = ZoneId.systemDefault()
        return writeIfPermitted(
            context,
            HealthPermission.getWritePermission(DistanceRecord::class),
            DistanceRecord(
                startTime = start,
                startZoneOffset = zone.rules.getOffset(start),
                endTime = safeEnd,
                endZoneOffset = zone.rules.getOffset(safeEnd),
                distance = Length.meters(meters.toDouble()),
                metadata = Metadata.unknownRecordingMethodWithId(clientRecordId),
            ),
        )
    }

    suspend fun writeActiveCalories(
        context: Context,
        kcal: Double,
        start: Instant,
        end: Instant,
        clientRecordId: String,
    ): WriteResult {
        val safeEnd = maxOf(end, start.plusSeconds(1))
        val zone = ZoneId.systemDefault()
        return writeIfPermitted(
            context,
            HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class),
            ActiveCaloriesBurnedRecord(
                startTime = start,
                startZoneOffset = zone.rules.getOffset(start),
                endTime = safeEnd,
                endZoneOffset = zone.rules.getOffset(safeEnd),
                energy = Energy.kilocalories(kcal),
                metadata = Metadata.unknownRecordingMethodWithId(clientRecordId),
            ),
        )
    }

    suspend fun writeHeartRate(
        context: Context,
        samples: List<Pair<Instant, Long>>,
        clientRecordId: String,
    ): WriteResult {
        if (samples.isEmpty()) return WriteResult.WRITTEN
        val start = samples.minOf { it.first }
        val maxTime = samples.maxOf { it.first }
        val end = maxOf(maxTime, start.plusSeconds(1))
        val zone = ZoneId.systemDefault()
        return writeIfPermitted(
            context,
            HealthPermission.getWritePermission(HeartRateRecord::class),
            HeartRateRecord(
                startTime = start,
                startZoneOffset = zone.rules.getOffset(start),
                endTime = end,
                endZoneOffset = zone.rules.getOffset(end),
                samples = samples.map { (time, bpm) -> HeartRateRecord.Sample(time, bpm) },
                metadata = Metadata.unknownRecordingMethodWithId(clientRecordId),
            ),
        )
    }

    suspend fun writeOxygenSaturation(
        context: Context,
        time: Instant,
        percent: Double,
        clientRecordId: String,
    ): WriteResult {
        val zone = ZoneId.systemDefault()
        return writeIfPermitted(
            context,
            HealthPermission.getWritePermission(OxygenSaturationRecord::class),
            OxygenSaturationRecord(
                time = time,
                zoneOffset = zone.rules.getOffset(time),
                percentage = Percentage(percent),
                metadata = Metadata.unknownRecordingMethodWithId(clientRecordId),
            ),
        )
    }

    suspend fun writeSleepSession(
        context: Context,
        start: Instant,
        end: Instant,
        stages: List<SleepSessionRecord.Stage>,
        clientRecordId: String,
    ): WriteResult {
        val safeEnd = maxOf(end, start.plusSeconds(1))
        val zone = ZoneId.systemDefault()
        val validStages = stages.filter { it.endTime.isAfter(it.startTime) }
        return writeIfPermitted(
            context,
            HealthPermission.getWritePermission(SleepSessionRecord::class),
            SleepSessionRecord(
                startTime = start,
                startZoneOffset = zone.rules.getOffset(start),
                endTime = safeEnd,
                endZoneOffset = zone.rules.getOffset(safeEnd),
                metadata = Metadata.unknownRecordingMethodWithId(clientRecordId),
                title = null,
                notes = null,
                stages = validStages,
            ),
        )
    }

    fun mapSleepStage(fcStage: Int): Int = when (fcStage) {
        1 -> SleepSessionRecord.STAGE_TYPE_DEEP
        2 -> SleepSessionRecord.STAGE_TYPE_LIGHT
        3 -> SleepSessionRecord.STAGE_TYPE_AWAKE
        4 -> SleepSessionRecord.STAGE_TYPE_REM
        else -> SleepSessionRecord.STAGE_TYPE_UNKNOWN
    }
}
