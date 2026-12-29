package ir.muse.app.feature.share

import ir.muse.app.BuildConfig
import ir.muse.app.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCardGeneratorTest {

    @Test
    fun `buildTrackShareUrl strips trailing slashes and whitespace`() {
        val url = ShareCardGenerator.buildTrackShareUrl(
            baseUrl = "  https://music.example.ir///  ",
            trackId = "track-42",
        )
        assertEquals("https://music.example.ir/track/track-42", url)
    }

    @Test
    fun `buildTrackShareUrl encodes reserved characters and spaces in track id`() {
        val url = ShareCardGenerator.buildTrackShareUrl(
            baseUrl = "https://music.example.ir/",
            trackId = " id with/slash?q=1#top ",
        )
        assertFalse(url.contains("+"))
        assertEquals(
            "https://music.example.ir/track/id%20with%2Fslash%3Fq%3D1%23top",
            url,
        )
    }

    @Test
    fun `trackShareUrl uses BuildConfig WEB_BASE_URL without trailing slash`() {
        val expectedBase = BuildConfig.WEB_BASE_URL.trim().trimEnd('/')
        assertTrue(expectedBase.startsWith("https://"))
        assertEquals(expectedBase, ShareCardGenerator.SHARE_WEB_BASE)
        assertFalse(ShareCardGenerator.SHARE_WEB_BASE.endsWith("/"))

        val track = Track(id = "trk 1", title = "Test", artistName = "Artist")
        assertEquals("$expectedBase/track/trk%201", ShareCardGenerator.trackShareUrl(track))
    }

    @Test
    fun `isRtlText counts dominant RTL vs LTR characters matching frontend`() {
        assertTrue(ShareCardGenerator.isRtlText("در شب تاریک"))
        assertFalse(ShareCardGenerator.isRtlText("Hello World"))
        assertFalse(ShareCardGenerator.isRtlText("Midnight Love عشق"))
        assertTrue(ShareCardGenerator.isRtlText("عشق بی‌پایان Love"))
        assertTrue(ShareCardGenerator.isRtlText("12345"))
    }

    @Test
    fun `computeLyricCardMetrics uses tighter vertical spacing for single-line quote`() {
        val single = ShareCardGenerator.computeLyricCardMetrics(
            lineCount = 1,
            includeWaveform = true,
            compactPadding = false,
        )
        val multi = ShareCardGenerator.computeLyricCardMetrics(
            lineCount = 3,
            includeWaveform = true,
            compactPadding = false,
        )
        assertTrue(single.innerPad < multi.innerPad)
        assertTrue(single.verticalGap < multi.verticalGap)
        assertTrue(single.waveformReserve < multi.waveformReserve)
        assertTrue(single.minHeight < multi.minHeight)
    }
}
