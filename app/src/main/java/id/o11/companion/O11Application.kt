package id.o11.companion

import android.app.Application
import id.o11.companion.di.AppServices
import id.o11.companion.service.DeviceForegroundService
import id.o11.companion.sync.HealthSyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class O11Application : Application() {
    override fun onCreate() {
        super.onCreate()
        AppServices.init(this)
        CoroutineScope(Dispatchers.IO).launch {
            val state = AppServices.syncPrefs.state.first()
            HealthSyncScheduler.sync(this@O11Application, state.autoSync)
            if (state.foregroundService) {
                runCatching { DeviceForegroundService.start(this@O11Application) }
            }
        }
    }
}
