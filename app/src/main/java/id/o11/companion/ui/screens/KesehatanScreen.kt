package id.o11.companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.o11.companion.di.AppServices
import id.o11.companion.ui.IconChip
import id.o11.companion.ui.O11Card
import id.o11.companion.ui.O11Icons
import id.o11.companion.ui.StatusPill
import id.o11.companion.ui.formatDuration
import id.o11.companion.ui.formatNumber
import id.o11.companion.ui.formatRelative
import id.o11.companion.ui.theme.O11
import id.o11.companion.ui.theme.O11Type
import java.util.Locale

private const val STEP_GOAL = 8000L
private val ID_LOCALE = Locale("id", "ID")

@Composable
fun KesehatanScreen(
    hcAvailable: Boolean,
    hcGranted: Boolean,
    onRequestHealthPermissions: () -> Unit,
    onOpenHealthConnect: () -> Unit,
) {
    val manager = AppServices.deviceManager
    val prefs = AppServices.syncPrefs
    val health by manager.health.collectAsState()
    val prefState by prefs.state.collectAsState()
    val lastSync = prefState.lastSyncMillis
    val autoSync = prefState.autoSync
    val barShape = remember { RoundedCornerShape(3.dp) }

    ScreenFrame {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("Kesehatan", style = O11Type.Title, color = O11.Ink)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (lastSync > 0L) "Sinkron terakhir ${formatRelative(lastSync)}" else "Belum ada data dari jam",
                    style = O11Type.Body,
                    color = O11.Muted,
                )
            }
            StatusPill(text = "Hari ini", bg = O11.Surface, fg = O11.Ink)
        }

        Spacer(Modifier.height(16.dp))

        // Steps card with 3-column breakdown
        val steps = health.steps
        val fraction = ((steps ?: 0L).toFloat() / STEP_GOAL).coerceIn(0f, 1f)
        val distanceLabel = health.distanceMeters?.let { "${formatNumber(it)} m" } ?: "—"
        val caloriesLabel = health.caloriesKcal?.let { "${String.format(ID_LOCALE, "%.1f", it)} kkal" } ?: "—"
        val activeLabel = health.activeMinutes?.let { "$it mnt" } ?: "—"

        O11Card(modifier = Modifier.fillMaxWidth(), radius = 24.dp) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Langkah hari ini", style = O11Type.Sub, color = O11.Muted)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = steps?.let { formatNumber(it) } ?: "—",
                                fontSize = 36.sp,
                                lineHeight = 40.sp,
                                fontWeight = FontWeight.Bold,
                                color = O11.Ink,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "dari target ${formatNumber(STEP_GOAL)} langkah",
                                style = O11Type.Tiny,
                                color = O11.Muted,
                                modifier = Modifier.padding(bottom = 6.dp),
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier.size(64.dp).clip(CircleShape).background(O11.Mint),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(O11Icons.Activity, contentDescription = null, tint = O11.Accent, modifier = Modifier.size(26.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(barShape)
                        .background(O11.TrackBar)
                ) {
                    if (fraction > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(fraction)
                                .height(6.dp)
                                .clip(barShape)
                                .background(O11.Accent)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(O11.Border))
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()) {
                    BreakdownCell(distanceLabel, "Jarak", Modifier.weight(1f))
                    BreakdownCell(caloriesLabel, "Kalori", Modifier.weight(1f))
                    BreakdownCell(activeLabel, "Aktif", Modifier.weight(1f))
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Heart + SpO2
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MetricCard(
                modifier = Modifier.weight(1f),
                icon = O11Icons.Heart,
                tint = O11.Coral,
                bg = O11.CoralBg,
                label = "Denyut jantung",
                value = health.heartRateBpm?.toString() ?: "—",
                unit = "bpm",
                footnote = if (health.heartRateBpm != null) "Terakhir terukur" else "Belum ada data",
                footnoteColor = if (health.heartRateBpm != null) O11.Accent else O11.Muted,
            )
            MetricCard(
                modifier = Modifier.weight(1f),
                icon = O11Icons.Drop,
                tint = O11.Blue,
                bg = O11.BlueBg,
                label = "SpO₂",
                value = health.spo2Percent?.toString() ?: "—",
                unit = "%",
                footnote = if (health.spo2Percent != null) "Terakhir terukur" else "Belum ada data",
                footnoteColor = if (health.spo2Percent != null) O11.Accent else O11.Muted,
            )
        }

        Spacer(Modifier.height(14.dp))

        // Sleep card (compact when empty)
        val sleepMinutes = health.sleepMinutes
        val hasSleep = sleepMinutes != null
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 22.dp) {
            if (hasSleep) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconChip(O11Icons.Moon, O11.Lav, O11.LavBg, size = 30.dp, iconSize = 16.dp, radius = 10.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Tidur", style = O11Type.CardTitle, color = O11.Ink, modifier = Modifier.weight(1f))
                        Text(
                            text = formatDuration(sleepMinutes!!),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = O11.Ink,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    val stages = listOf(
                        (health.sleepDeepMinutes ?: 0) to O11.Accent,
                        (health.sleepLightMinutes ?: 0) to O11.SleepLight,
                        (health.sleepRemMinutes ?: 0) to O11.SleepRem,
                        (health.sleepAwakeMinutes ?: 0) to O11.AmberFill,
                    ).filter { it.first > 0 }
                    val stageTotal = stages.sumOf { it.first }
                    Row(
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        if (stageTotal > 0) {
                            stages.forEach { (minutes, color) ->
                                Box(Modifier.weight(minutes.toFloat()).height(8.dp).background(color))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SleepLegendDot(O11.Accent, "Dalam")
                        SleepLegendDot(O11.SleepLight, "Ringan")
                        SleepLegendDot(O11.SleepRem, "REM")
                        SleepLegendDot(O11.AmberFill, "Terjaga")
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconChip(O11Icons.Moon, O11.Lav, O11.LavBg, size = 34.dp, iconSize = 17.dp, radius = 11.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Tidur", style = O11Type.CardTitle, color = O11.Ink)
                        Spacer(Modifier.height(2.dp))
                        Text("Belum ada data tidur dari jam", style = O11Type.Label, color = O11.Muted)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Health Connect card
        val hcTitle = when {
            !hcAvailable -> "Health Connect belum terpasang"
            !hcGranted -> "Izin Health Connect belum aktif"
            else -> "Health Connect terhubung"
        }
        val hcSubtitle = when {
            !hcAvailable -> "Pasang Health Connect dari Play Store"
            !hcGranted -> "Ketuk untuk beri izin tulis data kesehatan"
            else -> "Izin tulis aktif · ketuk untuk pengaturan"
        }
        val hcClick = when {
            !hcAvailable -> onOpenHealthConnect
            !hcGranted -> onRequestHealthPermissions
            else -> onOpenHealthConnect
        }
        val hcShape = remember { RoundedCornerShape(22.dp) }
        O11Card(
            modifier = Modifier.fillMaxWidth().clip(hcShape).clickable(onClick = hcClick),
            radius = 22.dp,
            color = O11.MintCard,
            bordered = false,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(38.dp).clip(CircleShape).background(O11.Surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(O11Icons.Heart, contentDescription = null, tint = O11.Accent, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = hcTitle, style = O11Type.CardTitle, color = O11.Ink)
                    Spacer(Modifier.height(2.dp))
                    Text(text = hcSubtitle, style = O11Type.Label, color = O11.Muted)
                }
                Icon(O11Icons.ChevronRight, contentDescription = null, tint = O11.Accent, modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = if (autoSync) "Sinkron otomatis setiap 15 menit" else "Aktifkan sinkron otomatis di Pengaturan",
            style = O11Type.Tiny,
            color = O11.Faint,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BreakdownCell(value: String, label: String, modifier: Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = O11.Ink, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, style = O11Type.Tiny, color = O11.Muted, maxLines = 1)
    }
}

@Composable
private fun MetricCard(
    modifier: Modifier,
    icon: ImageVector,
    tint: Color,
    bg: Color,
    label: String,
    value: String,
    unit: String,
    footnote: String,
    footnoteColor: Color,
) {
    O11Card(modifier = modifier.height(122.dp), radius = 22.dp) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            IconChip(icon, tint, bg, size = 30.dp, iconSize = 16.dp, radius = 10.dp)
            Spacer(Modifier.height(8.dp))
            Text(label, style = O11Type.Label, color = O11.Muted, maxLines = 1)
            Spacer(Modifier.height(1.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, color = O11.Ink)
                Spacer(Modifier.width(4.dp))
                Text(unit, style = O11Type.Label, color = O11.Muted, modifier = Modifier.padding(bottom = 3.dp))
            }
            Spacer(Modifier.height(2.dp))
            Text(
                footnote,
                style = O11Type.Tiny.copy(fontWeight = if (footnoteColor == O11.Accent) FontWeight.SemiBold else FontWeight.Medium),
                color = footnoteColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SleepLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = O11.Muted, maxLines = 1)
    }
}
