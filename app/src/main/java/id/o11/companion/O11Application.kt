package id.o11.companion

import android.app.Application
import id.o11.companion.di.AppServices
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
            val enabled = AppServices.syncPrefs.autoSync.first()
            HealthSyncScheduler.sync(this@O11Application, enabled)
        }
    }
}
