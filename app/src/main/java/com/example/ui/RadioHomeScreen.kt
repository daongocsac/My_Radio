package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.RadioStationEntity
import com.example.data.model.StationFilter
import com.example.player.PlaybackUiState
import com.example.ui.components.AddCustomStationDialog
import com.example.ui.components.BroadcastEqualizerBars
import com.example.ui.components.DeleteStationConfirmDialog
import com.example.ui.components.ExpandedPlayerBottomSheet
import com.example.ui.components.NowPlayingStudioPanel
import com.example.ui.components.SleepTimerDialog
import com.example.ui.components.StationCard
import com.example.ui.components.StationSourceSheet
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.VerifiedTealLight

@Composable
fun RadioHomeScreen(
    viewModel: RadioViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val snackbarHostState = remember { SnackbarHostState() }

    var isPlayerExpanded by remember { mutableStateOf(false) }
    var sourceSheetStationId by remember { mutableStateOf<String?>(null) }
    var isSleepTimerOpen by remember { mutableStateOf(false) }
    var isAddStationOpen by remember { mutableStateOf(false) }
    var stationPendingDeletion by remember { mutableStateOf<RadioStationEntity?>(null) }
    var askedNotificationPermission by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // Playback continues regardless; notification is enhanced when granted.
    }

    val requestNotificationPermissionIfNeeded: () -> Unit = {
        if (!askedNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askedNotificationPermission = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val playWithPermissionCheck: (RadioStationEntity) -> Unit = { station ->
        requestNotificationPermissionIfNeeded()
        viewModel.onStationClicked(station)
    }

    LaunchedEffect(uiState.syncStatusBanner) {
        val message = uiState.syncStatusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.dismissSyncBanner()
    }

    val sourceSheetStation = sourceSheetStationId?.let { id ->
        uiState.stations.find { it.id == id }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideLayout = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding(),
                )
            },
            bottomBar = {
                if (!isWideLayout && uiState.currentStation != null) {
                    DockedMiniPlayer(
                        station = uiState.currentStation!!,
                        playback = uiState.playback,
                        sleepTimerMinutes = uiState.sleepTimerRemainingMinutes,
                        onExpand = { isPlayerExpanded = true },
                        onPlayPause = {
                            requestNotificationPermissionIfNeeded()
                            viewModel.toggleCurrentPlayPause()
                        },
                        onNext = {
                            requestNotificationPermissionIfNeeded()
                            viewModel.playNextStation()
                        },
                    )
                }
            },
        ) { innerPadding ->
            if (isWideLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxHeight(),
                    ) {
                        StudioHeader(
                            uiState = uiState,
                            onToggleSearch = viewModel::toggleSearch,
                            onSyncAll = { viewModel.syncAllOfficialSources(silentIfUnchanged = false) },
                            onOpenAddStation = { isAddStationOpen = true },
                        )
                        SearchAndFilterSection(
                            uiState = uiState,
                            onQueryChange = viewModel::updateSearchQuery,
                            onSelectFilter = viewModel::selectFilter,
                        )
                        StationListPane(
                            uiState = uiState,
                            onPlayStation = playWithPermissionCheck,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onInspectSource = { sourceSheetStationId = it.id },
                            onRefreshSource = { viewModel.syncSingleStation(it.id) },
                            onDeleteStation = { stationPendingDeletion = it },
                            onRestoreDefaultStations = viewModel::restoreDefaultStations,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight(),
                    ) {
                        uiState.currentStation?.let { station ->
                            NowPlayingStudioPanel(
                                station = station,
                                playback = uiState.playback,
                                sleepTimerMinutes = uiState.sleepTimerRemainingMinutes,
                                isSyncing = uiState.isSyncing,
                                onPlayPause = {
                                    requestNotificationPermissionIfNeeded()
                                    viewModel.toggleCurrentPlayPause()
                                },
                                onStop = viewModel::stopPlayback,
                                onPrevious = {
                                    requestNotificationPermissionIfNeeded()
                                    viewModel.playPreviousStation()
                                },
                                onNext = {
                                    requestNotificationPermissionIfNeeded()
                                    viewModel.playNextStation()
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(station) },
                                onOpenSleepTimer = { isSleepTimerOpen = true },
                                onRefreshStation = { viewModel.syncSingleStation(station.id) },
                                onOpenOfficialWebsite = {
                                    runCatching { uriHandler.openUri(station.officialSourceUrl) }
                                },
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .statusBarsPadding()
                        .widthIn(max = 640.dp)
                        .align(Alignment.TopCenter),
                ) {
                    StudioHeader(
                        uiState = uiState,
                        onToggleSearch = viewModel::toggleSearch,
                        onSyncAll = { viewModel.syncAllOfficialSources(silentIfUnchanged = false) },
                        onOpenAddStation = { isAddStationOpen = true },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                    SearchAndFilterSection(
                        uiState = uiState,
                        onQueryChange = viewModel::updateSearchQuery,
                        onSelectFilter = viewModel::selectFilter,
                    )
                    StationListPane(
                        uiState = uiState,
                        onPlayStation = playWithPermissionCheck,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onInspectSource = { sourceSheetStationId = it.id },
                        onRefreshSource = { viewModel.syncSingleStation(it.id) },
                        onDeleteStation = { stationPendingDeletion = it },
                        onRestoreDefaultStations = viewModel::restoreDefaultStations,
                    )
                }
            }
        }
    }

    if (isPlayerExpanded && uiState.currentStation != null) {
        val current = uiState.currentStation!!
        ExpandedPlayerBottomSheet(
            station = current,
            playback = uiState.playback,
            sleepTimerMinutes = uiState.sleepTimerRemainingMinutes,
            isSyncing = uiState.isSyncing,
            onDismiss = { isPlayerExpanded = false },
            onPlayPause = {
                requestNotificationPermissionIfNeeded()
                viewModel.toggleCurrentPlayPause()
            },
            onStop = viewModel::stopPlayback,
            onPrevious = {
                requestNotificationPermissionIfNeeded()
                viewModel.playPreviousStation()
            },
            onNext = {
                requestNotificationPermissionIfNeeded()
                viewModel.playNextStation()
            },
            onToggleFavorite = { viewModel.toggleFavorite(current) },
            onOpenSleepTimer = { isSleepTimerOpen = true },
            onRefreshStation = { viewModel.syncSingleStation(current.id) },
        )
    }

    if (sourceSheetStation != null) {
        StationSourceSheet(
            station = sourceSheetStation,
            isSyncing = uiState.isSyncing,
            onDismiss = { sourceSheetStationId = null },
            onRefreshStation = { viewModel.syncSingleStation(sourceSheetStation.id) },
            onSaveManualStream = { streamUrl, fallbackUrl ->
                viewModel.updateStationManualStream(sourceSheetStation.id, streamUrl, fallbackUrl)
            },
            onDeleteStation = {
                stationPendingDeletion = sourceSheetStation
                sourceSheetStationId = null
            },
        )
    }

    if (isSleepTimerOpen) {
        SleepTimerDialog(
            currentMinutes = uiState.sleepTimerRemainingMinutes,
            onSelectMinutes = viewModel::setSleepTimer,
            onDismiss = { isSleepTimerOpen = false },
        )
    }

    if (isAddStationOpen) {
        AddCustomStationDialog(
            onAdd = viewModel::addCustomStation,
            onDismiss = { isAddStationOpen = false },
        )
    }

    stationPendingDeletion?.let { targetStation ->
        DeleteStationConfirmDialog(
            station = targetStation,
            onConfirm = {
                viewModel.deleteStation(targetStation)
                stationPendingDeletion = null
            },
            onDismiss = { stationPendingDeletion = null },
        )
    }
}

@Composable
private fun StudioHeader(
    uiState: RadioUiState,
    onToggleSearch: () -> Unit,
    onSyncAll: () -> Unit,
    onOpenAddStation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = Color(0xFF131B2E),
        tonalElevation = 2.dp,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_studio_banner),
                contentDescription = stringResource(R.string.cd_studio_banner),
                contentScale = ContentScale.Crop,
                alpha = 0.42f,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xE6101728),
                                Color(0xAA101728),
                            ),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_love_radio_logo),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(44.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color(0xFFF6F2EA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.subtitle_studio),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB8C2D8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleSearch,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("search_toggle_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = stringResource(R.string.action_search),
                                tint = Color(0xFFF6F2EA),
                            )
                        }

                        IconButton(
                            onClick = onOpenAddStation,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("add_station_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.action_add_station),
                                tint = Color(0xFFF6F2EA),
                            )
                        }

                        IconButton(
                            onClick = onSyncAll,
                            enabled = !uiState.isSyncing,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sync_sources_button"),
                        ) {
                            SyncActionIcon(isSyncing = uiState.isSyncing)
                        }
                    }
                }

                // Official source sync status badge
                Surface(
                    onClick = onSyncAll,
                    color = Color(0x33FFFFFF),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (uiState.isSyncing) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        VerifiedTealLight
                                    },
                                ),
                        )
                        Text(
                            text = when {
                                uiState.isSyncing -> "Đang cập nhật link từ website chính thức…"
                                uiState.lastGlobalSyncAt > 0L ->
                                    "Nguồn chính thức đồng bộ lúc ${formatTimestamp(uiState.lastGlobalSyncAt)}"
                                else -> "Nhấn để đồng bộ link từ VOV, VOH, CRI, BBC, RFI"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE9E6DF),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchAndFilterSection(
    uiState: RadioUiState,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (StationFilter) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = uiState.isSearchOpen,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                singleLine = true,
                leadingIcon = {
                    Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                            )
                        }
                    }
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("search_input"),
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(StationFilter.entries) { filter ->
                val count = uiState.filterCounts[filter] ?: 0
                val selected = uiState.selectedFilter == filter && uiState.searchQuery.isBlank()
                FilterChip(
                    selected = selected,
                    onClick = { onSelectFilter(filter) },
                    label = {
                        Text(
                            text = "${filter.label} ($count)",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    leadingIcon = if (filter == StationFilter.FAVORITES) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Favorite,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        null
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                )
            }
        }
    }
}

