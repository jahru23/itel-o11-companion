package id.o11.companion.companion

import android.companion.CompanionDeviceService
import android.os.Build
import androidx.annotation.RequiresApi
import id.o11.companion.di.AppServices
import id.o11.companion.service.DeviceForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Bound by the system when the associated watch comes into BLE range.
 * This is Google's recommended low-latency wearable path: the app process
 * does not need to stay resident for the link to be re-established.
 */
@Suppress("DEPRECATION")
@RequiresApi(Build.VERSION_CODES.S)
class WatchCompanionService : CompanionDeviceService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDeviceAppeared(associationId: String) {
        super.onDeviceAppeared(associationId)
        DeviceForegroundService.start(this)
        scope.launch { AppServices.deviceManager.scanAndConnect() }
    }

    override fun onDeviceDisappeared(associationId: String) {
        super.onDeviceDisappeared(associationId)
        scope.launch { AppServices.deviceManager.disconnect() }
    }
}
