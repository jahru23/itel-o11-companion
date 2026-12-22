package id.o11.companion.ui.screens

import android.content.Context
import android.provider.Settings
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.o11.companion.di.AppServices
import id.o11.companion.notification.WatchNotificationListener
import id.o11.companion.ui.IconChip
import id.o11.companion.ui.O11Button
import id.o11.companion.ui.O11Card
import id.o11.companion.ui.O11Icons
import id.o11.companion.ui.StatusPill
import id.o11.companion.ui.Toggle
import id.o11.companion.ui.theme.O11
import id.o11.companion.ui.theme.O11Type
import id.o11.protocol.ConnectionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ForwardApp(
    val pkgs: List<String>,
    val glyph: String,
    val name: String,
    val bg: Color,
    val fg: Color,
)

private val FORWARD_APPS = listOf(
    ForwardApp(listOf("com.whatsapp", "com.whatsapp.w4b"), "W", "WhatsApp", Color(0xFFE3F7EC), Color(0xFF1B9C5A)),
    ForwardApp(listOf("org.telegram.messenger", "org.telegram.messenger.web"), "T", "Telegram", Color(0xFFE6F1FD), Color(0xFF2F80D6)),
    ForwardApp(listOf("com.google.android.apps.messaging", "com.android.mms"), "S", "Pesan SMS", Color(0xFFEAF1EE), Color(0xFF3F7A6B)),
    ForwardApp(listOf("com.google.android.gm"), "E", "Gmail", Color(0xFFFDEEE8), Color(0xFFDD6340)),
)

private fun isListenerEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
    return flat.split(':').any { it.startsWith(context.packageName) }
}

private fun isInstalled(context: Context, pkg: String): Boolean =
    runCatching { context.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)

