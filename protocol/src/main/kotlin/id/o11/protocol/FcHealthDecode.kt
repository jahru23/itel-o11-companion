package id.o11.protocol

import java.time.LocalDate

/** Decoded 05/22 today totals: steps, distance, calories, optional active minutes. */
data class FcTodayTotals(
    val steps: Long,
    val distanceMeters: Long,
    val caloriesMilli: Long,
    val activeMinutes: Int?,
)

/** A dated history value (local date + minute of day) and its numeric value. */
data class FcTimedValue(
    val epochDay: Long,
    val minuteOfDay: Int,
    val value: Int,
) {
    /** Sortable order key: day then minute. */
    val order: Long get() = epochDay * 1440L + minuteOfDay
}

/** A step-history record; optional fields depend on the device's record layout. */
data class FcStepRecord(
    val epochDay: Long,
    val minuteOfDay: Int,
    val steps: Int,
    val distanceCentimetres: Int?,
    val caloriesMilli: Int?,
    val activeMinutes: Int?,
)

/** One sleep stage slot: stage 1 deep, 2 light, 3 awake, 4 REM. */
data class FcSleepSlot(
    val epochDay: Long,
    val minuteOfDay: Int,
    val stage: Int,
    val intervalMinutes: Int,
)

data class FcBlock(
    val count: Int,
    val epochDay: Long,
    val startMinuteOfDay: Int,
    val interval: Int,
    val records: List<ByteArray>,
)

/**
 * Decoders for Fc health payloads (cmd 5). Wire facts: 05/01 requests a
 * history type, 05/07 opens a stream (BE32 declared size), 05/30 carries the
 * stream pieces, 05/08 closes it with BE32 total. History streams are
 * `[count u16 BE][packed date u16 BE][start minute u16 BE][interval u16 BE]`
 * followed by `count` records; blocks repeat until the stream ends.
 */
object FcHealthDecode {

    fun decodeTodayTotals(payload: ByteArray): FcTodayTotals? {
        if (payload.size < 30) return null
        return FcTodayTotals(
            steps = u32(payload, 0),
            distanceMeters = u32(payload, 4),
            caloriesMilli = u32(payload, 8),
            activeMinutes = if (payload.size >= 32) u16(payload, 30) else null,
        )
    }

    /** Blocks of 1-byte samples (heart rate type 3, SpO2 type 4, sleep slots type 2). */
    fun decodeBlocks(data: ByteArray, recordLength: Int): List<FcBlock>? {
        if (recordLength <= 0) return null
        val blocks = mutableListOf<FcBlock>()
        var offset = 0
        while (offset < data.size) {
            if (offset + 8 > data.size) return null
            val count = u16(data, offset)
            val packedDate = u16(data, offset + 2)
            val startMinute = u16(data, offset + 4)
            val interval = u16(data, offset + 6)
            val bodyLength = count * recordLength
            if (offset + 8 + bodyLength > data.size) return null
            val date = unpackDate(packedDate) ?: return null
            val records = ArrayList<ByteArray>(count)
            var recOffset = offset + 8
            repeat(count) {
                records += data.copyOfRange(recOffset, recOffset + recordLength)
                recOffset += recordLength
            }
            blocks += FcBlock(
                count = count,
                epochDay = date.toEpochDay(),
                startMinuteOfDay = startMinute,
                interval = interval,
                records = records,
            )
            offset = recOffset
        }
        return blocks
    }

    /**
     * 1-byte history values (HR type 3, SpO2 type 4). Zero marks a slot with
     * no reading and is dropped.
     */
    fun decodeByteHistory(data: ByteArray): List<FcTimedValue>? {
        val blocks = decodeBlocks(data, 1) ?: return null
        val out = mutableListOf<FcTimedValue>()
        for (block in blocks) {
            block.records.forEachIndexed { index, record ->
                val value = record[0].toInt() and 0xFF
                if (value != 0) {
                    val (day, minute) = timeAt(block, index, block.interval)
                    out += FcTimedValue(day, minute, value)
                }
            }
        }
        return out
    }

