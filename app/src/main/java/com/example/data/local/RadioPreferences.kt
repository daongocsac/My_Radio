package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.StationFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.radioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "song_dai_prefs"
)

class RadioPreferences(private val context: Context) {

    private val keyLastGlobalSync = longPreferencesKey("last_global_sync_at")
    private val keyLastStationId = stringPreferencesKey("last_station_id")
    private val keySelectedFilter = stringPreferencesKey("selected_filter")
    private val keyCatalogVersion = intPreferencesKey("catalog_version")

    val lastGlobalSyncAt: Flow<Long> = context.radioDataStore.data.map { prefs ->
        prefs[keyLastGlobalSync] ?: 0L
    }

    val lastStationId: Flow<String?> = context.radioDataStore.data.map { prefs ->
        prefs[keyLastStationId]
    }

    val selectedFilter: Flow<StationFilter> = context.radioDataStore.data.map { prefs ->
        val raw = prefs[keySelectedFilter]
        runCatching { if (raw != null) StationFilter.valueOf(raw) else StationFilter.FAVORITES }
            .getOrDefault(StationFilter.FAVORITES)
    }

    val catalogVersion: Flow<Int> = context.radioDataStore.data.map { prefs ->
        prefs[keyCatalogVersion] ?: 0
    }

    suspend fun setLastGlobalSyncAt(timestamp: Long) {
        context.radioDataStore.edit { it[keyLastGlobalSync] = timestamp }
    }

    suspend fun setLastStationId(stationId: String) {
        context.radioDataStore.edit { it[keyLastStationId] = stationId }
    }

    suspend fun setSelectedFilter(filter: StationFilter) {
        context.radioDataStore.edit { it[keySelectedFilter] = filter.name }
    }

    suspend fun setCatalogVersion(version: Int) {
        context.radioDataStore.edit { it[keyCatalogVersion] = version }
    }
}
