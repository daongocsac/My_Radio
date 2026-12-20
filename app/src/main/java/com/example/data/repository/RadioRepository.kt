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
        val catalog = CuratedStationsCatalog.initialStations()
        val validCatalogIds = catalog.map { it.id }

        if (storedVersion == 0 && count == 0) {
            dao.insertAll(catalog)
            preferences.setCatalogVersion(CuratedStationsCatalog.CATALOG_VERSION)
            return true
        }

        // Always prune orphaned built-in stations (e.g. restored from old backup or prior catalog)
        // while never touching user-added custom stations (isCustom = 1).
        dao.deleteRemovedBuiltInStations(validCatalogIds)

        if (storedVersion < CuratedStationsCatalog.CATALOG_VERSION) {
            val existingById = dao.getAllStationsOnce().associateBy { it.id }
            val updatedBuiltIns = catalog.mapNotNull { fresh ->
                val existing = existingById[fresh.id]
                when {
                    existing != null && existing.sourceNote.startsWith(MANUAL_SOURCE_NOTE_PREFIX) ->
                        fresh.copy(
                            isFavorite = existing.isFavorite,
                            streamUrl = existing.streamUrl,
                            fallbackStreamUrl = existing.fallbackStreamUrl,
                            streamFormat = existing.streamFormat,
                            lastSyncedAt = existing.lastSyncedAt,
                            syncStatus = existing.syncStatus,
                            sourceNote = existing.sourceNote,
                        )
                    existing != null -> fresh.copy(isFavorite = existing.isFavorite)
                    storedVersion == 0 -> fresh
                    storedVersion < 4 && fresh.id in CuratedStationsCatalog.v4AddedStationIds -> fresh
                    storedVersion < 6 && fresh.id in CuratedStationsCatalog.v6AddedStationIds -> fresh
                    storedVersion < 7 && fresh.id in CuratedStationsCatalog.v7AddedStationIds -> fresh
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
            .filterNot { it.sourceNote.startsWith(MANUAL_SOURCE_NOTE_PREFIX) }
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
        val streamFormat = when {
            discoveredStream.contains(".m3u8", ignoreCase = true) -> "HLS Live"
            discoveredStream.contains(".aac", ignoreCase = true) ||
                discoveredStream.contains("revma.com", ignoreCase = true) -> "AAC Live"
            else -> "Audio Live"
        }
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
            streamFormat = streamFormat,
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

    suspend fun saveManualStreamUrls(
        stationId: String,
        newStreamUrl: String,
        newFallbackUrl: String,
    ): RadioStationEntity? {
        val station = dao.getStationById(stationId) ?: return null
        val trimmedPrimary = newStreamUrl.trim()
        if (!trimmedPrimary.startsWith("http://", ignoreCase = true) &&
            !trimmedPrimary.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }
        val trimmedFallbackInput = newFallbackUrl.trim()
        val resolvedFallback = when {
            trimmedFallbackInput.startsWith("http://", ignoreCase = true) ||
                trimmedFallbackInput.startsWith("https://", ignoreCase = true) -> trimmedFallbackInput
            trimmedFallbackInput.isEmpty() &&
                station.streamUrl.isNotBlank() &&
                station.streamUrl != trimmedPrimary -> station.streamUrl
            trimmedFallbackInput.isEmpty() -> ""
            else -> station.fallbackStreamUrl
        }
        val format = when {
            trimmedPrimary.contains(".m3u8", ignoreCase = true) -> "HLS Live"
            trimmedPrimary.contains(".aac", ignoreCase = true) ||
                trimmedPrimary.contains("revma.com", ignoreCase = true) -> "AAC Live"
            else -> "Audio Live"
        }
        val now = System.currentTimeMillis()
        dao.updateManualStreams(
            id = stationId,
            streamUrl = trimmedPrimary,
            fallbackStreamUrl = resolvedFallback,
            streamFormat = format,
            syncStatus = com.example.data.model.SyncStatus.UPDATED,
            lastSyncedAt = now,
            sourceNote = MANUAL_SOURCE_NOTE_PREFIX,
        )
        return station.copy(
            streamUrl = trimmedPrimary,
            fallbackStreamUrl = resolvedFallback,
            streamFormat = format,
            syncStatus = com.example.data.model.SyncStatus.UPDATED,
            lastSyncedAt = now,
            sourceNote = MANUAL_SOURCE_NOTE_PREFIX,
        )
    }

    suspend fun deleteStation(stationId: String) {
        dao.deleteStationById(stationId)
    }

    suspend fun restoreDefaultStations() {
        val catalog = CuratedStationsCatalog.initialStations()
        dao.deleteRemovedBuiltInStations(catalog.map { it.id })
        dao.insertAll(catalog)
        preferences.setCatalogVersion(CuratedStationsCatalog.CATALOG_VERSION)
    }

    companion object {
        const val MANUAL_SOURCE_NOTE_PREFIX = "Đã cập nhật thủ công"
    }
}
