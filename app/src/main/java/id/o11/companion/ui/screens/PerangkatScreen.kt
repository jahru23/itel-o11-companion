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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.o11.companion.di.AppServices
import id.o11.companion.ui.IconChip
import id.o11.companion.ui.O11Button
import id.o11.companion.ui.O11Card
import id.o11.companion.ui.O11Icons
import id.o11.companion.ui.StatusPill
import id.o11.companion.ui.formatRelative
import id.o11.companion.ui.theme.O11
import id.o11.companion.ui.theme.O11Type
import id.o11.protocol.ConnectionState

@Composable
fun PerangkatScreen(
    onScan: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenDiagnostics: () -> Unit,
) {
    val manager = AppServices.deviceManager
    val prefs = AppServices.syncPrefs
    val state by manager.connectionState.collectAsState()
    val deviceName by manager.deviceName.collectAsState()
    val address by manager.address.collectAsState()
    val battery by manager.battery.collectAsState()
    val deviceInfo by manager.deviceInfo.collectAsState()
    val lastSync by prefs.lastSyncMillis.collectAsState(initial = 0L)
    val autoSync by prefs.autoSync.collectAsState(initial = true)
    val connected = state == ConnectionState.CONNECTED
    val batteryLabel = battery?.let { (if (it.charging) "⚡ " else "") + "${it.percent}%" } ?: "—%"
    val batteryFraction = ((battery?.percent ?: 0) / 100f).coerceIn(0f, 1f)

    ScreenFrame {
        // Header
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("Perangkat", style = O11Type.Title, color = O11.Ink)
                Spacer(Modifier.height(4.dp))
                Text("Kelola jam dan koneksi", style = O11Type.Body, color = O11.Muted)
            }
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(O11.Surface)
                    .clickable(onClick = onScan)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(O11Icons.Target, contentDescription = null, tint = O11.Accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pindai", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = O11.Accent)
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Watch showcase card
        val shape = RoundedCornerShape(28.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(O11.MintCard)
        ) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 70.dp, y = (-80).dp)
                    .size(220.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.35f))
            )
            Box(
                Modifier.align(Alignment.BottomStart).offset(x = (-40).dp, y = 42.dp)
                    .size(110.dp).clip(CircleShape).background(Color(0xFFCDEBE2))
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WatchIllustration()
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    StatusPill(
                        text = if (connected) "Terhubung" else "Belum terhubung",
                        bg = Color.White.copy(alpha = 0.65f),
                        fg = if (connected) O11.Accent else O11.Muted,
                        dot = if (connected) O11.Accent else O11.Faint,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = deviceName ?: "itel ISW-O11",
                        fontSize = 19.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        color = O11.Ink,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (connected) "BLE · koneksi aktif" else "BLE · belum terhubung",
                        style = O11Type.Sub,
                        color = O11.Muted,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Baterai", style = O11Type.Label, color = O11.Muted, modifier = Modifier.weight(1f))
                        Text(batteryLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = O11.Ink)
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(3.5.dp)).background(O11.Surface)) {
                        if (batteryFraction > 0f) {
                            Box(
                                Modifier
                                    .fillMaxWidth(batteryFraction)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(3.5.dp))
                                    .background(O11.Accent)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (lastSync > 0L) "Sinkron ${formatRelative(lastSync)}" else if (autoSync) "Sinkron otomatis aktif" else "Sinkron otomatis nonaktif",
                        style = O11Type.Tiny,
                        color = O11.Muted,
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Device info card
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 24.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
                InfoRow(label = "Alamat BLE", value = address ?: "—")
                InfoDivider()
                InfoRow(
                    label = "Firmware",
                    value = deviceInfo?.let { "v${it.firmwareVersion()} · ${it.modelHex()}" } ?: "—",
                )
                InfoDivider()
                InfoRow(
                    label = "Sensor didukung",
                    value = deviceInfo?.supportedHealthLabels()?.joinToString(" · ")?.ifEmpty { "Dasar" } ?: "—",
                )
                InfoDivider()
                InfoRow(label = "Terakhir terhubung", value = if (connected) "Sesi aktif" else if (address != null) "Tersimpan" else "—")
            }
        }

        Spacer(Modifier.height(16.dp))

        // Mini profile card
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 22.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(O11.Mint),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("J", color = O11.Accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Profil pengguna", fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 18.sp, color = O11.Ink)
                    Spacer(Modifier.height(2.dp))
                    Text("Laki-laki · 20 th · 170 cm · 50 kg", style = O11Type.Label, color = O11.Muted, maxLines = 1)
                }
                Icon(O11Icons.ChevronRight, contentDescription = null, tint = O11.Faint, modifier = Modifier.size(18.dp))
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            O11Button("Sambung ulang", onScan, Modifier.weight(1f))
            O11Button("Putuskan", onDisconnect, Modifier.weight(1f), primary = false)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Buka diagnostik protokol  →",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = O11.Accent,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenDiagnostics)
                .padding(vertical = 10.dp),
        )
    }
}

@Composable
private fun WatchIllustration() {
    Box(modifier = Modifier.width(132.dp).height(176.dp)) {
        // Straps
        Box(
            Modifier.align(Alignment.TopCenter)
                .size(42.dp, 50.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(O11.TealDark)
        )
        Box(
            Modifier.align(Alignment.BottomCenter)
                .size(42.dp, 50.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(O11.TealDark)
        )
        // Bezel + screen
        Box(
            modifier = Modifier.align(Alignment.Center)
                .size(82.dp, 124.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(O11.Surface),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(66.dp, 108.dp)
                    .clip(RoundedCornerShape(23.dp))
                    .background(O11.Screen),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("09:41", color = O11.Surface, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp)
                    Spacer(Modifier.height(2.dp))
                    Text("Selasa", color = Color(0xFFA8DDD0), fontSize = 9.5.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    Icon(
                        O11Icons.HeartFilled,
                        contentDescription = null,
                        tint = Color(0xFF7FF0CD),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
        Text(label, style = O11Type.Label, color = O11.Muted)
        Spacer(Modifier.height(3.dp))
        Text(value, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp, color = O11.Ink)
    }
}

@Composable
private fun InfoDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(O11.Border))
}