@Composable
private fun StationListPane(
    uiState: RadioUiState,
    onPlayStation: (RadioStationEntity) -> Unit,
    onToggleFavorite: (RadioStationEntity) -> Unit,
    onInspectSource: (RadioStationEntity) -> Unit,
    onRefreshSource: (RadioStationEntity) -> Unit,
    onDeleteStation: (RadioStationEntity) -> Unit,
    onRestoreDefaultStations: () -> Unit,
) {
    if (uiState.filteredStations.isEmpty()) {
        val isAllEmpty = uiState.stations.isEmpty()
        val isSearchEmpty = uiState.searchQuery.isNotBlank()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Radio,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(48.dp),
                )
                Text(
                    text = stringResource(
                        when {
                            isAllEmpty -> R.string.empty_all_stations_title
                            isSearchEmpty -> R.string.empty_search_title
                            else -> R.string.empty_favorites_title
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(
                        when {
                            isAllEmpty -> R.string.empty_all_stations_subtitle
                            isSearchEmpty -> R.string.empty_search_subtitle
                            else -> R.string.empty_favorites_subtitle
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isAllEmpty) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onRestoreDefaultStations,
                        modifier = Modifier.testTag("restore_default_stations_button"),
                    ) {
                        Text(text = stringResource(R.string.action_restore_defaults))
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(
            items = uiState.filteredStations,
            key = { it.id },
        ) { station ->
            val isCurrent = uiState.playback.currentStationId == station.id
            StationCard(
                station = station,
                isCurrent = isCurrent,
                isPlaying = isCurrent && uiState.playback.isPlaying,
                isBuffering = isCurrent && uiState.playback.isBuffering,
                onPlayClick = { onPlayStation(station) },
                onToggleFavorite = { onToggleFavorite(station) },
                onInspectSource = { onInspectSource(station) },
                onRefreshSource = { onRefreshSource(station) },
                onDeleteClick = { onDeleteStation(station) },
            )
        }
    }
}

@Composable
private fun DockedMiniPlayer(
    station: RadioStationEntity,
    playback: PlaybackUiState,
    sleepTimerMinutes: Int?,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val isCurrentPlaying = playback.currentStationId == station.id && playback.isPlaying
    val isCurrentBuffering = playback.currentStationId == station.id && playback.isBuffering
    val accent = Color(station.accentHex)

    Surface(
        onClick = onExpand,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("mini_player_bar"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (isCurrentPlaying || isCurrentBuffering) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                if (isCurrentBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                } else if (isCurrentPlaying) {
                    BroadcastEqualizerBars(
                        isPlaying = true,
                        barColor = Color.White,
                        modifier = Modifier.size(width = 20.dp, height = 16.dp),
                    )
                } else {
                    Text(
                        text = station.broadcaster.take(4),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = when {
                            isCurrentBuffering -> stringResource(R.string.status_buffering)
                            isCurrentPlaying -> stringResource(R.string.status_on_air)
                            playback.currentStationId == station.id && playback.errorMessage != null ->
                                "Lỗi kết nối — nhấn mở rộng"
                            else -> "${station.broadcaster} • ${station.languageLabel}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCurrentPlaying) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (sleepTimerMinutes != null) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "${sleepTimerMinutes}p",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            IconButton(
                onClick = onPlayPause,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("mini_player_play_pause"),
            ) {
                Icon(
                    imageVector = if (isCurrentPlaying) Icons.Rounded.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (isCurrentPlaying) R.string.cd_pause else R.string.cd_play,
                    ),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }

            IconButton(
                onClick = onNext,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("mini_player_next"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(R.string.cd_next_station),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun SyncActionIcon(isSyncing: Boolean) {
    if (isSyncing) {
        val rotationTransition = rememberInfiniteTransition(label = "sync_spin")
        val syncAngle by rotationTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sync_angle",
        )
        Icon(
            imageVector = Icons.Rounded.Sync,
            contentDescription = stringResource(R.string.action_sync_sources),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.rotate(syncAngle),
        )
    } else {
        Icon(
            imageVector = Icons.Rounded.Sync,
            contentDescription = stringResource(R.string.action_sync_sources),
            tint = Color(0xFFF6F2EA),
        )
    }
}
