package id.o11.companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.o11.companion.di.AppServices
import id.o11.companion.health.HealthWriter
import id.o11.companion.ui.IconChip
import id.o11.companion.ui.O11Card
import id.o11.companion.ui.O11Icons
import id.o11.companion.ui.StatusPill
import id.o11.companion.ui.formatDuration
import id.o11.companion.ui.formatNumber
import id.o11.companion.ui.formatRelative
import id.o11.companion.ui.theme.O11
import id.o11.companion.ui.theme.O11Type

private const val STEP_GOAL = 8000L

@Composable
fun KesehatanScreen(
    hcGranted: Boolean,
    onRequestHealthPermissions: () -> Unit,
    onOpenHealthConnect: () -> Unit,
) {
    val manager = AppServices.deviceManager
    val prefs = AppServices.syncPrefs
    val context = LocalContext.current
    val health by manager.health.collectAsState()
    val lastSync by prefs.lastSyncMillis.collectAsState(initial = 0L)
    val autoSync by prefs.autoSync.collectAsState(initial = true)
    val hcAvailable = remember(context) { HealthWriter.isAvailable(context) }

    ScreenFrame {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("Kesehatan", style = O11Type.Title, color = O11.Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (lastSync > 0L) "Data terakhir dari jam · ${formatRelative(lastSync)}" else "Belum ada data dari jam",
                    style = O11Type.Body,
                    color = O11.Muted,
                )
            }
            StatusPill(text = "Hari ini", bg = O11.Surface, fg = O11.Ink)
        }

        Spacer(Modifier.height(18.dp))

        // Steps card
        val steps = health.steps
        val fraction = ((steps ?: 0L).toFloat() / STEP_GOAL).coerceIn(0f, 1f)
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 28.dp) {
            Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Langkah hari ini", style = O11Type.Sub, color = O11.Muted)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = steps?.let { formatNumber(it) } ?: "—",
                        fontSize = 40.sp,
                        lineHeight = 48.sp,
                        fontWeight = FontWeight.Bold,
                        color = O11.Ink,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text("dari target ${formatNumber(STEP_GOAL)} langkah", style = O11Type.Label, color = O11.Muted)
                    Spacer(Modifier.height(14.dp))
                    Box(
                        Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(O11.TrackBar)
                    ) {
                        if (fraction > 0f) {
                            Box(
                                Modifier.fillMaxWidth(fraction).height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)).background(O11.Accent)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (steps != null) "${(fraction * 100).toInt()}% tercapai" else "Belum ada data langkah",
                        style = O11Type.Tiny.copy(fontWeight = FontWeight.SemiBold),
                        color = if (steps != null) O11.Accent else O11.Muted,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier.size(84.dp).clip(CircleShape).background(O11.Mint),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(O11Icons.Activity, contentDescription = null, tint = O11.Accent, modifier = Modifier.size(30.dp))
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Heart + SpO2
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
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

        Spacer(Modifier.height(16.dp))

        // Sleep card
        val sleepMinutes = health.sleepMinutes
        val hasSleep = sleepMinutes != null
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 24.dp) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconChip(O11Icons.Moon, O11.Lav, O11.LavBg, size = 30.dp, iconSize = 16.dp, radius = 10.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Tidur", style = O11Type.CardTitle, color = O11.Ink, modifier = Modifier.weight(1f))
                    Text(
                        text = if (hasSleep) "Terakhir terukur" else "Belum ada data",
                        style = O11Type.Tiny.copy(fontWeight = FontWeight.SemiBold),
                        color = if (hasSleep) O11.Accent else O11.Muted,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(108.dp)) {
                        Text(
                            text = sleepMinutes?.let { formatDuration(it) } ?: "—",
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = O11.Ink,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text("Total tidur", style = O11Type.Tiny, color = O11.Muted)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            if (hasSleep) {
                                Box(Modifier.weight(0.27f).fillMaxWidth().height(8.dp).background(O11.Accent))
                                Box(Modifier.weight(0.44f).fillMaxWidth().height(8.dp).background(O11.SleepLight))
                                Box(Modifier.weight(0.20f).fillMaxWidth().height(8.dp).background(O11.SleepRem))
                                Box(Modifier.weight(0.09f).fillMaxWidth().height(8.dp).background(O11.AmberFill))
                            } else {
                                Box(Modifier.fillMaxSize().background(O11.TrackBar))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        SleepLegendRow(listOf(O11.Accent to "Dalam", O11.SleepLight to "Ringan"))
                        Spacer(Modifier.height(6.dp))
                        SleepLegendRow(listOf(O11.SleepRem to "REM", O11.AmberFill to "Terjaga"))
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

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
        O11Card(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClick = hcClick),
            radius = 24.dp,
            color = O11.MintCard,
            bordered = false,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(O11.Surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(O11Icons.Heart, contentDescription = null, tint = O11.Accent, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = hcTitle,
                        style = O11Type.CardTitle,
                        color = O11.Ink,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = hcSubtitle,
                        style = O11Type.Label,
                        color = O11.Muted,
                    )
                }
                Icon(O11Icons.ChevronRight, contentDescription = null, tint = O11.Accent, modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.height(14.dp))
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
    O11Card(modifier = modifier.height(124.dp), radius = 24.dp) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            IconChip(icon, tint, bg, size = 30.dp, iconSize = 16.dp, radius = 10.dp)
            Spacer(Modifier.height(8.dp))
            Text(label, style = O11Type.Label, color = O11.Muted, maxLines = 1)
            Spacer(Modifier.height(1.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, color = O11.Ink)
                Spacer(Modifier.width(4.dp))
                Text(unit, style = O11Type.Label, color = O11.Muted, modifier = Modifier.padding(bottom = 4.dp))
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
private fun SleepLegendRow(items: List<Pair<Color, String>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items.forEach { (color, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(5.dp))
                Text("$label —", fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = O11.Muted, maxLines = 1)
            }
        }
    }
}
