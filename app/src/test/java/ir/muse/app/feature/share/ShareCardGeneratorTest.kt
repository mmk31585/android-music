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
}
