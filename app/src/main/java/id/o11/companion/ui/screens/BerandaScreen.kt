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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import id.o11.companion.ui.SectionHeader
import id.o11.companion.ui.formatDuration
import id.o11.companion.ui.formatNumber
import id.o11.companion.ui.formatRelative
import id.o11.companion.ui.greeting
import id.o11.companion.ui.theme.O11
import id.o11.companion.ui.theme.O11Type
import id.o11.companion.ui.todayLabel
import id.o11.protocol.ConnectionState
import java.util.Locale

private const val STEP_GOAL = 8000L
private val ID_LOCALE = Locale("id", "ID")

@Composable
fun BerandaScreen(
    onOpenHealth: () -> Unit,
    onSyncHealth: () -> Unit,
    onSyncTime: () -> Unit,
    onFindWatch: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    val manager = AppServices.deviceManager
    val prefs = AppServices.syncPrefs
    val state by manager.connectionState.collectAsState()
    val deviceName by manager.deviceName.collectAsState()
    val battery by manager.battery.collectAsState()
    val health by manager.health.collectAsState()
    val prefState by prefs.state.collectAsState()
    val userName = prefState.userName
    val autoSync = prefState.autoSync
    val lastSync = prefState.lastSyncMillis
    val connected = state == ConnectionState.CONNECTED
    val greetText = remember { greeting() }
    val dateText = remember { todayLabel() }

    val batteryFraction = ((battery?.percent ?: 0) / 100f).coerceIn(0f, 1f)
    val batteryText = battery?.let { (if (it.charging) "⚡ " else "") + "Baterai ${it.percent}%" } ?: "Baterai —%"
    val syncText = if (lastSync > 0L) {
        "Sinkron ${formatRelative(lastSync)}"
    } else if (autoSync) {
        "Otomatis tiap 15 mnt"
    } else {
        "Belum sinkron"
    }

    val steps = health.steps
    val stepFraction = ((steps ?: 0L).toFloat() / STEP_GOAL).coerceIn(0f, 1f)
    val subMetrics = remember(health.distanceMeters, health.caloriesKcal) {
        buildList {
            health.distanceMeters?.let { add("${formatNumber(it)} m") }
            health.caloriesKcal?.let { add("${String.format(ID_LOCALE, "%.1f", it)} kkal") }
        }.joinToString(" · ")
    }

    ScreenFrame {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("$greetText, $userName", style = O11Type.Title, color = O11.Ink)
                Spacer(Modifier.height(3.dp))
                Text(dateText, style = O11Type.Body, color = O11.Muted)
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(O11.Accent)
                    .clickable(onClick = onOpenProfile),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = userName.take(1).uppercase(),
                    color = O11.Surface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // Hero device card (v0.2 compact with battery bar + top-right Sinkron button)
        val heroShape = remember { RoundedCornerShape(24.dp) }
        val syncBtnShape = remember { RoundedCornerShape(17.dp) }
        val barShape = remember { RoundedCornerShape(3.dp) }
        val heroBrush = remember { Brush.linearGradient(listOf(O11.Accent, O11.AccentHi)) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(heroShape)
                .background(heroBrush)
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconChip(
                        icon = O11Icons.Watch,
                        tint = O11.Surface,
                        bg = Color.White.copy(alpha = 0.14f),
                        size = 44.dp,
                        iconSize = 23.dp,
                        radius = 14.dp,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = deviceName ?: "itel ISW-O11",
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 21.sp,
                            color = O11.Surface,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (connected) Color(0xFF9FF5D2) else O11.AmberFill)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = statusLabel(state, connected),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 15.sp,
                                color = Color(0xFFD8F3EA),
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(syncBtnShape)
                            .background(O11.Surface)
                            .clickable(onClick = onSyncHealth)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "Sinkron",
                            color = O11.Accent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 16.sp,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(barShape)
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    if (batteryFraction > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(batteryFraction)
                                .height(5.dp)
                                .clip(barShape)
                                .background(Color(0xFF9FF5D2))
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = batteryText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFE3F7F0),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = syncText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFD8F3EA),
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Full-width Langkah hari ini card
        O11Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(remember { RoundedCornerShape(22.dp) })
                .clickable(onClick = onOpenHealth),
            radius = 22.dp,
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Langkah hari ini",
                        style = O11Type.Sub,
                        color = O11.Muted,
                        modifier = Modifier.weight(1f),
                    )
                    if (subMetrics.isNotEmpty()) {
                        Text(
                            text = subMetrics,
                            style = O11Type.Tiny.copy(fontWeight = FontWeight.SemiBold),
                            color = O11.Accent,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = steps?.let { formatNumber(it) } ?: "—",
                        fontSize = 32.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Bold,
                        color = O11.Ink,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "/ ${formatNumber(STEP_GOAL)} langkah",
                        style = O11Type.Sub,
                        color = O11.Muted,
                        modifier = Modifier.padding(bottom = 5.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(barShape)
                        .background(O11.TrackBar)
                ) {
                    if (stepFraction > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(stepFraction)
                                .height(6.dp)
                                .clip(barShape)
                                .background(O11.Accent)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // 3-column Ringkasan vital
        SectionHeader(
            title = "Ringkasan vital",
            action = "Lihat semua",
            onAction = onOpenHealth,
        )
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VitalCompactCard(
                modifier = Modifier.weight(1f),
                icon = O11Icons.Heart,
                iconTint = O11.Coral,
                chipBg = O11.CoralBg,
                label = "Detak",
                value = health.heartRateBpm?.toString() ?: "—",
                unit = "bpm",
                onClick = onOpenHealth,
            )
            VitalCompactCard(
                modifier = Modifier.weight(1f),
                icon = O11Icons.Drop,
                iconTint = O11.Blue,
                chipBg = O11.BlueBg,
                label = "SpO₂",
                value = health.spo2Percent?.toString() ?: "—",
                unit = "%",
                onClick = onOpenHealth,
            )
            VitalCompactCard(
                modifier = Modifier.weight(1f),
                icon = O11Icons.Moon,
                iconTint = O11.Lav,
                chipBg = O11.LavBg,
                label = "Tidur",
                value = health.sleepMinutes?.let { formatDuration(it) } ?: "—",
                unit = null,
                onClick = onOpenHealth,
            )
        }

        Spacer(Modifier.height(18.dp))

        // 3-column Aksi cepat
        SectionHeader(title = "Aksi cepat")
        Spacer(Modifier.height(10.dp))
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 22.dp) {
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                QuickAction("Cari jam", O11Icons.Target, O11.Lav, O11.LavBg, Modifier.weight(1f), onFindWatch)
                QuickAction("Sinkron waktu", O11Icons.Clock, O11.Blue, O11.BlueBg, Modifier.weight(1f), onSyncTime)
                QuickAction("Notifikasi", O11Icons.Bell, O11.Accent, O11.Mint, Modifier.weight(1f), onOpenNotifications)
            }
        }
    }
}

