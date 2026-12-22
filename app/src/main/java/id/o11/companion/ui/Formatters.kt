package id.o11.companion.ui

import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

private val ID = Locale("id", "ID")

fun formatNumber(value: Long): String =
    String.format(ID, "%,d", value).replace(',', '.')

fun formatDuration(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}j ${m}m" else "${m}m"
}

fun formatRelative(millis: Long, now: Long = System.currentTimeMillis()): String {
    if (millis <= 0L) return "Belum pernah"
    val diff = (now - millis).coerceAtLeast(0L)
    val minutes = diff / 60_000
    return when {
        minutes < 1 -> "baru saja"
        minutes < 60 -> "$minutes mnt lalu"
        minutes < 24 * 60 -> "${minutes / 60} jam lalu"
        else -> SimpleDateFormat("d MMM, HH:mm", ID).format(Date(millis))
    }
}

fun todayLabel(): String {
    val date = LocalDate.now()
    val days = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
    val months = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )
    return "${days[date.dayOfWeek.value - 1]}, ${date.dayOfMonth} ${months[date.monthValue - 1]}"
}

fun greeting(): String {
    val hour = java.time.LocalTime.now().hour
    return when (hour) {
        in 4..10 -> "Selamat pagi"
        in 11..14 -> "Selamat siang"
        in 15..17 -> "Selamat sore"
        else -> "Selamat malam"
    }
}
