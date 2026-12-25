package id.o11.companion.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import id.o11.companion.di.AppServices
import id.o11.protocol.ConnectionState
import kotlinx.coroutines.flow.first

class HealthSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        AppServices.init(applicationContext)
        if (!AppServices.syncPrefs.autoSync.first()) return Result.success()
        val manager = AppServices.deviceManager
        if (manager.connectionState.value != ConnectionState.CONNECTED) {
            runCatching { manager.scanAndConnect(syncAfterConnect = false) }
        }
        if (manager.connectionState.value == ConnectionState.CONNECTED) {
            runCatching { manager.sendHealthSweep() }
        }
        return Result.success()
    }
}