private fun statusLabel(state: ConnectionState, connected: Boolean): String = when {
    connected -> "Terhubung • BLE"
    state == ConnectionState.CONNECTING || state == ConnectionState.PRE_CONNECTING -> "Menghubungkan…"
    state == ConnectionState.BT_DISABLED -> "Bluetooth mati"
    state == ConnectionState.ERROR -> "Gagal terhubung"
    else -> "Belum terhubung"
}

@Composable
private fun VitalCompactCard(
    modifier: Modifier,
    icon: ImageVector,
    iconTint: Color,
    chipBg: Color,
    label: String,
    value: String,
    unit: String?,
    onClick: () -> Unit,
) {
    val shape = remember { RoundedCornerShape(20.dp) }
    O11Card(
        modifier = modifier
            .height(104.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        radius = 20.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            IconChip(icon = icon, tint = iconTint, bg = chipBg, size = 30.dp, iconSize = 15.dp, radius = 10.dp)
            Spacer(Modifier.height(10.dp))
            Text(label, style = O11Type.Tiny, color = O11.Muted, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    fontSize = 17.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = O11.Ink,
                    maxLines = 1,
                )
                if (unit != null) {
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = unit,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = O11.Muted,
                        modifier = Modifier.padding(bottom = 1.dp),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAction(
    label: String,
    icon: ImageVector,
    tint: Color,
    bg: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(remember { RoundedCornerShape(14.dp) })
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconChip(icon = icon, tint = tint, bg = bg, size = 36.dp, iconSize = 18.dp)
        Spacer(Modifier.height(7.dp))
        Text(
            label,
            style = O11Type.Label,
            color = O11.Ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}
