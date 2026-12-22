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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.o11.companion.data.SyncPrefs
import id.o11.companion.di.AppServices
import id.o11.companion.ui.IconChip
import id.o11.companion.ui.O11Card
import id.o11.companion.ui.O11Icons
import id.o11.companion.ui.SectionHeader
import id.o11.companion.ui.StatusPill
import id.o11.companion.ui.formatDuration
import id.o11.companion.ui.formatNumber
import id.o11.companion.ui.formatRelative
import id.o11.companion.ui.greeting
import id.o11.companion.ui.todayLabel
import id.o11.companion.ui.theme.O11
import id.o11.companion.ui.theme.O11Type
import id.o11.protocol.ConnectionState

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
    val userName by prefs.userName.collectAsState(initial = SyncPrefs.DEFAULT_USER_NAME)
    val autoSync by prefs.autoSync.collectAsState(initial = true)
    val lastSync by prefs.lastSyncMillis.collectAsState(initial = 0L)
    val connected = state == ConnectionState.CONNECTED

    ScreenFrame {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("${greeting()}, $userName", style = O11Type.Title, color = O11.Ink)
                Spacer(Modifier.height(4.dp))
                Text(todayLabel(), style = O11Type.Body, color = O11.Muted)
            }
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(O11.Accent),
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

        Spacer(Modifier.height(18.dp))

        // Hero device card
        val heroShape = RoundedCornerShape(28.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(heroShape)
                .background(Brush.linearGradient(listOf(O11.Accent, O11.AccentHi)))
        ) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 30.dp, y = (-66).dp)
                    .size(160.dp).clip(CircleShape).background(Color(0xFF1B9C86))
            )
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = (-12).dp, y = 74.dp)
                    .size(104.dp).clip(CircleShape).background(O11.AccentDeep)
            )
            Column(
                Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconChip(
                        icon = O11Icons.Watch,
                        tint = O11.Surface,
                        bg = Color.White.copy(alpha = 0.14f),
                        size = 44.dp,
                        iconSize = 24.dp,
                        radius = 14.dp,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(deviceName ?: "itel ISW-O11", fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp, color = O11.Surface)
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(7.dp).clip(CircleShape)
                                    .background(if (connected) Color(0xFF9FF5D2) else O11.AmberFill)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = statusLabel(state, connected),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 16.sp,
                                color = Color(0xFFD8F3EA),
                            )
                        }
                    }
                    StatusPill(
                        text = battery?.let { if (it.charging) "⚡ ${it.percent}%" else "${it.percent}%" } ?: "—%",
                        bg = Color.White.copy(alpha = 0.14f),
                        fg = O11.Surface,
                        horizontalPadding = 14.dp,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.16f)))
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (lastSync > 0L) "Sinkron terakhir ${formatRelative(lastSync)}" else if (autoSync) "Sinkron otomatis tiap 15 mnt" else "Sinkron otomatis nonaktif",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 16.sp,
                        color = Color(0xFFD8F3EA),
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .width(90.dp)
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(O11.Surface)
                            .clickable(onClick = onSyncHealth),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Sinkron", color = O11.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, lineHeight = 17.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        SectionHeader(
            title = "Kesehatan hari ini",
            action = "Lihat semua",
            onAction = onOpenHealth,
        )
        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            HealthStatCard(
                modifier = Modifier.weight(1f),
                icon = O11Icons.Activity,
                iconTint = O11.Accent,
                chipBg = O11.Mint,
                label = "Langkah",
                value = health.steps?.let { formatNumber(it) } ?: "—",
                unit = "langkah",
            )
            HealthStatCard(
                modifier = Modifier.weight(1f),
                icon = O11Icons.Heart,
                iconTint = O11.Coral,
                chipBg = O11.CoralBg,
                label = "Denyut jantung",
                value = health.heartRateBpm?.toString() ?: "—",
                unit = "bpm",
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            HealthStatCard(
                modifier = Modifier.weight(1f),
                icon = O11Icons.Drop,
                iconTint = O11.Blue,
                chipBg = O11.BlueBg,
                label = "SpO₂",
                value = health.spo2Percent?.toString() ?: "—",
                unit = "%",
            )
            HealthStatCard(
                modifier = Modifier.weight(1f),
                icon = O11Icons.Moon,
                iconTint = O11.Lav,
                chipBg = O11.LavBg,
                label = "Tidur",
                value = health.sleepMinutes?.let { formatDuration(it) } ?: "—",
                unit = null,
            )
        }

        Spacer(Modifier.height(20.dp))

        SectionHeader(title = "Aksi cepat")
        Spacer(Modifier.height(12.dp))
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 24.dp) {
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                QuickAction("Notifikasi", O11Icons.Bell, O11.Accent, O11.Mint, Modifier.weight(1f), onOpenNotifications)
                QuickAction("Sinkron waktu", O11Icons.Clock, O11.Blue, O11.BlueBg, Modifier.weight(1f), onSyncTime)
                QuickAction("Cari jam", O11Icons.Target, O11.Lav, O11.LavBg, Modifier.weight(1f), onFindWatch)
                QuickAction("Profil", O11Icons.User, O11.AmberText, O11.AmberBg, Modifier.weight(1f), onOpenProfile)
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
private fun HealthStatCard(
    modifier: Modifier,
    icon: ImageVector,
    iconTint: Color,
    chipBg: Color,
    label: String,
    value: String,
    unit: String?,
) {
    O11Card(modifier = modifier.height(116.dp), radius = 24.dp) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            IconChip(icon = icon, tint = iconTint, bg = chipBg, size = 36.dp, iconSize = 18.dp)
            Spacer(Modifier.height(8.dp))
            Text(label, style = O11Type.Label, color = O11.Muted, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = O11.Ink)
                if (unit != null) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        unit,
                        style = O11Type.Sub,
                        color = O11.Muted,
                        modifier = Modifier.padding(bottom = 3.dp),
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
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconChip(icon = icon, tint = tint, bg = bg, size = 36.dp, iconSize = 18.dp)
        Spacer(Modifier.height(8.dp))
        Text(label, style = O11Type.Label, color = O11.Muted, textAlign = TextAlign.Center, maxLines = 1)
    }
}
