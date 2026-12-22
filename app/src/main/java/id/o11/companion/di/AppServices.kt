package id.o11.companion.di

import android.content.Context
import id.o11.companion.ble.AndroidBleTransport
import id.o11.companion.data.SyncPrefs
import id.o11.companion.device.DeviceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Tiny manual service locator (no DI framework in the skeleton). */
object AppServices {
    lateinit var transport: AndroidBleTransport
        private set
    lateinit var deviceManager: DeviceManager
        private set
    lateinit var syncPrefs: SyncPrefs
        private set

    @Synchronized
    fun init(context: Context) {
        if (::transport.isInitialized) return
        val appContext = context.applicationContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        transport = AndroidBleTransport(appContext)
        syncPrefs = SyncPrefs(appContext, scope)
        deviceManager = DeviceManager(transport, scope, appContext, syncPrefs)
    }
}
