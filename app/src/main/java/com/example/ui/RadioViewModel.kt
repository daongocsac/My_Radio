package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.RadioDatabase
import com.example.data.local.RadioPreferences
import com.example.data.model.RadioStationEntity
import com.example.data.model.StationCategory
import com.example.data.model.StationFilter
import com.example.data.model.SyncStatus
import com.example.data.repository.RadioRepository
import com.example.data.sync.NetworkStatus
import com.example.data.sync.OfficialStreamSyncManager
import com.example.player.PlaybackUiState
import com.example.player.RadioPlaybackService
import com.example.player.RadioPlayerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RadioUiState(
    val stations: List<RadioStationEntity> = emptyList(),
    val filteredStations: List<RadioStationEntity> = emptyList(),
    val selectedFilter: StationFilter = StationFilter.FAVORITES,
    val searchQuery: String = "",
    val isSearchOpen: Boolean = false,
    val currentStation: RadioStationEntity? = null,
    val playback: PlaybackUiState = PlaybackUiState(),
    val isSyncing: Boolean = false,
    val lastGlobalSyncAt: Long = 0L,
    val syncStatusBanner: String? = null,
    val sleepTimerRemainingMinutes: Int? = null,
    val filterCounts: Map<StationFilter, Int> = emptyMap(),
)

class RadioViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: RadioRepository
    private val playerController = RadioPlayerController(
        context = application,
        onNeedLiveRefresh = { failedStation ->
            handleLiveRefreshOnPlaybackError(failedStation)
        },
    )

    private val searchQuery = MutableStateFlow("")
    private val isSearchOpen = MutableStateFlow(false)
    private val isSyncing = MutableStateFlow(false)
    private val syncStatusBanner = MutableStateFlow<String?>(null)
    private val localSelectedStationId = MutableStateFlow<String?>(null)

    init {
        val db = RadioDatabase.getInstance(application)
        val prefs = RadioPreferences(application)
        repository = RadioRepository(
            dao = db.radioStationDao(),
            preferences = prefs,
            syncManager = OfficialStreamSyncManager(),
        )

        playerController.connect()

        viewModelScope.launch {
            RadioPlaybackService.sleepTimerExpiredEvents.collect {
                syncStatusBanner.value = "Đã tự động tắt đài theo hẹn giờ."
            }
        }

        viewModelScope.launch {
            val catalogUpdated = repository.ensureSeeded()
            localSelectedStationId.value = repository.lastStationId.first()
            val lastSync = repository.lastGlobalSyncAt.first()
            val twentyFourHoursMillis = 24 * 60 * 60 * 1000L
            val isStale = lastSync == 0L || (System.currentTimeMillis() - lastSync) > twentyFourHoursMillis
            // Only auto-sync in background when on unmetered Wi-Fi (saves 4G data and battery).
            // Users can always tap Sync manually on 4G at any time.
            val canAutoSync = NetworkStatus.isConnected(application) && NetworkStatus.isUnmetered(application)
            if ((catalogUpdated || isStale) && canAutoSync) {
                syncAllOfficialSources(silentIfUnchanged = true)
            }
        }
    }

    // Derived list/counts recompute only when stations, filter, or searchQuery change
    // — not on playback buffering ticks, timer countdowns, or snackbar updates.
    private val filteredSectionFlow = combine(
        repository.stations,
        repository.selectedFilter,
        searchQuery,
        isSearchOpen,
    ) { stations, filter, query, searchVisible ->
        val counts = buildMap {
            put(StationFilter.FAVORITES, stations.count { it.isFavorite })
            put(StationFilter.ALL, stations.size)
            put(
                StationFilter.VIETNAM_DOMESTIC,
                stations.count { it.category == StationCategory.VIETNAM_DOMESTIC },
            )
            put(
                StationFilter.VIETNAMESE_INTL,
                stations.count { it.category == StationCategory.VIETNAMESE_INTL },
            )
            put(StationFilter.CHINESE, stations.count { it.category == StationCategory.CHINESE })
            put(StationFilter.ENGLISH, stations.count { it.category == StationCategory.ENGLISH })
        }

        val categoryFiltered = when (filter) {
            StationFilter.FAVORITES -> stations.filter { it.isFavorite }
            StationFilter.ALL -> stations
            StationFilter.VIETNAM_DOMESTIC ->
                stations.filter { it.category == StationCategory.VIETNAM_DOMESTIC }
            StationFilter.VIETNAMESE_INTL ->
                stations.filter { it.category == StationCategory.VIETNAMESE_INTL }
            StationFilter.CHINESE -> stations.filter { it.category == StationCategory.CHINESE }
            StationFilter.ENGLISH -> stations.filter { it.category == StationCategory.ENGLISH }
        }

        val normalizedQuery = query.trim().lowercase()
        val finalFiltered = if (normalizedQuery.isEmpty()) {
            categoryFiltered
        } else {
            stations.filter { station ->
                station.name.lowercase().contains(normalizedQuery) ||
                    station.broadcaster.lowercase().contains(normalizedQuery) ||
                    station.subtitle.lowercase().contains(normalizedQuery) ||
                    station.languageLabel.lowercase().contains(normalizedQuery) ||
                    station.officialDomain.lowercase().contains(normalizedQuery)
            }
        }

        FilteredSection(
            stations = stations,
            filteredStations = finalFiltered,
            selectedFilter = filter,
            searchQuery = query,
            isSearchOpen = searchVisible,
            filterCounts = counts,
        )
    }.distinctUntilChanged()

    private val syncFlow = combine(
        isSyncing,
        repository.lastGlobalSyncAt,
        syncStatusBanner,
        RadioPlaybackService.sleepTimerRemainingMinutes,
    ) { syncing, lastSync, banner, sleepMinutes ->
        SyncSection(syncing, lastSync, banner, sleepMinutes)
    }

    val uiState: StateFlow<RadioUiState> = combine(
        filteredSectionFlow,
        syncFlow,
        playerController.playbackState,
        localSelectedStationId,
    ) { base, sync, playback, lastSelectedId ->
        val activeId = playback.currentStationId ?: lastSelectedId
        val activeStation = base.stations.find { it.id == activeId }
            ?: base.stations.firstOrNull { it.isFavorite }
            ?: base.stations.firstOrNull()

        RadioUiState(
            stations = base.stations,
            filteredStations = base.filteredStations,
            selectedFilter = base.selectedFilter,
            searchQuery = base.searchQuery,
            isSearchOpen = base.isSearchOpen,
            currentStation = activeStation,
            playback = playback,
            isSyncing = sync.isSyncing,
            lastGlobalSyncAt = sync.lastGlobalSyncAt,
            syncStatusBanner = sync.syncStatusBanner,
            sleepTimerRemainingMinutes = sync.sleepTimerRemainingMinutes,
            filterCounts = base.filterCounts,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = RadioUiState(),
    )

    fun selectFilter(filter: StationFilter) {
        viewModelScope.launch {
            repository.saveSelectedFilter(filter)
        }
    }

    fun toggleSearch() {
        val next = !isSearchOpen.value
        isSearchOpen.value = next
        if (!next) {
            searchQuery.value = ""
        }
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun onStationClicked(station: RadioStationEntity) {
        localSelectedStationId.value = station.id
        viewModelScope.launch {
            repository.saveLastStationId(station.id)
        }
        if (playerController.isCurrentlyActive(station.id)) {
            playerController.pause()
        } else {
            playerController.playStationDirectly(station)
        }
    }

    fun toggleCurrentPlayPause() {
        val current = uiState.value.currentStation ?: return
        onStationClicked(current)
    }

    fun stopPlayback() {
        playerController.stop()
    }

    fun playNextStation() {
        val list = uiState.value.filteredStations.ifEmpty { uiState.value.stations }
        if (list.isEmpty()) return
        val currentId = uiState.value.currentStation?.id
        val index = list.indexOfFirst { it.id == currentId }
        val next = list[(index + 1) % list.size]
        localSelectedStationId.value = next.id
        viewModelScope.launch { repository.saveLastStationId(next.id) }
        playerController.playStationDirectly(next)
    }

    fun playPreviousStation() {
        val list = uiState.value.filteredStations.ifEmpty { uiState.value.stations }
        if (list.isEmpty()) return
        val currentId = uiState.value.currentStation?.id
        val index = list.indexOfFirst { it.id == currentId }
        val prevIndex = if (index <= 0) list.lastIndex else index - 1
        val prev = list[prevIndex]
        localSelectedStationId.value = prev.id
        viewModelScope.launch { repository.saveLastStationId(prev.id) }
        playerController.playStationDirectly(prev)
    }

    fun toggleFavorite(station: RadioStationEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(station)
        }
    }

    fun syncAllOfficialSources(silentIfUnchanged: Boolean = false) {
        if (isSyncing.value) return
        if (!NetworkStatus.isConnected(getApplication())) {
            if (!silentIfUnchanged) {
                syncStatusBanner.value = "Không có kết nối mạng để cập nhật nguồn phát."
            }
            return
        }
        viewModelScope.launch {
            isSyncing.value = true
            val outcomes = runCatching { repository.syncAllFromOfficialSources() }.getOrNull()
            isSyncing.value = false

            if (outcomes != null) {
                val updatedCount = outcomes.count { it.syncStatus == SyncStatus.UPDATED }
                val verifiedCount = outcomes.count {
                    it.syncStatus == SyncStatus.VERIFIED || it.syncStatus == SyncStatus.FALLBACK
                }
                if (!silentIfUnchanged || updatedCount > 0) {
                    syncStatusBanner.value = when {
                        updatedCount > 0 ->
                            "Đã cập nhật $updatedCount link mới & xác thực $verifiedCount đài từ nguồn chính thức."
                        verifiedCount > 0 ->
                            "Đã kiểm tra $verifiedCount/${outcomes.size} đài từ trang nguồn chính thức."
                        else ->
                            "Không thể kết nối mạng để làm mới, giữ nguyên danh sách đã lưu."
                    }
                }
            } else if (!silentIfUnchanged) {
                syncStatusBanner.value = "Có lỗi khi đồng bộ nguồn, vui lòng thử lại."
            }
        }
    }

    fun syncSingleStation(stationId: String) {
        if (isSyncing.value) return
        if (!NetworkStatus.isConnected(getApplication())) {
            syncStatusBanner.value = "Không có kết nối mạng để cập nhật nguồn phát."
            return
        }
        viewModelScope.launch {
            isSyncing.value = true
            val outcome = runCatching { repository.syncSingleStation(stationId) }.getOrNull()
            isSyncing.value = false
            if (outcome != null) {
                syncStatusBanner.value = outcome.sourceNote
                val activeUrl = playerController.getActiveStreamUrl()
                // Only restart playback if the resolved URL actually changed
                if (uiState.value.currentStation?.id == stationId &&
                    uiState.value.playback.isPlaying &&
                    outcome.syncStatus != SyncStatus.OFFLINE &&
                    outcome.resolvedUrl != activeUrl
                ) {
                    val refreshed = uiState.value.stations.find { it.id == stationId }
                    if (refreshed != null) {
                        playerController.playResolvedUrl(
                            station = refreshed,
                            resolvedUrl = outcome.resolvedUrl,
                            usingFallback = outcome.syncStatus == SyncStatus.FALLBACK,
                        )
                    }
                }
            }
        }
    }

    private fun handleLiveRefreshOnPlaybackError(failedStation: RadioStationEntity) {
        if (!NetworkStatus.isConnected(getApplication())) {
            playerController.failCurrentPlayback(
                "Mất kết nối mạng — sẽ tự phát lại khi có sóng.",
            )
            return
        }
        viewModelScope.launch {
            val outcome = runCatching { repository.syncSingleStation(failedStation.id) }.getOrNull()
            if (outcome != null &&
                outcome.syncStatus != SyncStatus.OFFLINE &&
                outcome.resolvedUrl != playerController.getActiveStreamUrl()
            ) {
                val updatedStation = failedStation.copy(
                    streamUrl = outcome.resolvedUrl,
                    syncStatus = outcome.syncStatus,
                    lastSyncedAt = outcome.syncedAt,
                    sourceNote = outcome.sourceNote,
                )
                playerController.playResolvedUrl(
                    station = updatedStation,
                    resolvedUrl = outcome.resolvedUrl,
                    usingFallback = outcome.syncStatus == SyncStatus.FALLBACK,
                    isAutoRefreshRetry = true,
                )
            } else {
                playerController.failCurrentPlayback(
                    "Đài ${failedStation.name} tạm không phản hồi từ nguồn phát.",
                )
            }
        }
    }

    fun addCustomStation(
        name: String,
        broadcaster: String,
        sourceOrStreamUrl: String,
        category: StationCategory,
    ) {
        if (name.isBlank() || sourceOrStreamUrl.isBlank()) return
        viewModelScope.launch {
            isSyncing.value = true
            val added = runCatching {
                repository.addCustomStation(name, broadcaster, sourceOrStreamUrl, category)
            }.getOrNull()
            isSyncing.value = false
            if (added != null) {
                syncStatusBanner.value = "Đã thêm đài ${added.name} vào danh sách yêu thích."
            }
        }
    }

    fun updateStationManualStream(
        stationId: String,
        streamUrl: String,
        fallbackUrl: String,
    ) {
        viewModelScope.launch {
            val updated = runCatching {
                repository.saveManualStreamUrls(stationId, streamUrl, fallbackUrl)
            }.getOrNull()
            if (updated == null) {
                syncStatusBanner.value = "Link không hợp lệ. Vui lòng nhập link bắt đầu bằng http:// hoặc https://."
                return@launch
            }
            syncStatusBanner.value = "Đã lưu link thủ công cho đài ${updated.name}."
            if (uiState.value.playback.currentStationId == stationId &&
                (uiState.value.playback.isPlaying || uiState.value.playback.isBuffering)
            ) {
                playerController.playResolvedUrl(
                    station = updated,
                    resolvedUrl = updated.streamUrl,
                    usingFallback = false,
                )
            }
        }
    }

    fun deleteStation(station: RadioStationEntity) {
        viewModelScope.launch {
            if (uiState.value.playback.currentStationId == station.id ||
                uiState.value.currentStation?.id == station.id
            ) {
                playerController.stop()
                if (localSelectedStationId.value == station.id) {
                    localSelectedStationId.value = null
                }
            }
            repository.deleteStation(station.id)
            syncStatusBanner.value = "Đã xóa đài ${station.name}"
        }
    }

    fun restoreDefaultStations() {
        viewModelScope.launch {
            repository.restoreDefaultStations()
            syncStatusBanner.value = "Đã khôi phục danh sách đài mặc định."
        }
    }

    fun setSleepTimer(minutes: Int?) {
        playerController.setSleepTimer(minutes)
    }

    fun dismissSyncBanner() {
        syncStatusBanner.value = null
    }

    override fun onCleared() {
        playerController.release()
        super.onCleared()
    }

    private data class FilteredSection(
        val stations: List<RadioStationEntity>,
        val filteredStations: List<RadioStationEntity>,
        val selectedFilter: StationFilter,
        val searchQuery: String,
        val isSearchOpen: Boolean,
        val filterCounts: Map<StationFilter, Int>,
    )

    private data class SyncSection(
        val isSyncing: Boolean,
        val lastGlobalSyncAt: Long,
        val syncStatusBanner: String?,
        val sleepTimerRemainingMinutes: Int?,
    )
}
