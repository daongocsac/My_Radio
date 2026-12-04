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
    fun `extractCandidateUrls parses RSS podcast enclosure mp3`() {
        val sampleRss = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <item>
                  <title>VOA Tiếng Việt</title>
                  <enclosure url="https://av.voanews.com/clips/VVI/2026/12/03/daily.mp3" type="audio/mpeg" />
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val results = OfficialStreamExtractor.extractCandidateUrls(
            rawContent = sampleRss,
            baseUrl = "https://www.voatiengviet.com/podcast/?zoneId=1677",
            matchHints = "mp3",
        )

        assertEquals(
            listOf("https://av.voanews.com/clips/VVI/2026/12/03/daily.mp3"),
            results,
        )
    }

    @Test
    fun `extractFromRadioBrowserJson filters only live working stations`() {
        val json = """
            [
              {"name":"Dead Station","url_resolved":"http://dead.example/stream.mp3","lastcheckok":0},
              {"name":"RFI","url_resolved":"http://rfivietnamien96k.ice.infomaniak.ch/rfivietnamien-96k.mp3","lastcheckok":1}
            ]
        """.trimIndent()

        val urls = OfficialStreamExtractor.extractFromRadioBrowserJson(json)
        assertEquals(
            listOf("http://rfivietnamien96k.ice.infomaniak.ch/rfivietnamien-96k.mp3"),
            urls,
        )
    }

    @Test
    fun `curated catalog covers VOV CRI BBC VOA RFI across all requested categories`() {
        val stations = CuratedStationsCatalog.initialStations()
        val broadcasters = stations.map { it.broadcaster }.toSet()
        val categories = stations.map { it.category }.toSet()

        assertTrue(broadcasters.contains("VOV"))
        assertTrue(broadcasters.contains("CRI"))
        assertTrue(broadcasters.contains("BBC"))
        assertTrue(broadcasters.contains("VOA"))
        assertTrue(broadcasters.contains("RFI"))

        assertTrue(categories.contains(StationCategory.VIETNAM_DOMESTIC))
        assertTrue(categories.contains(StationCategory.VIETNAMESE_INTL))
        assertTrue(categories.contains(StationCategory.CHINESE))
        assertTrue(categories.contains(StationCategory.ENGLISH))
        assertTrue(stations.all { it.officialSourceUrl.startsWith("https://") })
    }
}
