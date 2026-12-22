package id.o11.companion.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "sync_prefs")

class SyncPrefs(context: Context) {
    private val appContext = context.applicationContext
    private val data = appContext.dataStore.data

    val lastSyncMillis: Flow<Long> = data.map { it[LAST_SYNC_MILLIS] ?: 0L }
    val autoSync: Flow<Boolean> = data.map { it[AUTO_SYNC] ?: true }
    val syncOnConnect: Flow<Boolean> = data.map { it[SYNC_ON_CONNECT] ?: true }
    val foregroundService: Flow<Boolean> = data.map { it[FOREGROUND_SERVICE] ?: false }
    val autoLogin: Flow<Boolean> = data.map { it[AUTO_LOGIN] ?: true }
    val autoBind: Flow<Boolean> = data.map { it[AUTO_BIND] ?: true }
    val userId: Flow<String> = data.map { it[USER_ID] ?: DEFAULT_USER_ID }
    val userName: Flow<String> = data.map { it[USER_NAME] ?: DEFAULT_USER_NAME }
    val enabledPackages: Flow<Set<String>> = data.map { it[ENABLED_PACKAGES] ?: DEFAULT_PACKAGES }

    suspend fun markSynced(nowMillis: Long = System.currentTimeMillis()) {
        appContext.dataStore.edit { prefs -> prefs[LAST_SYNC_MILLIS] = nowMillis }
    }

    suspend fun setAutoSync(value: Boolean) = put(AUTO_SYNC, value)
    suspend fun setSyncOnConnect(value: Boolean) = put(SYNC_ON_CONNECT, value)
    suspend fun setForegroundService(value: Boolean) = put(FOREGROUND_SERVICE, value)
    suspend fun setAutoLogin(value: Boolean) = put(AUTO_LOGIN, value)
    suspend fun setAutoBind(value: Boolean) = put(AUTO_BIND, value)

    suspend fun setPackageEnabled(pkg: String, enabled: Boolean) {
        appContext.dataStore.edit { prefs ->
            val current = prefs[ENABLED_PACKAGES] ?: DEFAULT_PACKAGES
            prefs[ENABLED_PACKAGES] = if (enabled) current + pkg else current - pkg
        }
    }

    private suspend fun put(key: androidx.datastore.preferences.core.Preferences.Key<Boolean>, value: Boolean) {
        appContext.dataStore.edit { prefs -> prefs[key] = value }
    }

    companion object {
        const val DEFAULT_USER_ID = "10000"
        const val DEFAULT_USER_NAME = "Jae"
        val DEFAULT_PACKAGES = setOf(
            "com.whatsapp",
            "org.telegram.messenger",
            "org.telegram.messenger.web",
            "com.google.android.apps.messaging",
        )

        private val LAST_SYNC_MILLIS = longPreferencesKey("last_sync_millis")
        private val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        private val SYNC_ON_CONNECT = booleanPreferencesKey("sync_on_connect")
        private val FOREGROUND_SERVICE = booleanPreferencesKey("foreground_service")
        private val AUTO_LOGIN = booleanPreferencesKey("auto_login")
        private val AUTO_BIND = booleanPreferencesKey("auto_bind")
        private val USER_ID = stringPreferencesKey("user_id")
        private val USER_NAME = stringPreferencesKey("user_name")
        private val ENABLED_PACKAGES = stringSetPreferencesKey("enabled_packages")
    }
}