    /** Measured history (types 131/132): 5-byte `[packed time u32 BE][value]` records. */
    fun decodeMeasuredHistory(data: ByteArray): List<FcTimedValue>? {
        val blocks = decodeBlocks(data, 5) ?: return null
        val out = mutableListOf<FcTimedValue>()
        for (block in blocks) {
            for (record in block.records) {
                val value = record[4].toInt() and 0xFF
                if (value == 0) continue
                val word = u32(record, 0).toInt()
                val year = 2000 + ((word ushr 26) and 0x3F)
                val month = (word ushr 22) and 0x0F
                val day = (word ushr 17) and 0x1F
                val hour = (word ushr 12) and 0x1F
                val minute = (word ushr 6) and 0x3F
                val date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: continue
                out += FcTimedValue(date.toEpochDay(), hour * 60 + minute, value)
            }
        }
        return out
    }

    /**
     * Step history (type 1). Record length varies: 2 (steps), 6 (+distance,
     * calories) or 8 (+active minutes). Tries the layouts and accepts the one
     * that consumes the whole stream.
     */
    fun decodeStepHistory(data: ByteArray): List<FcStepRecord>? {
        for (recordLength in intArrayOf(8, 6, 2)) {
            val blocks = decodeBlocks(data, recordLength) ?: continue
            if (blocks.isEmpty() && data.isNotEmpty()) continue
            val out = mutableListOf<FcStepRecord>()
            for (block in blocks) {
                block.records.forEachIndexed { index, record ->
                    val (day, minute) = timeAt(block, index, block.interval)
                    out += FcStepRecord(
                        epochDay = day,
                        minuteOfDay = minute,
                        steps = u16(record, 0),
                        distanceCentimetres = if (recordLength >= 6) u16(record, 2) else null,
                        caloriesMilli = if (recordLength >= 6) u16(record, 4) else null,
                        activeMinutes = if (recordLength >= 8) u16(record, 6) else null,
                    )
                }
            }
            return out
        }
        return null
    }

    /** Byte-slot sleep history (type 2): each record is one stage over `interval` minutes. */
    fun decodeSleepSlots(data: ByteArray): List<FcSleepSlot>? {
        val blocks = decodeBlocks(data, 1) ?: return null
        val out = mutableListOf<FcSleepSlot>()
        for (block in blocks) {
            val interval = if (block.interval > 0) block.interval else 5
            block.records.forEachIndexed { index, record ->
                val stage = record[0].toInt() and 0xFF
                val (day, minute) = timeAt(block, index, interval)
                out += FcSleepSlot(day, minute, stage, interval)
            }
        }
        return out
    }

    /**
     * The most recent sleep night as one contiguous cluster of valid stage
     * slots (deep=1, light=2, awake=3, REM=4). Clusters are split by gaps
     * longer than 3 hours so midnight-crossing sleep stays together.
     */
    fun latestNightSlots(slots: List<FcSleepSlot>): List<FcSleepSlot> {
        val valid = slots.filter { it.stage in 1..4 }
        if (valid.isEmpty()) return emptyList()
        val sorted = valid.sortedBy { it.epochDay * 1440L + it.minuteOfDay }
        val clusters = mutableListOf<MutableList<FcSleepSlot>>()
        var current = mutableListOf(sorted.first())
        for (slot in sorted.drop(1)) {
            val prev = current.last()
            val prevEnd = prev.epochDay * 1440L + prev.minuteOfDay + prev.intervalMinutes
            val start = slot.epochDay * 1440L + slot.minuteOfDay
            if (start - prevEnd > 180L) {
                clusters += current
                current = mutableListOf(slot)
            } else {
                current += slot
            }
        }
        clusters += current
        return clusters.last()
    }
    /**
     * Sleep slots that count as asleep (deep=1, light=2, REM=4) in the most
     * recent night. Returns total minutes (or null when there are no sleep slots).
     */
    fun sleepMinutesLatestNight(slots: List<FcSleepSlot>): Int? {
        val asleep = latestNightSlots(slots).filter { it.stage == 1 || it.stage == 2 || it.stage == 4 }
        if (asleep.isEmpty()) return null
        return asleep.sumOf { it.intervalMinutes }
    }

    private fun timeAt(block: FcBlock, index: Int, interval: Int): Pair<Long, Int> {
        val totalMinutes = block.startMinuteOfDay + index * interval
        return Pair(block.epochDay + totalMinutes / 1440, totalMinutes % 1440)
    }

    private fun unpackDate(packed: Int): LocalDate? {
        val year = 2000 + ((packed shr 9) and 0x3F)
        val month = (packed shr 5) and 0x0F
        val day = packed and 0x1F
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)

    private fun u32(bytes: ByteArray, offset: Int): Long =
        ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)
}
