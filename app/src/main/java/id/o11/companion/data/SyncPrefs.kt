package id.o11.companion.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "sync_prefs")

class SyncPrefs(context: Context) {
    private val appContext = context.applicationContext

    val lastSyncMillis: Flow<Long> = appContext.dataStore.data.map { prefs ->
        prefs[LAST_SYNC_MILLIS] ?: 0L
    }

    suspend fun markSynced(nowMillis: Long = System.currentTimeMillis()) {
        appContext.dataStore.edit { prefs ->
            prefs[LAST_SYNC_MILLIS] = nowMillis
        }
    }

    private companion object {
        val LAST_SYNC_MILLIS = longPreferencesKey("last_sync_millis")
    }
}
