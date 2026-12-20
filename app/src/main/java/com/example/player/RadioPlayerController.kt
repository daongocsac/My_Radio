package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.data.model.RadioStationEntity
import com.example.data.sync.NetworkStatus
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlaybackUiState(
    val currentStationId: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val errorMessage: String? = null,
    val usingFallback: Boolean = false,
)

class RadioPlayerController(
    private val context: Context,
    private val onNeedLiveRefresh: ((RadioStationEntity) -> Unit)? = null,
) {

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingStart: Triple<RadioStationEntity, String, Boolean>? = null
    private var pendingSleepTimerMinutes: Int? = null
    private var activeStation: RadioStationEntity? = null
    private var activeStreamUrl: String? = null
    private val remainingMirrors = ArrayDeque<String>()
    private var refreshedFromOfficialOnce = false
    private var autoReconnectOnNetworkReturn = false
    private var userStopped = true
    private var networkCallbackRegistered = false

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val reconnectRunnable = Runnable {
        val station = activeStation
        val url = activeStreamUrl ?: station?.streamUrl
        if (autoReconnectOnNetworkReturn && !userStopped && station != null && !url.isNullOrBlank()) {
            autoReconnectOnNetworkReturn = false
            _playbackState.update {
                it.copy(
                    currentStationId = station.id,
                    isBuffering = true,
                    errorMessage = null,
                )
            }
            startMediaItem(station, url)
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (autoReconnectOnNetworkReturn && !userStopped && activeStation != null) {
                mainHandler.removeCallbacks(reconnectRunnable)
                // Brief settle delay when handing over between Wi-Fi and 4G towers
                mainHandler.postDelayed(reconnectRunnable, 800L)
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                autoReconnectOnNetworkReturn = false
            }
            _playbackState.update {
                it.copy(
                    isPlaying = isPlaying,
                    isBuffering = if (isPlaying) false else it.isBuffering,
                    errorMessage = if (isPlaying) null else it.errorMessage,
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            val idle = playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED
            _playbackState.update {
                it.copy(
                    isBuffering = buffering,
                    isPlaying = if (idle) false else (mediaController?.isPlaying == true),
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // Release decoder immediately on error
            mediaController?.stop()
            mediaController?.clearMediaItems()

            if (userStopped) return

            val station = activeStation
            val hasNetwork = NetworkStatus.isConnected(context)

            if (!hasNetwork && station != null) {
                autoReconnectOnNetworkReturn = true
                _playbackState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "Mất kết nối mạng — sẽ tự phát lại khi có sóng.",
                    )
                }
                return
            }

            val nextMirror = remainingMirrors.removeFirstOrNull()
            if (station != null && nextMirror != null) {
                _playbackState.update {
                    it.copy(
                        isBuffering = true,
                        usingFallback = true,
                        errorMessage = null,
                    )
                }
                startMediaItem(station, nextMirror)
                return
            }

            if (station != null && !refreshedFromOfficialOnce && onNeedLiveRefresh != null) {
                refreshedFromOfficialOnce = true
                _playbackState.update {
                    it.copy(
                        isBuffering = true,
                        errorMessage = null,
                    )
                }
                onNeedLiveRefresh.invoke(station)
                return
            }

            autoReconnectOnNetworkReturn = station != null
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Không thể kết nối luồng phát. Nhấn cập nhật nguồn để lấy link mới.",
                )
            }
        }
    }

    fun connect() {
        registerNetworkCallback()
        if (controllerFuture != null) return
        val sessionToken = SessionToken(
            context,
            ComponentName(context, RadioPlaybackService::class.java),
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    syncFromController(controller)
                    pendingSleepTimerMinutes?.let { minutes ->
                        pendingSleepTimerMinutes = null
                        sendSleepTimerCommand(controller, minutes)
                    }
                    pendingStart?.let { (station, url, usingFallback) ->
                        pendingStart = null
                        playResolvedUrl(station, url, usingFallback)
                    }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun playStationDirectly(station: RadioStationEntity) {
        val primaryUrl = listOf(station.streamUrl, station.fallbackStreamUrl)
            .firstOrNull { it.isNotBlank() }
            ?: station.backupUrls.split(',').map { it.trim() }.firstOrNull { it.isNotBlank() }
            ?: run {
                failCurrentPlayback("Đài ${station.name} chưa có link phát hợp lệ.")
                return
            }
        val usingFallback = primaryUrl != station.streamUrl
        playResolvedUrl(station, primaryUrl, usingFallback = usingFallback)
    }

    fun playResolvedUrl(
        station: RadioStationEntity,
        resolvedUrl: String,
        usingFallback: Boolean = false,
        isAutoRefreshRetry: Boolean = false,
    ) {
        val current = mediaController
        userStopped = false
        autoReconnectOnNetworkReturn = false
        mainHandler.removeCallbacks(reconnectRunnable)
        activeStation = station
        activeStreamUrl = resolvedUrl
        if (!isAutoRefreshRetry) {
            refreshedFromOfficialOnce = false
        }
        remainingMirrors.clear()
        buildMirrorQueue(station, excludeUrl = resolvedUrl).forEach { remainingMirrors.addLast(it) }

        _playbackState.update {
            it.copy(
                currentStationId = station.id,
                isBuffering = true,
                errorMessage = null,
                usingFallback = usingFallback,
            )
        }
        if (current == null) {
            pendingStart = Triple(station, resolvedUrl, usingFallback)
            connect()
            return
        }
        startMediaItem(station, resolvedUrl)
    }

    fun getActiveStreamUrl(): String? = activeStreamUrl

    fun isCurrentlyActive(stationId: String): Boolean {
        val state = _playbackState.value
        return state.currentStationId == stationId && (state.isPlaying || state.isBuffering)
    }

    fun setSleepTimer(minutes: Int?) {
        val safeMinutes = (minutes ?: 0).coerceAtLeast(0)
        val controller = mediaController
        if (controller == null) {
            pendingSleepTimerMinutes = safeMinutes
            connect()
            return
        }
        sendSleepTimerCommand(controller, safeMinutes)
    }

    private fun sendSleepTimerCommand(controller: MediaController, minutes: Int) {
        val args = Bundle().apply {
            putInt(RadioPlaybackService.EXTRA_MINUTES, minutes)
        }
        controller.sendCustomCommand(
            SessionCommand(RadioPlaybackService.ACTION_SET_SLEEP_TIMER, Bundle.EMPTY),
            args,
        )
    }

    fun failCurrentPlayback(message: String) {
        mainHandler.removeCallbacks(reconnectRunnable)
        mediaController?.stop()
        mediaController?.clearMediaItems()
        _playbackState.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = message,
            )
        }
    }

    fun pause() {
        userStopped = true
        autoReconnectOnNetworkReturn = false
        mainHandler.removeCallbacks(reconnectRunnable)
        // Stop & clear live stream so MediaCodec decoder is cleanly released instead of idling.
        mediaController?.stop()
        mediaController?.clearMediaItems()
        _playbackState.update { it.copy(isPlaying = false, isBuffering = false) }
    }

    fun stop() {
        userStopped = true
        autoReconnectOnNetworkReturn = false
        mainHandler.removeCallbacks(reconnectRunnable)
        mediaController?.stop()
        mediaController?.clearMediaItems()
        _playbackState.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = null,
            )
        }
    }

    fun release() {
        mainHandler.removeCallbacks(reconnectRunnable)
        unregisterNetworkCallback()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    private fun registerNetworkCallback() {
        if (networkCallbackRegistered) return
        val cm = connectivityManager ?: return
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, networkCallback)
            networkCallbackRegistered = true
        }
    }

    private fun unregisterNetworkCallback() {
        if (!networkCallbackRegistered) return
        val cm = connectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(networkCallback) }
        networkCallbackRegistered = false
    }

    private fun buildMirrorQueue(station: RadioStationEntity, excludeUrl: String): List<String> {
        return buildList {
            if (station.streamUrl.isNotBlank()) add(station.streamUrl)
            if (station.fallbackStreamUrl.isNotBlank()) add(station.fallbackStreamUrl)
            station.backupUrls
                .split(',')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .forEach { add(it) }
        }.distinct().filter { it != excludeUrl }
    }

    private fun startMediaItem(station: RadioStationEntity, url: String) {
        val controller = mediaController ?: return
        activeStreamUrl = url
        val metadata = MediaMetadata.Builder()
            .setTitle(station.name)
            .setArtist("${station.broadcaster} • ${station.languageLabel}")
            .setSubtitle(station.officialDomain)
            .build()

        val itemBuilder = MediaItem.Builder()
            .setMediaId(station.id)
            .setUri(Uri.parse(url))
            .setMediaMetadata(metadata)

        if (url.contains(".m3u8", ignoreCase = true)) {
            itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }

        controller.setMediaItem(itemBuilder.build())
        controller.prepare()
        controller.play()
    }

    private fun syncFromController(controller: MediaController) {
        val playingMediaId = controller.currentMediaItem?.mediaId
        if (playingMediaId != null) {
            userStopped = !controller.playWhenReady
            _playbackState.update {
                it.copy(
                    currentStationId = playingMediaId,
                    isPlaying = controller.isPlaying,
                    isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                )
            }
        }
    }
}
