package com.example

import com.example.data.model.CuratedStationsCatalog
import com.example.data.model.StationCategory
import com.example.data.sync.OfficialStreamExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficialStreamExtractorTest {

    @Test
    fun `extractCandidateUrls prioritizes matching channel hints from portal HTML`() {
        val sampleHtml = """
            <script>
              const channels = {
                vov1: "https://media-audio.vov.vn/vov1vov5Vietnamese.sdp_aac/playlist.m3u8",
                vov2: "https://media-audio.vov.vn/vov2.sdp_aac/playlist.m3u8",
                vov3: "https://media-audio.vov.vn/vov3.sdp_aac/playlist.m3u8"
              };
            </script>
        """.trimIndent()

        val vov2Results = OfficialStreamExtractor.extractCandidateUrls(
            rawContent = sampleHtml,
            baseUrl = "https://vov.vn/radio",
            matchHints = "vov2",
        )

        assertEquals(
            "https://media-audio.vov.vn/vov2.sdp_aac/playlist.m3u8",
            vov2Results.first(),
        )
    }

    @Test
    fun `extractCandidateUrls ignores static mp3 podcast files and picks live m3u8 streams`() {
        val sampleHtml = """
            <audio src="https://hungyentv.vn/uploads/podcast-ngay-3-12.mp3"></audio>
            <script>
              const live = "https://live.hungyentv.vn/hytvlive/tv1live.m3u8";
            </script>
        """.trimIndent()

        val results = OfficialStreamExtractor.extractCandidateUrls(
            rawContent = sampleHtml,
            baseUrl = "https://hungyentv.vn/",
            matchHints = "hytv,hungyen",
        )

        assertEquals(
            listOf("https://live.hungyentv.vn/hytvlive/tv1live.m3u8"),
            results,
        )
    }

    @Test
    fun `extractFromRadioBrowserJson filters only live non-mp3 working stations`() {
        val json = """
            [
              {"name":"Dead Station","url_resolved":"http://dead.example/stream.m3u8","lastcheckok":0},
              {"name":"Static MP3","url_resolved":"http://static.example/episode.mp3","lastcheckok":1},
              {"name":"VOV1","url_resolved":"https://audio-lss.vov.vn/live/vov1.m3u8","lastcheckok":1}
            ]
        """.trimIndent()

        val urls = OfficialStreamExtractor.extractFromRadioBrowserJson(json)
        assertEquals(
            listOf("https://audio-lss.vov.vn/live/vov1.m3u8"),
            urls,
        )
    }

    @Test
    fun `curated catalog has only verified official live streams and no deprecated stations`() {
        val stations = CuratedStationsCatalog.initialStations()
        val ids = stations.map { it.id }.toSet()
        val broadcasters = stations.map { it.broadcaster }.toSet()
        val categories = stations.map { it.category }.toSet()

        assertTrue(broadcasters.contains("VOV"))
        assertTrue(broadcasters.contains("VOH"))
        assertTrue(broadcasters.contains("HN90"))
        assertTrue(broadcasters.contains("HYFM"))
        assertTrue(broadcasters.contains("CRI"))
        assertTrue(broadcasters.contains("BBC"))
        assertTrue(broadcasters.contains("RFI"))

        assertTrue(!broadcasters.contains("VOA"))
        assertTrue(stations.none { it.id.startsWith("voa") })
        assertTrue(!ids.contains("cri_nhzs"))
        assertTrue(!ids.contains("cri_vi"))
        assertTrue(!ids.contains("bbc_vi"))

        assertTrue(ids.contains("hanoi_fm90"))
        assertTrue(ids.contains("hungyen_fm927"))
        assertTrue(ids.contains("voh_fm999"))
        assertTrue(ids.contains("voh_fm956"))
        assertTrue(ids.contains("voh_am610"))
        assertTrue(ids.contains("voh_fm877"))
        assertTrue(ids.contains("haiphong_fm1022"))
        assertTrue(ids.contains("cham_radio"))
        assertTrue(ids.contains("xone_fm"))

        val chineseStations = stations.filter { it.category == StationCategory.CHINESE }
        assertEquals(14, chineseStations.size)
        val expectedChineseIds = setOf(
            "cnr_zgzs",
            "cnr_jjzs",
            "cri_news_905",
            "cri_hyhq",
            "bj_news_1006",
            "sh_news_934",
            "cnr_yyzs",
            "cnr_classic",
            "cnr_classical",
            "cnr_minle",
            "cri_oldies",
            "bj_music_974",
            "asiafm_927",
            "family977_classical",
        )
        assertEquals(expectedChineseIds, chineseStations.map { it.id }.toSet())
        assertTrue(!ids.contains("cri_easyfm"))
        assertTrue(!ids.contains("cri_hitfm"))
        assertTrue(!ids.contains("cnr_intl_pop"))
        assertTrue(!ids.contains("bcc_iradio_963"))
        assertTrue(!ids.contains("bcc_ilike_radio"))
        assertTrue(!ids.contains("taipei_classical"))

        // Verify updated primary/backup links requested by user
        val hungYen = stations.first { it.id == "hungyen_fm927" }
        assertEquals(
            "https://live.mediatech.vn/live/285f5449d7d7d2946e0bd2d54b7e60f25a4/playlist.m3u8",
            hungYen.streamUrl,
        )
        val hanoi90 = stations.first { it.id == "hanoi_fm90" }
        assertTrue(hanoi90.backupUrls.contains("http://14.162.146.90:8000/HANOI90"))

        // Verify revma.com AAC live stream recognition
        assertTrue(OfficialStreamExtractor.isLikelyLiveStreamUrl("https://stream.rcs.revma.com/ndk05tyy2tzuv"))

        // Only explicitly configured live Icecast/HTTP-audio mountpoints use .mp3 suffix
        val allowedLiveMp3Ids = setOf("rfi_vi", "sh_news_934", "family977_classical")
        assertTrue(
            stations.filter { it.id !in allowedLiveMp3Ids }.all { station ->
                !station.streamUrl.endsWith(".mp3", ignoreCase = true) &&
                    !station.fallbackStreamUrl.endsWith(".mp3", ignoreCase = true)
            },
        )

        assertTrue(categories.contains(StationCategory.VIETNAM_DOMESTIC))
        assertTrue(categories.contains(StationCategory.VIETNAMESE_INTL))
        assertTrue(categories.contains(StationCategory.CHINESE))
        assertTrue(categories.contains(StationCategory.ENGLISH))
        assertTrue(stations.all { it.officialSourceUrl.startsWith("https://") })
    }
}
