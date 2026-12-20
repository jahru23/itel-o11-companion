package id.o11.protocol

/**
 * User profile sent to the watch during bind/connect.
 *
 * Defaults/clamps mirror values observed in FitCloudPro's connector
 * (`kd.j.e(address, userId, bindOrLogin, sex, age, height, weight)`):
 * age outside 1..200 becomes 20, height outside 1..500 cm becomes 170,
 * weight outside 1..500 kg becomes 50. Sex is stored as a plain boolean.
 */
data class UserProfile(
    val sexMale: Boolean,
    val ageYears: Int,
    val heightCm: Float,
    val weightKg: Float,
) {
    companion object {
        const val DEFAULT_AGE = 20
        const val DEFAULT_HEIGHT_CM = 170f
        const val DEFAULT_WEIGHT_KG = 50f

        fun sanitize(sexMale: Boolean, ageYears: Int, heightCm: Float, weightKg: Float): UserProfile =
            UserProfile(
                sexMale = sexMale,
                ageYears = if (ageYears in 1..200) ageYears else DEFAULT_AGE,
                heightCm = if (heightCm > 0f && heightCm <= 500f) heightCm else DEFAULT_HEIGHT_CM,
                weightKg = if (weightKg > 0f && weightKg <= 500f) weightKg else DEFAULT_WEIGHT_KG,
            )
    }
}
