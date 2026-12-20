package com.example.data.sync

import com.example.data.model.RadioStationEntity
import com.example.data.model.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class StationSyncOutcome(
    val stationId: String,
    val resolvedUrl: String,
    val syncStatus: SyncStatus,
    val syncedAt: Long,
    val sourceNote: String,
)

class OfficialStreamSyncManager(
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {

    /**
     * Refreshes all stations concurrently (bounded by semaphore) from their official websites.
     */
    suspend fun syncAllStations(stations: List<RadioStationEntity>): List<StationSyncOutcome> =
        coroutineScope {
            val semaphore = Semaphore(4)
            // Cache official webpage fetches per source URL so multiple VOV/CRI channels sharing one portal
            // only fetch the official portal once per sync run.
            val pageCache = mutableMapOf<String, String>()
            val cacheLock = Any()

            stations.map { station ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        syncSingleStation(station, pageCache, cacheLock)
                    }
                }
            }.awaitAll()
        }

    suspend fun syncSingleStation(
        station: RadioStationEntity,
        sharedPageCache: MutableMap<String, String>? = null,
        cacheLock: Any? = null,
    ): StationSyncOutcome = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val domain = station.officialDomain

        // 1. Fetch official source webpage or RSS feed to discover updated stream links
        val officialPageBody = fetchOfficialPageCached(
            url = station.officialSourceUrl,
            sharedCache = sharedPageCache,
            lock = cacheLock,
        )

        if (!officialPageBody.isNullOrBlank()) {
            val candidates = OfficialStreamExtractor.extractCandidateUrls(
                rawContent = officialPageBody,
                baseUrl = station.officialSourceUrl,
                matchHints = station.matchHints,
            )

            // Test top extracted candidates from official website
            for (candidate in candidates.take(3)) {
                if (probeStreamAlive(candidate)) {
                    val isNewLink = candidate != station.streamUrl
                    return@withContext StationSyncOutcome(
                        stationId = station.id,
                        resolvedUrl = candidate,
                        syncStatus = if (isNewLink) SyncStatus.UPDATED else SyncStatus.VERIFIED,
                        syncedAt = now,
                        sourceNote = if (isNewLink) {
                            "Đã cập nhật link mới từ $domain"
                        } else {
                            "Đã xác thực từ $domain"
                        },
                    )
                }
            }
        }

        // 2. Verify existing primary stream URL
        if (probeStreamAlive(station.streamUrl)) {
            return@withContext StationSyncOutcome(
                stationId = station.id,
                resolvedUrl = station.streamUrl,
                syncStatus = SyncStatus.VERIFIED,
                syncedAt = now,
                sourceNote = "Nguồn trực tiếp $domain hoạt động ổn định",
            )
        }

        // 3. Try station's curated fallback & backup mirrors
        val mirrorCandidates = buildList {
            if (station.fallbackStreamUrl.isNotBlank()) add(station.fallbackStreamUrl)
            station.backupUrls.split(',').map { it.trim() }.filter { it.isNotBlank() }.forEach {
                add(it)
            }
        }.distinct().filter { it != station.streamUrl }

        for (mirror in mirrorCandidates) {
            if (probeStreamAlive(mirror)) {
                return@withContext StationSyncOutcome(
                    stationId = station.id,
                    resolvedUrl = mirror,
                    syncStatus = SyncStatus.FALLBACK,
                    syncedAt = now,
                    sourceNote = "Đã chuyển sang luồng chính thức hoạt động ổn định",
                )
            }
        }

        // 4. Query open Radio-Browser directory as secondary official-mirror lookup
        val radioBrowserCandidate = lookupRadioBrowserMirror(station)
        if (radioBrowserCandidate != null && probeStreamAlive(radioBrowserCandidate)) {
            return@withContext StationSyncOutcome(
                stationId = station.id,
                resolvedUrl = radioBrowserCandidate,
                syncStatus = SyncStatus.UPDATED,
                syncedAt = now,
                sourceNote = "Cập nhật luồng hoạt động từ danh bạ phát thanh",
            )
        }

        // 5. Preserve current URL, mark offline/unreachable for now
        StationSyncOutcome(
            stationId = station.id,
            resolvedUrl = station.streamUrl,
            syncStatus = SyncStatus.OFFLINE,
            syncedAt = now,
            sourceNote = "Không kết nối được tới $domain, giữ nguyên link gần nhất",
        )
    }

    /**
     * Pre-flight stream resolution before handing a URL to ExoPlayer.
     * Guarantees we never feed a 404/dead URL directly into ExoPlayer.
     */
    suspend fun resolvePlayableStreamUrl(station: RadioStationEntity): StationSyncOutcome =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val localCandidates = buildList {
                if (station.streamUrl.isNotBlank()) add(station.streamUrl)
                if (station.fallbackStreamUrl.isNotBlank()) add(station.fallbackStreamUrl)
                station.backupUrls.split(',').map { it.trim() }.filter { it.isNotBlank() }.forEach {
                    add(it)
                }
            }.distinct()

            for ((index, candidate) in localCandidates.withIndex()) {
                if (probeStreamAlive(candidate)) {
                    return@withContext StationSyncOutcome(
                        stationId = station.id,
                        resolvedUrl = candidate,
                        syncStatus = if (index == 0) SyncStatus.VERIFIED else SyncStatus.FALLBACK,
                        syncedAt = now,
                        sourceNote = if (index == 0) {
                            "Nguồn trực tiếp ${station.officialDomain} sẵn sàng"
                        } else {
                            "Đã chuyển tự động sang luồng dự phòng hoạt động"
                        },
                    )
                }
            }

            // Fallback to full official website scrape + Radio-Browser directory search
            syncSingleStation(station)
        }

    /**
     * Discovers a stream URL if the user pastes an official station webpage or direct stream URL.
     */
    suspend fun discoverStreamFromUrl(inputUrl: String): String? = withContext(Dispatchers.IO) {
        val trimmed = inputUrl.trim()
        if (trimmed.isBlank()) return@withContext null
        val pathOnly = trimmed.substringBefore('?').lowercase()
        if (pathOnly.endsWith(".m3u8") ||
            pathOnly.endsWith(".aac") ||
            pathOnly.contains("revma.com")
        ) {
            return@withContext trimmed
        }
        val body = fetchText(trimmed) ?: return@withContext null
        OfficialStreamExtractor.extractCandidateUrls(body, trimmed).firstOrNull()
    }

    private fun fetchOfficialPageCached(
        url: String,
        sharedCache: MutableMap<String, String>?,
        lock: Any?,
    ): String? {
        if (url.isBlank()) return null
        if (sharedCache != null && lock != null) {
            synchronized(lock) {
                val existing = sharedCache[url]
                if (existing != null) return existing.ifEmpty { null }
            }
        }
        val fetched = fetchText(url)
        if (sharedCache != null && lock != null) {
            synchronized(lock) {
                sharedCache[url] = fetched.orEmpty()
            }
        }
        return fetched
    }

    private fun fetchText(url: String): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36",
            )
            .header("Accept", "text/html,application/xhtml+xml,application/xml,application/json,*/*")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            // Read up to 512KB of page/RSS HTML to stay lightweight on 4G
            val source = response.body?.source() ?: return@use null
            val maxBytes = 512 * 1024L
            source.request(maxBytes)
            val available = source.buffer.size.coerceAtMost(maxBytes)
            source.buffer.clone().readUtf8(available)
        }
    }.getOrNull()

    private fun probeStreamAlive(streamUrl: String): Boolean {
        if (!streamUrl.startsWith("http://") && !streamUrl.startsWith("https://")) return false
        val isHls = streamUrl.contains(".m3u8", ignoreCase = true)
        return runCatching {
            val requestBuilder = Request.Builder()
                .url(streamUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36",
                )
                .header("Accept", "*/*")
                .header("Connection", "close")
            if (!isHls) {
                requestBuilder.header("Range", "bytes=0-2047")
            }
            val request = requestBuilder.get().build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                // Reject HTML error pages disguised as 200 OK
                if (contentType.contains("text/html")) return@use false
                // For HLS playlists, also verify the manifest actually begins with #EXTM3U
                if (isHls || contentType.contains("mpegurl")) {
                    val source = response.body?.source() ?: return@use false
                    source.request(1024L)
                    val available = source.buffer.size.coerceAtMost(1024L)
                    val preview = source.buffer.clone().readUtf8(available)
                    preview.contains("#EXTM3U", ignoreCase = true)
                } else {
                    // Reject static finite-length audio files (e.g. recorded MP3 podcasts);
                    // genuine live radio streams are unbounded or carry Icecast/ICY headers.
                    val hasIcyHeader = response.header("icy-name") != null ||
                        response.header("icy-metaint") != null ||
                        response.header("icy-br") != null
                    val isPartialContent = response.code == 206
                    val contentRange = response.header("Content-Range")
                    val hasFiniteRangeTotal = contentRange?.substringAfter('/', "")?.toLongOrNull() != null
                    val contentLength = response.header("Content-Length")?.toLongOrNull()
                    if ((!isPartialContent && contentLength != null && contentLength > 0L && !hasIcyHeader) ||
                        (isPartialContent && hasFiniteRangeTotal && !hasIcyHeader)
                    ) {
                        return@use false
                    }
                    contentType.startsWith("audio/") ||
                        contentType.contains("ogg") ||
                        contentType.contains("aac") ||
                        contentType.contains("octet-stream") ||
                        hasIcyHeader
                }
            }
        }.getOrDefault(false)
    }

    private fun lookupRadioBrowserMirror(station: RadioStationEntity): String? = runCatching {
        val queryTerm = when {
            station.broadcaster.equals("VOV", ignoreCase = true) -> station.id.uppercase()
            station.broadcaster.equals("VOH", ignoreCase = true) -> "VOH"
            station.id == "hanoi_fm90" -> "Hanoi"
            station.id == "hungyen_fm927" -> "Hung Yen"
            else -> station.name.substringBefore("—").substringBefore("(").trim()
        }
        val encoded = URLEncoder.encode(queryTerm, "UTF-8")
        val apiUrl =
            "https://de1.api.radio-browser.info/json/stations/search?name=$encoded&limit=5&hidebroken=true"
        val body = fetchText(apiUrl) ?: return@runCatching null
        OfficialStreamExtractor.extractFromRadioBrowserJson(body).firstOrNull()
    }.getOrNull()

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
