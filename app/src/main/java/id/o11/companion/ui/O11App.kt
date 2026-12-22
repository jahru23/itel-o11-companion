package id.o11.companion.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import id.o11.companion.di.AppServices
import id.o11.companion.health.HealthWriter
import id.o11.companion.service.DeviceForegroundService
import id.o11.companion.ui.screens.BerandaScreen
import id.o11.companion.ui.screens.DiagnostikScreen
import id.o11.companion.ui.screens.KesehatanScreen
import id.o11.companion.ui.screens.PengaturanScreen
import id.o11.companion.ui.screens.PerangkatScreen
import id.o11.companion.ui.theme.O11
import id.o11.protocol.ConnectionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun O11App() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = AppServices.deviceManager
    val prefs = AppServices.syncPrefs

    var tab by rememberSaveable { mutableStateOf(Tab.BERANDA) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    var pendingScan by remember { mutableStateOf(false) }
    var hcAvailable by remember { mutableStateOf(true) }
    var hcGranted by remember { mutableStateOf(false) }

    val hcPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        hcGranted = granted.containsAll(HealthWriter.REQUIRED_PERMISSIONS)
    }

    LaunchedEffect(Unit) {
        hcAvailable = withContext(Dispatchers.IO) {
            runCatching { HealthWriter.isAvailable(context) }.getOrDefault(false)
        }
    }

    LaunchedEffect(tab) {
        if (tab == Tab.KESEHATAN) {
            val (available, granted) = withContext(Dispatchers.IO) {
                val avail = runCatching { HealthWriter.isAvailable(context) }.getOrDefault(false)
                val perms = if (avail) {
                    runCatching { HealthWriter.grantedPermissions(context) }.getOrDefault(emptySet())
                } else {
                    emptySet()
                }
                avail to perms
            }
            hcAvailable = available
            hcGranted = granted.containsAll(HealthWriter.REQUIRED_PERMISSIONS)
        }
    }

    val blePermissions = remember {
        if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (pendingScan) {
            pendingScan = false
            val granted = if (Build.VERSION.SDK_INT >= 31) {
                result[Manifest.permission.BLUETOOTH_SCAN] == true
            } else {
                result[Manifest.permission.ACCESS_FINE_LOCATION] == true
            }
            if (granted) scope.launch(Dispatchers.IO) { manager.scanAndConnect() }
        }
    }

    val startScan: () -> Unit = remember(context, scope, manager, blePermissions) {
        {
            val missing = blePermissions.filter {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isEmpty()) {
                scope.launch(Dispatchers.IO) { manager.scanAndConnect() }
            } else {
                pendingScan = true
                permissionLauncher.launch(missing.toTypedArray())
            }
        }
    }

    val openHealthConnect: () -> Unit = remember(context) {
        {
            val intent = Intent("androidx.health.ACTION_HEALTH_CONNECT_SETTINGS")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }.onFailure {
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:com.google.android.apps.healthdata")
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }
    }

    val openNotificationAccess: () -> Unit = remember(context) {
        {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    val handleForegroundService: (Boolean) -> Unit = remember(context, scope, prefs) {
        { enabled ->
            scope.launch(Dispatchers.IO) { prefs.setForegroundService(enabled) }
            if (enabled) {
                DeviceForegroundService.start(context)
            } else {
                context.stopService(Intent(context, DeviceForegroundService::class.java))
            }
        }
    }

    val onOpenHealth: () -> Unit = remember { { tab = Tab.KESEHATAN } }
    val onOpenNotifications: () -> Unit = remember { { tab = Tab.PERANGKAT } }
    val onOpenProfile: () -> Unit = remember { { tab = Tab.PENGATURAN } }
    val onOpenDiagnostics: () -> Unit = remember { { showDiagnostics = true } }
    val onCloseDiagnostics: () -> Unit = remember { { showDiagnostics = false } }
    val onSyncHealth: () -> Unit = remember(scope, manager) {
        { scope.launch(Dispatchers.IO) { manager.sendHealthSweep() } }
    }
    val onSyncTime: () -> Unit = remember(scope, manager) {
        { scope.launch(Dispatchers.IO) { manager.sendTimeSync() } }
    }
    val onFindWatch: () -> Unit = remember(scope, manager, startScan) {
        {
            if (manager.connectionState.value == ConnectionState.CONNECTED) {
                scope.launch(Dispatchers.IO) { manager.findWatch() }
            } else {
                startScan()
            }
        }
    }
    val onDisconnect: () -> Unit = remember(scope, manager) {
        { scope.launch(Dispatchers.IO) { manager.disconnect() } }
    }
    val onRequestHealthPermissions: () -> Unit = remember(hcPermissionLauncher) {
        { hcPermissionLauncher.launch(HealthWriter.REQUIRED_PERMISSIONS) }
    }
    val onSendTestNotification: () -> Unit = remember(scope, manager, context) {
        {
            scope.launch(Dispatchers.IO) {
                manager.pushNotification(
                    context.packageName,
                    "Orbis",
                    "Tes notifikasi ke jam",
                )
            }
        }
    }
    val onSendProfile: () -> Unit = remember(scope, manager) {
        { scope.launch(Dispatchers.IO) { manager.sendUserInfo() } }
    }

    if (showDiagnostics) {
        DiagnostikScreen(onBack = onCloseDiagnostics)
        return
    }

    Column(Modifier.fillMaxSize().background(O11.Bg)) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.BERANDA -> BerandaScreen(
                    onOpenHealth = onOpenHealth,
                    onSyncHealth = onSyncHealth,
                    onSyncTime = onSyncTime,
                    onFindWatch = onFindWatch,
                    onOpenNotifications = onOpenNotifications,
                    onOpenProfile = onOpenProfile,
                )

                Tab.PERANGKAT -> PerangkatScreen(
                    onScan = startScan,
                    onDisconnect = onDisconnect,
                    onOpenDiagnostics = onOpenDiagnostics,
                    onOpenNotificationSettings = openNotificationAccess,
                    onSendTestNotification = onSendTestNotification,
                )

                Tab.KESEHATAN -> KesehatanScreen(
                    hcAvailable = hcAvailable,
                    hcGranted = hcGranted,
                    onRequestHealthPermissions = onRequestHealthPermissions,
                    onOpenHealthConnect = openHealthConnect,
                )

                Tab.PENGATURAN -> PengaturanScreen(
                    onSendProfile = onSendProfile,
                    onForegroundServiceChange = handleForegroundService,
                )
            }
        }
        BottomNav(selected = tab, onSelect = remember { { tab = it } })
    }
}
