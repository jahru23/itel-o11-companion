package id.o11.companion

import android.app.Application
import id.o11.companion.ble.AndroidBleTransport
import id.o11.companion.di.AppServices

class O11Application : Application() {
    override fun onCreate() {
        super.onCreate()
        AppServices.init(this)
    }
}
