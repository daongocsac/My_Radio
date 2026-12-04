package com.example.data.repository

import com.example.data.local.RadioPreferences
import com.example.data.local.RadioStationDao
import com.example.data.model.CuratedStationsCatalog
import com.example.data.model.RadioStationEntity
import com.example.data.model.StationCategory
import com.example.data.model.StationFilter
import com.example.data.sync.OfficialStreamSyncManager
import com.example.data.sync.StationSyncOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class RadioRepository(
    private val dao: RadioStationDao,
    private val preferences: RadioPreferences,
    private val syncManager: OfficialStreamSyncManager,
) {
    val stations: Flow<List<RadioStationEntity>> = dao.observeAllStations()
    val lastGlobalSyncAt: Flow<Long> = preferences.lastGlobalSyncAt
    val lastStationId: Flow<String?> = preferences.lastStationId
    val selectedFilter: Flow<StationFilter> = preferences.selectedFilter

    suspend fun ensureSeeded(): Boolean {
        val count = dao.getCount()
        val storedVersion = preferences.catalogVersion.first()
        if (storedVersion == 0 && count == 0) {
            dao.insertAll(CuratedStationsCatalog.initialStations())
            preferences.setCatalogVersion(CuratedStationsCatalog.CATALOG_VERSION)
            return true
        } else if (storedVersion < CuratedStationsCatalog.CATALOG_VERSION) {
            val currentStations = dao.getAllStationsOnce()
            CuratedStationsCatalog.deprecatedStationIds.forEach { removedId ->
                dao.deleteStationById(removedId)
            }
            currentStations
                .filter { !it.isCustom && it.broadcaster.equals("VOA", ignoreCase = true) }
                .forEach { dao.deleteStationById(it.id) }
            val existingById = dao.getAllStationsOnce().associateBy { it.id }
            val updatedBuiltIns = CuratedStationsCatalog.initialStations().mapNotNull { fresh ->
                val existing = existingById[fresh.id]
                when {
                    existing != null -> fresh.copy(isFavorite = existing.isFavorite)
                    storedVersion == 0 -> fresh
                    storedVersion < 4 && fresh.id in CuratedStationsCatalog.v4AddedStationIds -> fresh
                    else -> null
                }
            }
            if (updatedBuiltIns.isNotEmpty()) {
                dao.insertAll(updatedBuiltIns)
            }
            preferences.setCatalogVersion(CuratedStationsCatalog.CATALOG_VERSION)
            return true
        }
        return false
    }

    suspend fun toggleFavorite(station: RadioStationEntity) {
        dao.setFavorite(station.id, !station.isFavorite)
    }

    suspend fun saveSelectedFilter(filter: StationFilter) {
        preferences.setSelectedFilter(filter)
    }

    suspend fun saveLastStationId(stationId: String) {
        preferences.setLastStationId(stationId)
    }

    suspend fun syncAllFromOfficialSources(): List<StationSyncOutcome> {
        ensureSeeded()
        val currentStations = dao.getAllStationsOnce()
        val outcomes = syncManager.syncAllStations(currentStations)
        outcomes.forEach { outcome ->
            dao.updateSyncResult(
                id = outcome.stationId,
                streamUrl = outcome.resolvedUrl,
                syncStatus = outcome.syncStatus,
                lastSyncedAt = outcome.syncedAt,
                sourceNote = outcome.sourceNote,
            )
        }
        preferences.setLastGlobalSyncAt(System.currentTimeMillis())
        return outcomes
    }

    suspend fun syncSingleStation(stationId: String): StationSyncOutcome? {
        val station = dao.getStationById(stationId) ?: return null
        val outcome = syncManager.syncSingleStation(station)
        dao.updateSyncResult(
            id = outcome.stationId,
            streamUrl = outcome.resolvedUrl,
            syncStatus = outcome.syncStatus,
            lastSyncedAt = outcome.syncedAt,
            sourceNote = outcome.sourceNote,
        )
        return outcome
    }

    suspend fun resolvePlayableStreamUrl(station: RadioStationEntity): StationSyncOutcome {
        val outcome = syncManager.resolvePlayableStreamUrl(station)
        dao.updateSyncResult(
            id = outcome.stationId,
            streamUrl = outcome.resolvedUrl,
            syncStatus = outcome.syncStatus,
            lastSyncedAt = outcome.syncedAt,
            sourceNote = outcome.sourceNote,
        )
        return outcome
    }

    suspend fun addCustomStation(
        name: String,
        broadcaster: String,
        sourceOrStreamUrl: String,
        category: StationCategory,
    ): RadioStationEntity {
        val trimmedUrl = sourceOrStreamUrl.trim()
        val discoveredStream = syncManager.discoverStreamFromUrl(trimmedUrl) ?: trimmedUrl
        val id = "custom_${System.currentTimeMillis()}"
        val domain = runCatching { java.net.URI(trimmedUrl).host ?: "custom" }.getOrDefault("custom")
        val entity = RadioStationEntity(
            id = id,
            name = name.trim(),
            broadcaster = broadcaster.trim().ifEmpty { "CUSTOM" },
            subtitle = "Đài tự thêm • $domain",
            category = category,
            languageLabel = category.displayLabel,
            frequencyOrTag = "Custom Live",
            officialSourceUrl = trimmedUrl,
            officialDomain = domain,
            streamUrl = discoveredStream,
            fallbackStreamUrl = trimmedUrl,
            streamFormat = if (discoveredStream.contains(".m3u8")) "HLS" else "Audio",
            accentHex = when (category) {
                StationCategory.VIETNAM_DOMESTIC -> 0xFFD93829
                StationCategory.VIETNAMESE_INTL -> 0xFF1D6FD8
                StationCategory.CHINESE -> 0xFFC62828
                StationCategory.ENGLISH -> 0xFF0F766E
            },
            isFavorite = true,
            isCustom = true,
            sortOrder = 100,
            lastSyncedAt = System.currentTimeMillis(),
            sourceNote = "Đã thêm bởi người dùng",
        )
        dao.insertStation(entity)
        return entity
    }

    suspend fun deleteStation(stationId: String) {
        dao.deleteStationById(stationId)
    }

    suspend fun restoreDefaultStations() {
        dao.insertAll(CuratedStationsCatalog.initialStations())
        preferences.setCatalogVersion(CuratedStationsCatalog.CATALOG_VERSION)
    }
}