@Composable
fun PerangkatScreen(
    onScan: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onSendTestNotification: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = AppServices.deviceManager
    val prefs = AppServices.syncPrefs
    val state by manager.connectionState.collectAsState()
    val deviceName by manager.deviceName.collectAsState()
    val address by manager.address.collectAsState()
    val battery by manager.battery.collectAsState()
    val deviceInfo by manager.deviceInfo.collectAsState()
    val prefState by prefs.state.collectAsState()
    val enabledPackages = prefState.enabledPackages

    val serviceConnected by WatchNotificationListener.connected.collectAsState()
    val listenerSettingEnabled by produceState(initialValue = false, context, serviceConnected) {
        value = withContext(Dispatchers.IO) { isListenerEnabled(context) }
    }
    val installedPkgs by produceState<Map<ForwardApp, String?>>(initialValue = emptyMap(), context) {
        value = withContext(Dispatchers.IO) {
            FORWARD_APPS.associateWith { app -> app.pkgs.firstOrNull { isInstalled(context, it) } }
        }
    }
    val listenerActive = serviceConnected || listenerSettingEnabled
    var testSent by remember { mutableStateOf(false) }

    LaunchedEffect(testSent) {
        if (testSent) {
            delay(2500L)
            testSent = false
        }
    }

    val connected = state == ConnectionState.CONNECTED
    val batteryLabel = battery?.let { (if (it.charging) "⚡ " else "") + "${it.percent}%" } ?: "—%"
    val batteryFraction = ((battery?.percent ?: 0) / 100f).coerceIn(0f, 1f)
    val fwSubtitle = deviceInfo?.let {
        "FW v${it.firmwareVersion()} · " + if (connected) "BLE aktif" else "tersimpan"
    } ?: if (connected) "BLE · koneksi aktif" else "BLE · belum terhubung"
    val sensorSummary = deviceInfo?.supportedHealthLabels()?.joinToString(" · ")?.ifEmpty { "Dasar" } ?: "—"

    val barShape = remember { RoundedCornerShape(3.dp) }
    val appIconShape = remember { RoundedCornerShape(10.dp) }
    val pillBtnShape = remember { RoundedCornerShape(14.dp) }

    ScreenFrame {
        // Header
        Column(Modifier.padding(start = 4.dp)) {
            Text("Perangkat", style = O11Type.Title, color = O11.Ink)
            Spacer(Modifier.height(3.dp))
            Text("Kelola jam dan notifikasi", style = O11Type.Body, color = O11.Muted)
        }

        Spacer(Modifier.height(16.dp))

        // Mint device status card with actions inside
        O11Card(
            modifier = Modifier.fillMaxWidth(),
            radius = 24.dp,
            color = O11.MintCard,
            bordered = false,
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconChip(
                        icon = O11Icons.Watch,
                        tint = O11.Accent,
                        bg = O11.Surface,
                        size = 48.dp,
                        iconSize = 24.dp,
                        radius = 15.dp,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = deviceName ?: "itel ISW-O11",
                            fontSize = 17.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = O11.Ink,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(fwSubtitle, style = O11Type.Label, color = O11.Muted, maxLines = 1)
                    }
                    StatusPill(
                        text = if (connected) "Terhubung" else "Terputus",
                        bg = Color.White.copy(alpha = 0.78f),
                        fg = if (connected) O11.Accent else O11.Muted,
                        dot = if (connected) O11.Accent else O11.Faint,
                        horizontalPadding = 10.dp,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Baterai", style = O11Type.Label, color = O11.Muted, modifier = Modifier.weight(1f))
                    Text(batteryLabel, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = O11.Ink)
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(barShape).background(O11.Surface)) {
                    if (batteryFraction > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(batteryFraction)
                                .height(6.dp)
                                .clip(barShape)
                                .background(O11.Accent)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    O11Button("Sambung ulang", onScan, Modifier.weight(1f), height = 42.dp, fontSize = 13.sp)
                    O11Button("Putuskan", onDisconnect, Modifier.weight(1f), primary = false, height = 42.dp, fontSize = 13.sp)
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Notifikasi ke jam section
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Notifikasi ke jam", style = O11Type.Section, color = O11.Ink, modifier = Modifier.weight(1f))
            Text(
                text = if (listenerActive) "Akses aktif" else "Aktifkan akses",
                style = O11Type.Sub.copy(fontWeight = FontWeight.SemiBold),
                color = if (listenerActive) O11.Accent else O11.AmberText,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenNotificationSettings)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.height(10.dp))

        O11Card(modifier = Modifier.fillMaxWidth(), radius = 22.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (testSent) "Notifikasi uji dikirim ke jam" else "Teruskan aplikasi terpilih ke layar jam",
                        style = O11Type.Label,
                        color = if (testSent) O11.Accent else O11.Muted,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        maxLines = 1,
                    )
                    Box(
                        modifier = Modifier
                            .height(28.dp)
                            .clip(pillBtnShape)
                            .background(O11.Mint)
                            .clickable {
                                testSent = true
                                onSendTestNotification()
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (testSent) "Terkirim" else "Uji",
                            color = O11.Accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
                InfoDivider()
                FORWARD_APPS.forEachIndexed { index, app ->
                    val installedPkg = installedPkgs[app]
                    val installed = installedPkg != null
                    val checked = installed && installedPkg in enabledPackages
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(34.dp).clip(appIconShape).background(app.bg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(app.glyph, color = app.fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = app.name,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 18.sp,
                                color = if (installed) O11.Ink else O11.Faint,
                            )
                            if (!installed) {
                                Text("Belum terpasang", style = O11Type.Tiny, color = O11.Faint)
                            }
                        }
                        Toggle(
                            checked = checked,
                            onCheckedChange = { value ->
                                installedPkg?.let { pkg ->
                                    scope.launch(Dispatchers.IO) { prefs.setPackageEnabled(pkg, value) }
                                }
                            },
                            enabled = installed,
                        )
                    }
                    if (index < FORWARD_APPS.lastIndex) {
                        InfoDivider()
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Compact device info + diagnostics row
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 22.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)) {
                KeyValueRow(label = "Alamat BLE", value = address ?: "—")
                InfoDivider()
                KeyValueRow(label = "Sensor didukung", value = sensorSummary)
                InfoDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenDiagnostics)
                        .padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Diagnostik protokol",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = O11.Accent,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(O11Icons.ChevronRight, contentDescription = null, tint = O11.Accent, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = O11Type.Label, color = O11.Muted, modifier = Modifier.padding(end = 12.dp))
        Text(
            text = value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = O11.Ink,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

@Composable
private fun InfoDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(O11.Border))
}
