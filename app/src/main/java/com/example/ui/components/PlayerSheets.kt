package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.RadioStationEntity
import com.example.data.model.StationCategory
import com.example.data.model.SyncStatus
import com.example.player.PlaybackUiState
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.VerifiedTealLight
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NowPlayingStudioPanel(
    station: RadioStationEntity,
    playback: PlaybackUiState,
    sleepTimerMinutes: Int?,
    isSyncing: Boolean,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onRefreshStation: () -> Unit,
    onOpenOfficialWebsite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isThisPlaying = playback.currentStationId == station.id && playback.isPlaying
    val isThisBuffering = playback.currentStationId == station.id && playback.isBuffering
    val accent = Color(station.accentHex)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Studio Visual Card
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = "${station.broadcaster} • ${station.languageLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenSleepTimer,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("sleep_timer_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = stringResource(R.string.cd_sleep_timer),
                                tint = if (sleepTimerMinutes != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = if (station.isFavorite) {
                                    Icons.Filled.Favorite
                                } else {
                                    Icons.Outlined.FavoriteBorder
                                },
                                contentDescription = stringResource(
                                    if (station.isFavorite) R.string.cd_unfavorite else R.string.cd_favorite,
                                ),
                                tint = if (station.isFavorite) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = station.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = station.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Live Audio Waveform Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    accent.copy(alpha = 0.12f),
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                ),
                            ),
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    StudioTunerWaveform(
                        isPlaying = isThisPlaying,
                        isBuffering = isThisBuffering,
                        accentColor = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when {
                            isThisBuffering -> "Đang kết nối luồng phát…"
                            isThisPlaying && playback.usingFallback -> "Đang phát (luồng dự phòng)"
                            isThisPlaying -> "Đang phát trực tiếp • ${station.streamFormat}"
                            playback.currentStationId == station.id && playback.errorMessage != null ->
                                playback.errorMessage
                            else -> "${station.frequencyOrTag} • Sẵn sàng phát"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (playback.currentStationId == station.id && playback.errorMessage != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f),
                    )

                    if (sleepTimerMinutes != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = "Tắt sau ${sleepTimerMinutes}p",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                // Playback Transport Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onPrevious,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("expanded_prev_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = stringResource(R.string.cd_prev_station),
                            modifier = Modifier.size(30.dp),
                        )
                    }

                    Surface(
                        onClick = onPlayPause,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("expanded_play_pause"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isThisBuffering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 3.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = if (isThisPlaying) {
                                        Icons.Rounded.Pause
                                    } else {
                                        Icons.Filled.PlayArrow
                                    },
                                    contentDescription = stringResource(
                                        if (isThisPlaying) R.string.cd_pause else R.string.cd_play,
                                    ),
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("expanded_next_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = stringResource(R.string.cd_next_station),
                            modifier = Modifier.size(30.dp),
                        )
                    }

                    IconButton(
                        onClick = onStop,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("expanded_stop_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.cd_stop),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }

        // Official Website Auto-Sync Card
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.source_info_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Trang nguồn: ${station.officialSourceUrl}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Luồng phát hiện tại: ${station.streamUrl}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (station.sourceNote.isNotBlank()) {
                    Text(
                        text = "${station.sourceNote} • ${formatTimestamp(station.lastSyncedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = VerifiedTealLight,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = onRefreshStation,
                        enabled = !isSyncing,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("refresh_single_source_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSyncing) "Đang lấy…" else "Cập nhật link",
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenOfficialWebsite,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_official_site_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Mở trang gốc", maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpandedPlayerBottomSheet(
    station: RadioStationEntity,
    playback: PlaybackUiState,
    sleepTimerMinutes: Int?,
    isSyncing: Boolean,
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onRefreshStation: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val uriHandler = LocalUriHandler.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
        ) {
            NowPlayingStudioPanel(
                station = station,
                playback = playback,
                sleepTimerMinutes = sleepTimerMinutes,
                isSyncing = isSyncing,
                onPlayPause = onPlayPause,
                onStop = onStop,
                onPrevious = onPrevious,
                onNext = onNext,
                onToggleFavorite = onToggleFavorite,
                onOpenSleepTimer = onOpenSleepTimer,
                onRefreshStation = onRefreshStation,
                onOpenOfficialWebsite = {
                    runCatching { uriHandler.openUri(station.officialSourceUrl) }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationSourceSheet(
    station: RadioStationEntity,
    isSyncing: Boolean,
    onDismiss: () -> Unit,
    onRefreshStation: () -> Unit,
    onSaveManualStream: (streamUrl: String, fallbackUrl: String) -> Unit,
    onDeleteStation: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isEditingManual by remember(station.id) { mutableStateOf(false) }
    var manualPrimaryUrl by remember(station.id, station.streamUrl) { mutableStateOf(station.streamUrl) }
    var manualFallbackUrl by remember(station.id, station.fallbackStreamUrl) {
        mutableStateOf(station.fallbackStreamUrl)
    }
    var validationError by remember(station.id) { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close),
                    )
                }
            }

            SyncStatusPill(status = station.syncStatus)

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            InfoLine(label = "Website nguồn chính thức", value = station.officialSourceUrl)
            InfoLine(label = "Link luồng phát (Primary)", value = station.streamUrl)
            if (station.fallbackStreamUrl.isNotBlank()) {
                InfoLine(label = "Link dự phòng (Mirror)", value = station.fallbackStreamUrl)
            }
            InfoLine(
                label = "Lần đồng bộ gần nhất",
                value = if (station.lastSyncedAt > 0L) {
                    "${formatTimestamp(station.lastSyncedAt)} • ${station.sourceNote}"
                } else {
                    "Chưa đồng bộ trực tuyến"
                },
            )

            Spacer(modifier = Modifier.height(4.dp))

            if (isEditingManual) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.source_edit_manual),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Dán link luồng trực tiếp (.m3u8, .aac, revma.com…). Link cũ sẽ tự giữ làm dự phòng nếu bạn để trống ô dự phòng.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = manualPrimaryUrl,
                            onValueChange = {
                                manualPrimaryUrl = it
                                validationError = null
                            },
                            label = { Text("Link luồng phát chính") },
                            placeholder = { Text("https://.../playlist.m3u8") },
                            singleLine = true,
                            isError = validationError != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manual_stream_primary_input"),
                        )
                        OutlinedTextField(
                            value = manualFallbackUrl,
                            onValueChange = { manualFallbackUrl = it },
                            label = { Text("Link dự phòng (tùy chọn)") },
                            placeholder = { Text("https://...") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manual_stream_fallback_input"),
                        )
                        validationError?.let { error ->
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        ) {
                            TextButton(
                                onClick = {
                                    manualPrimaryUrl = station.streamUrl
                                    manualFallbackUrl = station.fallbackStreamUrl
                                    validationError = null
                                    isEditingManual = false
                                },
                            ) {
                                Text("Hủy")
                            }
                            Button(
                                onClick = {
                                    val primary = manualPrimaryUrl.trim()
                                    if (!primary.startsWith("http://", ignoreCase = true) &&
                                        !primary.startsWith("https://", ignoreCase = true)
                                    ) {
                                        validationError = "Link phải bắt đầu bằng http:// hoặc https://"
                                        return@Button
                                    }
                                    onSaveManualStream(primary, manualFallbackUrl.trim())
                                    isEditingManual = false
                                },
                                modifier = Modifier.testTag("save_manual_stream_button"),
                            ) {
                                Text(stringResource(R.string.source_save_manual))
                            }
                        }
                    }
                }
            } else {
                FilledTonalButton(
                    onClick = {
                        manualPrimaryUrl = station.streamUrl
                        manualFallbackUrl = station.fallbackStreamUrl
                        validationError = null
                        isEditingManual = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_manual_stream_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.source_edit_manual))
                }
            }

            Button(
                onClick = onRefreshStation,
                enabled = !isSyncing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isSyncing) {
                        stringResource(R.string.action_syncing)
                    } else {
                        stringResource(R.string.source_refresh_one)
                    },
                )
            }

            OutlinedButton(
                onClick = { runCatching { uriHandler.openUri(station.officialSourceUrl) } },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.source_open_web))
            }

            TextButton(
                onClick = onDeleteStation,
                modifier = Modifier
                    .align(Alignment.End)
                    .testTag("delete_station_sheet_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_delete_station),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SyncStatusPill(status: SyncStatus) {
    val (label, color) = when (status) {
        SyncStatus.VERIFIED -> stringResource(R.string.status_verified) to VerifiedTealLight
        SyncStatus.UPDATED -> stringResource(R.string.status_updated) to VerifiedTealLight
        SyncStatus.FALLBACK -> stringResource(R.string.status_fallback) to BroadcastAmber
        SyncStatus.OFFLINE -> stringResource(R.string.status_offline) to Color(0xFFEF4444)
        SyncStatus.PENDING -> stringResource(R.string.status_pending) to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTimerDialog(
    currentMinutes: Int?,
    onSelectMinutes: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(15, 30, 45, 60, 90)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.sleep_timer_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (currentMinutes != null) {
                        "Đài sẽ tự động dừng phát sau $currentMinutes phút nữa."
                    } else {
                        "Chọn thời gian tự động tắt phát thanh:"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    options.forEach { mins ->
                        FilterChip(
                            selected = currentMinutes == mins,
                            onClick = {
                                onSelectMinutes(mins)
                                onDismiss()
                            },
                            label = { Text("$mins phút") },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cd_close))
            }
        },
        dismissButton = {
            if (currentMinutes != null) {
                TextButton(
                    onClick = {
                        onSelectMinutes(null)
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.sleep_timer_off))
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddCustomStationDialog(
    onAdd: (name: String, broadcaster: String, url: String, category: StationCategory) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var broadcaster by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(StationCategory.VIETNAM_DOMESTIC) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.action_add_station),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên đài phát thanh") },
                    placeholder = { Text("Ví dụ: VOH FM 99.9") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_station_name_input"),
                )
                OutlinedTextField(
                    value = broadcaster,
                    onValueChange = { broadcaster = it },
                    label = { Text("Đơn vị phát (tùy chọn)") },
                    placeholder = { Text("VOH / BBC / NHK") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Link trang nguồn hoặc .m3u8 / .aac") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_station_url_input"),
                )
                Text(
                    text = "Nhóm ngôn ngữ",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StationCategory.entries.forEach { entry ->
                        FilterChip(
                            selected = category == entry,
                            onClick = { category = entry },
                            label = { Text(entry.displayLabel) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onAdd(name, broadcaster, url, category)
                    onDismiss()
                },
                enabled = name.isNotBlank() && url.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_station_button"),
            ) {
                Text("Lưu đài")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        },
    )
}

@Composable
fun DeleteStationConfirmDialog(
    station: RadioStationEntity,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.delete_station_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.delete_station_confirm, station.name),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.testTag("confirm_delete_station_button"),
            ) {
                Text(text = stringResource(R.string.action_delete_station))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Hủy")
            }
        },
    )
}

fun formatTimestamp(epochMillis: Long): String {
    if (epochMillis <= 0L) return "Chưa cập nhật"
    val formatter = SimpleDateFormat("HH:mm dd/MM", Locale.getDefault())
    return formatter.format(Date(epochMillis))
}
