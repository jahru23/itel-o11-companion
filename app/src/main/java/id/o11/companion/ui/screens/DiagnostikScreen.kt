package id.o11.companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.o11.companion.di.AppServices
import id.o11.companion.ui.O11Card
import id.o11.companion.ui.O11Icons
import id.o11.companion.ui.SectionHeader
import id.o11.companion.ui.StatusPill
import id.o11.companion.ui.theme.O11
import id.o11.companion.ui.theme.O11Type
import id.o11.protocol.ConnectionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun DiagnostikScreen(onBack: () -> Unit) {
    val manager = AppServices.deviceManager
    val prefs = AppServices.syncPrefs
    val scope = rememberCoroutineScope()
    val state by manager.connectionState.collectAsState()
    val logs by manager.logs.collectAsState()
    val prefState by prefs.state.collectAsState()
    val userId = prefState.userId
    val healthActive by manager.healthSyncActive.collectAsState()
    val connected = state == ConnectionState.CONNECTED
    val listState = rememberLazyListState()

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            listState.scrollToItem(logs.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(O11.Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 24.dp)
    ) {
        // Header with back
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(O11.Surface)
                    .border(1.dp, O11.Border, CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(O11Icons.ChevronLeft, contentDescription = "Kembali", tint = O11.Ink, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text("Diagnostik", fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp, color = O11.Ink, modifier = Modifier.weight(1f))
            StatusPill(
                text = if (connected) "Terhubung" else stateLabel(state),
                bg = if (connected) O11.Mint else O11.AmberBg,
                fg = if (connected) O11.Accent else O11.AmberText,
                dot = if (connected) O11.Accent else O11.Amber,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Probe protokol Fc ke itel ISW-O11",
            style = O11Type.Body,
            color = O11.Muted,
            modifier = Modifier.padding(start = 4.dp),
        )

        Spacer(Modifier.height(16.dp))

        // Session card
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 22.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(8.dp).clip(CircleShape)
                        .background(if (connected) Color(0xFF17A67E) else O11.Amber)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (connected) "Sesi aktif · user $userId" else "Sesi belum aktif",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 18.sp,
                        color = O11.Ink,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Status ${stateLabel(state).lowercase()} · flags 0x00 · MTU 23" + if (healthActive) " · sync berjalan" else "",
                        style = O11Type.Tiny,
                        color = O11.Muted,
                    )
                }
                Icon(O11Icons.Sync, contentDescription = null, tint = O11.Accent, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(Modifier.height(18.dp))

        SectionHeader(title = "Probe cepat")
        Spacer(Modifier.height(10.dp))

        val probeRows = remember(userId, scope, manager) {
            val probes: List<Pair<String, () -> Unit>> = listOf(
                "Bind kosong" to { scope.launch(Dispatchers.IO) { manager.sendBindEmpty() } },
                "Bind 10000" to { scope.launch(Dispatchers.IO) { manager.sendBindAuth(userId) } },
                "Kirim login" to { scope.launch(Dispatchers.IO) { manager.sendLoginRequest(userId) } },
                "Kirim profil" to { scope.launch(Dispatchers.IO) { manager.sendUserInfo() } },
                "Sinkron waktu" to { scope.launch(Dispatchers.IO) { manager.sendTimeSync() } },
                "Cek baterai" to { scope.launch(Dispatchers.IO) { manager.requestBattery() } },
                "Info perangkat" to { scope.launch(Dispatchers.IO) { manager.requestDeviceConfig() } },
                "Cari jam" to { scope.launch(Dispatchers.IO) { manager.findWatch() } },
                "Sync kesehatan" to { scope.launch(Dispatchers.IO) { manager.sendHealthSweep() } },
            )
            probes.chunked(2)
        }
        probeRows.forEachIndexed { rowIndex, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEachIndexed { colIndex, (label, action) ->
                    ProbeButton(
                        label = label,
                        primary = rowIndex == probeRows.lastIndex && colIndex == pair.lastIndex,
                        onClick = action,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
            if (rowIndex < probeRows.lastIndex) Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(18.dp))

        SectionHeader(title = "Log paket", action = "Bersihkan", onAction = { manager.clearLog() })
        Spacer(Modifier.height(10.dp))

        // Log console
        O11Card(modifier = Modifier.fillMaxWidth(), radius = 24.dp, color = O11.Console, bordered = false) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFF26D5B)))
                    Spacer(Modifier.width(5.dp))
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFF2C14E)))
                    Spacer(Modifier.width(5.dp))
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF63D471)))
                    Spacer(Modifier.width(10.dp))
                    Text("fc.log · live", style = O11Type.Tiny.copy(fontWeight = FontWeight.SemiBold), color = O11.ConsoleGreen, modifier = Modifier.weight(1f))
                    Text("${logs.size} baris", style = O11Type.Tiny, color = O11.ConsoleMuted)
                }
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(280.dp)) {
                    if (logs.isEmpty()) {
                        Text(
                            "Belum ada trafik.\nTekan salah satu probe untuk mulai.",
                            style = O11Type.Mono,
                            color = O11.ConsoleMuted,
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            itemsIndexed(logs) { _, line ->
                                Text(
                                    text = line,
                                    style = O11Type.Mono.copy(color = logColor(line)),
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            "Hanya mengirim paket yang sudah terverifikasi aman.",
            style = O11Type.Tiny,
            color = O11.Faint,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun stateLabel(state: ConnectionState): String = when (state) {
    ConnectionState.CONNECTED -> "Terhubung"
    ConnectionState.CONNECTING, ConnectionState.PRE_CONNECTING -> "Menghubungkan"
    else -> "Terputus"
}

private fun logColor(line: String): Color = when {
    line.startsWith("→") -> O11.ConsoleGreen
    line.startsWith("←") && (line.contains("selesai") || line.contains("sukses")) -> O11.ConsoleOk
    line.startsWith("←") -> O11.ConsoleBright
    line.contains("Gagal", ignoreCase = true) || line.contains("gagal", ignoreCase = true) -> Color(0xFFFF8F7E)
    else -> O11.ConsoleWarn
}

@Composable
private fun ProbeButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(23.dp)
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(if (primary) O11.Accent else O11.Surface)
            .then(if (primary) Modifier else Modifier.border(1.dp, O11.Border, shape))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (primary) O11.Surface else O11.Ink,
            textAlign = TextAlign.Center,
        )
    }
}
