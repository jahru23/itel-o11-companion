package id.o11.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UserProfileTest {
    @Test
    fun validValuesPassThrough() {
        val p = UserProfile.sanitize(sexMale = true, ageYears = 30, heightCm = 175f, weightKg = 70f)
        assertTrue(p.sexMale)
        assertEquals(30, p.ageYears)
        assertEquals(175f, p.heightCm, 0.001f)
        assertEquals(70f, p.weightKg, 0.001f)
    }

    @Test
    fun outOfRangeFallsBackToObservedDefaults() {
        val p = UserProfile.sanitize(sexMale = false, ageYears = 0, heightCm = 0f, weightKg = 999f)
        assertEquals(20, p.ageYears)
        assertEquals(170f, p.heightCm, 0.001f)
        assertEquals(50f, p.weightKg, 0.001f)

        val p2 = UserProfile.sanitize(sexMale = false, ageYears = 201, heightCm = 501f, weightKg = -1f)
        assertEquals(20, p2.ageYears)
        assertEquals(170f, p2.heightCm, 0.001f)
        assertEquals(50f, p2.weightKg, 0.001f)
    }

    @Test
    fun boundaryValuesKept() {
        val p = UserProfile.sanitize(sexMale = true, ageYears = 200, heightCm = 500f, weightKg = 500f)
        assertEquals(200, p.ageYears)
        assertEquals(500f, p.heightCm, 0.001f)
        assertEquals(500f, p.weightKg, 0.001f)
    }
}
