package id.o11.companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.o11.companion.data.SyncPrefs
import id.o11.companion.di.AppServices
import id.o11.companion.sync.HealthSyncScheduler
import id.o11.companion.ui.IconChip
import id.o11.companion.ui.O11Card
import id.o11.companion.ui.O11Icons
import id.o11.companion.ui.SectionHeader
import id.o11.companion.ui.ToggleRow
import id.o11.companion.ui.theme.O11
import id.o11.companion.ui.theme.O11Type
import kotlinx.coroutines.launch

@Composable
fun PengaturanScreen(
    onSendProfile: () -> Unit,
    onForegroundServiceChange: (Boolean) -> Unit,
) {
    val prefs = AppServices.syncPrefs
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val autoSync by prefs.autoSync.collectAsState(initial = true)
    val syncOnConnect by prefs.syncOnConnect.collectAsState(initial = true)
    val foreground by prefs.foregroundService.collectAsState(initial = false)
    val autoLogin by prefs.autoLogin.collectAsState(initial = true)
    val autoBind by prefs.autoBind.collectAsState(initial = true)
    val userId by prefs.userId.collectAsState(initial = SyncPrefs.DEFAULT_USER_ID)

    ScreenFrame {
        // Header
        Text("Pengaturan", style = O11Type.Title, color = O11.Ink, modifier = Modifier.padding(start = 4.dp))

        Spacer(Modifier.height(18.dp))

        // Profile card
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 28.dp) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(O11.Mint),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("J", color = O11.Accent, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Profil saya", fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp, color = O11.Ink)
                        Spacer(Modifier.height(2.dp))
                        Text("Data dipakai saat kirim profil ke jam", style = O11Type.Label, color = O11.Muted)
                    }
                    IconChip(
                        icon = O11Icons.Pencil,
                        tint = O11.Ink,
                        bg = O11.Bg,
                        size = 36.dp,
                        iconSize = 18.dp,
                        radius = 18.dp,
                        modifier = Modifier.clip(CircleShape).clickable(onClick = onSendProfile),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(O11.Bg)
                        .padding(vertical = 9.dp),
                ) {
                    ProfileCell("Laki-laki", "Gender", Modifier.weight(1f))
                    ProfileCell("20 th", "Usia", Modifier.weight(1f))
                    ProfileCell("170 cm", "Tinggi", Modifier.weight(1f))
                    ProfileCell("50 kg", "Berat", Modifier.weight(1f))
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        SectionHeader(title = "Sinkronisasi")
        Spacer(Modifier.height(10.dp))
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 24.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp)) {
                ToggleRow(
                    title = "Sinkron otomatis",
                    subtitle = "Setiap 15 menit saat terhubung",
                    checked = autoSync,
                    onCheckedChange = { value ->
                        scope.launch { prefs.setAutoSync(value) }
                        HealthSyncScheduler.sync(context, value)
                    },
                )
                RowDivider()
                ToggleRow(
                    title = "Sinkron saat terhubung",
                    subtitle = "Ambil data begitu jam tersambung",
                    checked = syncOnConnect,
                    onCheckedChange = { value -> scope.launch { prefs.setSyncOnConnect(value) } },
                )
                RowDivider()
                ToggleRow(
                    title = "Layanan latar depan",
                    subtitle = "Notifikasi persisten agar tetap andal",
                    checked = foreground,
                    onCheckedChange = { value -> onForegroundServiceChange(value) },
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        SectionHeader(title = "Koneksi & akun")
        Spacer(Modifier.height(10.dp))
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 24.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp)) {
                ToggleRow(
                    title = "Login otomatis",
                    subtitle = "ID pengguna $userId",
                    checked = autoLogin,
                    onCheckedChange = { value -> scope.launch { prefs.setAutoLogin(value) } },
                )
                RowDivider()
                ToggleRow(
                    title = "Bind otomatis saat pairing",
                    subtitle = "Kosongkan ikatan lama lalu bind ulang",
                    checked = autoBind,
                    onCheckedChange = { value -> scope.launch { prefs.setAutoBind(value) } },
                )
            }
        }

        Spacer(Modifier.height(26.dp))

        Text(
            "O11 Companion · v0.1.0",
            style = O11Type.Label.copy(fontWeight = FontWeight.SemiBold),
            color = O11.Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Protokol Fc · build debug · Android",
            style = O11Type.Tiny,
            color = O11.Faint,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ProfileCell(value: String, label: String, modifier: Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp, color = O11.Ink)
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.Medium, lineHeight = 13.sp, color = O11.Muted)
    }
}

@Composable
private fun RowDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(O11.Border))
}
