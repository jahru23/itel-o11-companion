package id.o11.companion

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import id.o11.companion.di.AppServices
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = AppServices.deviceManager
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val state by manager.connectionState.collectAsState()
                    val message by manager.message.collectAsState()
                    val deviceName by manager.deviceName.collectAsState()
                    val discovered by manager.discoveredServices.collectAsState()

                    val permissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestMultiplePermissions()
                    ) { /* result handled implicitly by the transport on next scan */ }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text("itel ISW-O11 Companion", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(16.dp))
                        Text("Perangkat: ${deviceName ?: "(belum terhubung)"}")
                        Text("Status: $state")
                        message?.let { Text(it) }
                        Spacer(Modifier.height(24.dp))
                        Row {
                            Button(onClick = {
                                val perms = mutableListOf(
                                    Manifest.permission.POST_NOTIFICATIONS
                                )
                                if (Build.VERSION.SDK_INT >= 31) {
                                    perms += Manifest.permission.BLUETOOTH_SCAN
                                    perms += Manifest.permission.BLUETOOTH_CONNECT
                                } else {
                                    perms += Manifest.permission.ACCESS_FINE_LOCATION
                                }
                                permissionLauncher.launch(perms.toTypedArray())
                            }) { Text("Minta izin") }
                            Spacer(Modifier.padding(8.dp))
                            Button(onClick = {
                                lifecycleScope.launch { manager.scanAndConnect() }
                            }) { Text("Pindai & hubungkan") }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = {
                            lifecycleScope.launch { manager.disconnect() }
                        }) { Text("Putuskan") }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = {
                            lifecycleScope.launch { manager.sendBindAuth() }
                        }) { Text("Kirim Bind Auth (uji)") }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = {
                            lifecycleScope.launch { manager.sendBindEmpty() }
                        }) { Text("Bind Kosong (uji)") }
                        Spacer(Modifier.height(12.dp))
                        Row {
                            Button(onClick = {
                                lifecycleScope.launch { manager.sendLoginQuery() }
                            }) { Text("Login Query (uji)") }
                            Spacer(Modifier.padding(8.dp))
                            Button(onClick = {
                                lifecycleScope.launch { manager.sendLoginRequest() }
                            }) { Text("Kirim Login (uji)") }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = {
                            lifecycleScope.launch { manager.sendUserInfo() }
                        }) { Text("Kirim Profil (uji)") }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = {
                            lifecycleScope.launch { manager.sendTimeSync() }
                        }) { Text("Sinkron Waktu (uji)") }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = {
                            lifecycleScope.launch { manager.sendHealthProbe(0) }
                        }) { Text("Sync Kesehatan t0 (uji)") }
                        if (discovered.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            Text("GATT jam:", style = MaterialTheme.typography.titleMedium)
                            discovered.take(80).forEach { line ->
                                Text(line, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
