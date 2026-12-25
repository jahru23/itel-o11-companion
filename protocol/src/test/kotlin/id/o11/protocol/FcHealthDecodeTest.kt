package id.o11.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FcHealthDecodeTest {

    private fun hex(text: String): ByteArray =
        ByteArray(text.length / 2) { i ->
            text.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }

    @Test
    fun todayTotalsWithActiveMinutes() {
        val value = hex("00001f40000017700004e3f4000000000000000000000000000000000000002d")
        val totals = FcHealthDecode.decodeTodayTotals(value)
        assertNotNull(totals)
        assertEquals(8_000L, totals!!.steps)
        assertEquals(6_000L, totals.distanceMeters)
        assertEquals(320_500L, totals.caloriesMilli)
        assertEquals(45, totals.activeMinutes)
    }

    @Test
    fun todayTotalsWithoutActiveMinutesOrTooShort() {
        val value = hex("00001f40000017700004e3f4000000000000000000000000000000000000")
        assertNull(FcHealthDecode.decodeTodayTotals(value)!!.activeMinutes)
        assertNull(FcHealthDecode.decodeTodayTotals(ByteArray(29)))
    }

    @Test
    fun byteHistoryReadsThreeRecordsAndDropsZeros() {
        // 2026-11-28 start 23:00 interval 30min, count 3: 72, 65, 0
        val stream = hex("0003357c0564001e484100")
        val out = FcHealthDecode.decodeByteHistory(stream)
        assertNotNull(out)
        assertEquals(2, out!!.size)
        assertEquals(72, out[0].value)
        assertEquals(65, out[1].value)
        assertEquals(LocalDateOf(2026, 11, 28), out[0].epochDay)
        assertEquals(1380, out[0].minuteOfDay)
        assertEquals(1410, out[1].minuteOfDay)
    }

    @Test
    fun measuredHistoryUnpacksTime() {
        val stream = hex("0001357d01fe00006afa878f48")
        val out = FcHealthDecode.decodeMeasuredHistory(stream)
        assertNotNull(out)
        assertEquals(1, out!!.size)
        assertEquals(72, out[0].value)
        assertEquals(LocalDateOf(2026, 11, 29), out[0].epochDay)
        assertEquals(8 * 60 + 30, out[0].minuteOfDay)
    }

    @Test
    fun stepHistoryDetectsLayout() {
        val eightByte = hex("0001357d01e0000f04d2d431b26e000c")
        val steps8 = FcHealthDecode.decodeStepHistory(eightByte)
        assertNotNull(steps8)
        assertEquals(1234, steps8!![0].steps)
        assertEquals(54321, steps8[0].distanceCentimetres)
        assertEquals(45678, steps8[0].caloriesMilli)
        assertEquals(12, steps8[0].activeMinutes)

        val sixByte = hex("0001357d01e0000f04d2d431b26e")
        val steps6 = FcHealthDecode.decodeStepHistory(sixByte)
        assertNotNull(steps6)
        assertEquals(1234, steps6!![0].steps)
        assertNull(steps6[0].activeMinutes)

        val twoByte = hex("0002357d01e0000f04d20000")
        val steps2 = FcHealthDecode.decodeStepHistory(twoByte)
        assertNotNull(steps2)
        assertEquals(2, steps2!!.size)
        assertNull(steps2[1].distanceCentimetres)
    }

    @Test
    fun sleepSlotsAndLatestNightMinutes() {
        val stream = hex("0004357c0582000503020104")
        val slots = FcHealthDecode.decodeSleepSlots(stream)
        assertNotNull(slots)
        assertEquals(4, slots!!.size)
        // awake(3) is dropped from sleep minutes; 3 asleep slots * 5 min.
        assertEquals(15, FcHealthDecode.sleepMinutesLatestNight(slots))
    }

    @Test
    fun truncatedBlockRejected() {
        assertNull(FcHealthDecode.decodeBlocks(hex("0001357c"), 1))
        assertNull(decodeStepsMalformed())
    }

    private fun decodeStepsMalformed(): List<FcStepRecord>? =
        FcHealthDecode.decodeStepHistory(hex("0003357d01e0000f04d2"))

    private fun LocalDateOf(y: Int, m: Int, d: Int): Long =
        java.time.LocalDate.of(y, m, d).toEpochDay()

    @Test
    fun sleepMinutesNullWithoutSleepStages() {
        assertNull(FcHealthDecode.sleepMinutesLatestNight(emptyList()))
        val awakeOnly = listOf(FcSleepSlot(1, 60, 3, 5))
        assertNull(FcHealthDecode.sleepMinutesLatestNight(awakeOnly))
    }

    @Test
    fun latestNightKeepsMidnightCrossingAndDropsOlderCluster() {
        val day = 20_000L
        val old = FcSleepSlot(day - 1, 600, 2, 5)
        val deep = FcSleepSlot(day, 23 * 60 + 55, 1, 5)
        val light = FcSleepSlot(day + 1, 0, 2, 5)
        val awake = FcSleepSlot(day + 1, 5, 3, 5)
        val slots = listOf(old, deep, light, awake)
        assertEquals(listOf(deep, light, awake), FcHealthDecode.latestNightSlots(slots))
        assertEquals(10, FcHealthDecode.sleepMinutesLatestNight(slots))
    }
}
