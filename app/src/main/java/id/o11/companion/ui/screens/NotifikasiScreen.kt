package id.o11.companion.ui.screens

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.o11.companion.di.AppServices
import id.o11.companion.notification.WatchNotificationListener
import id.o11.companion.ui.IconChip
import id.o11.companion.ui.O11Button
import id.o11.companion.ui.O11Card
import id.o11.companion.ui.O11Icons
import id.o11.companion.ui.SectionHeader
import id.o11.companion.ui.StatusPill
import id.o11.companion.ui.Toggle
import id.o11.companion.ui.theme.O11
import id.o11.companion.ui.theme.O11Type
import kotlinx.coroutines.launch

private data class NotifApp(
    val pkgs: List<String>,
    val glyph: String,
    val name: String,
    val sub: String,
    val bg: Color,
    val fg: Color,
)

private val NOTIF_APPS = listOf(
    NotifApp(listOf("com.whatsapp", "com.whatsapp.w4b"), "W", "WhatsApp", "Pesan & panggilan", Color(0xFFE3F7EC), Color(0xFF1B9C5A)),
    NotifApp(listOf("org.telegram.messenger", "org.telegram.messenger.web"), "T", "Telegram", "Pesan", Color(0xFFE6F1FD), Color(0xFF2F80D6)),
    NotifApp(listOf("com.google.android.apps.messaging", "com.android.mms"), "S", "Pesan", "SMS & MMS", Color(0xFFEAF1EE), Color(0xFF3F7A6B)),
    NotifApp(listOf("com.google.android.gm"), "E", "Email", "Gmail", Color(0xFFFDEEE8), Color(0xFFDD6340)),
)

private fun isListenerEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
    return flat.split(':').any { it.startsWith(context.packageName) }
}

private fun isInstalled(context: Context, pkg: String): Boolean =
    runCatching { context.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)

@Composable
fun NotifikasiScreen(
    onOpenSettings: () -> Unit,
    onSendTest: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = AppServices.syncPrefs
    val manager = AppServices.deviceManager
    val scope = rememberCoroutineScope()
    val serviceConnected by WatchNotificationListener.connected.collectAsState()
    val enabled = serviceConnected || isListenerEnabled(context)
    val enabledPackages by prefs.enabledPackages.collectAsState(initial = id.o11.companion.data.SyncPrefs.DEFAULT_PACKAGES)
    val message by manager.message.collectAsState()

    ScreenFrame {
        // Header
        Column(Modifier.padding(start = 4.dp)) {
            Text("Notifikasi", style = O11Type.Title, color = O11.Ink)
            Spacer(Modifier.height(4.dp))
            Text("Teruskan notifikasi HP ke jam", style = O11Type.Body, color = O11.Muted)
        }

        Spacer(Modifier.height(18.dp))

        if (enabled) {
            // Active permission card (accent gradient)
            val shape = RoundedCornerShape(28.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(Brush.linearGradient(listOf(O11.Accent, O11.AccentHi)))
            ) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 64.dp, y = (-80).dp)
                        .size(190.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.07f))
                )
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconChip(O11Icons.Bell, O11.Surface, Color.White.copy(alpha = 0.14f), size = 44.dp, iconSize = 22.dp, radius = 14.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Akses notifikasi aktif", fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp, color = O11.Surface)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Notifikasi aplikasi terpilih diteruskan otomatis ke jam.",
                                style = O11Type.Label,
                                color = Color(0xFFD8F3EA),
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.16f)))
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF9FF5D2)))
                        Spacer(Modifier.width(8.dp))
                        Text("Izin diberikan", style = O11Type.Label, color = Color(0xFFD8F3EA), modifier = Modifier.weight(1f))
                        StatusPill(text = "Aktif", bg = Color.White.copy(alpha = 0.14f), fg = O11.Surface, horizontalPadding = 14.dp)
                    }
                }
            }
        } else {
            // Permission missing card
            O11Card(modifier = Modifier.fillMaxWidth(), radius = 28.dp, color = O11.AmberBg, bordered = false) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconChip(O11Icons.Bell, O11.AmberText, O11.Surface, size = 44.dp, iconSize = 22.dp, radius = 14.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Akses notifikasi belum aktif", fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp, color = O11.Ink)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Aktifkan agar notifikasi aplikasi terpilih bisa diteruskan ke jam.",
                                style = O11Type.Label,
                                color = O11.Muted,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    O11Button("Buka pengaturan akses", onOpenSettings, Modifier.fillMaxWidth(), height = 40.dp, fontSize = 13.sp)
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        SectionHeader(title = "Aplikasi diteruskan", action = "Kelola", onAction = onOpenSettings)
        Spacer(Modifier.height(12.dp))

        O11Card(modifier = Modifier.fillMaxWidth(), radius = 24.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
                NOTIF_APPS.forEachIndexed { index, app ->
                    val installedPkg = remember(app.pkgs) { app.pkgs.firstOrNull { isInstalled(context, it) } }
                    val installed = installedPkg != null
                    val checked = installed && installedPkg in enabledPackages
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(app.bg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(app.glyph, color = app.fg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.name, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, lineHeight = 18.sp, color = if (installed) O11.Ink else O11.Faint)
                            Spacer(Modifier.height(1.dp))
                            Text(
                                if (installed) app.sub else "Belum terpasang",
                                style = O11Type.Tiny,
                                color = O11.Muted,
                            )
                        }
                        Toggle(
                            checked = checked,
                            onCheckedChange = { value ->
                                installedPkg?.let { pkg ->
                                    scope.launch { prefs.setPackageEnabled(pkg, value) }
                                }
                            },
                            enabled = installed,
                        )
                    }
                    if (index < NOTIF_APPS.lastIndex) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(O11.Border))
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        O11Button("Kirim notifikasi uji", onSendTest, Modifier.fillMaxWidth(), height = 50.dp, fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        Text(
            text = message ?: "Pratinjau akan muncul di jam dalam 1–2 detik.",
            style = O11Type.Label,
            color = O11.Muted,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
    }
}
