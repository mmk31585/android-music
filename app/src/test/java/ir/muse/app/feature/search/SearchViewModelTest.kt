package ir.muse.app.feature.search

import ir.muse.app.domain.model.Artist
import ir.muse.app.domain.model.SearchResults
import ir.muse.app.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchViewModelTest {

    @Test
    fun `normalizePersianQuery unifies Arabic letters digits and ZWNJ`() {
        val normalized = normalizePersianQuery("  كِتابِ\u200Cهای۱۲۳  ")
        assertEquals("کتاب های123", normalized)
    }

    @Test
    fun `computeTopMatch prefers exact artist match and falls back to track match`() {
        val artist = Artist(id = "a1", name = "محسن چاوشی")
        val track = Track(id = "t1", title = "چاوشی شبانه", artistName = "هنرمند دیگر")
        val res = SearchResults(tracks = listOf(track), artists = listOf(artist))

        val artistTop = computeTopMatch("محسن چاوشی", res)
        assertTrue(artistTop is TopMatch.ArtistMatch)
        assertEquals("a1", (artistTop as TopMatch.ArtistMatch).artist.id)

        val trackTop = computeTopMatch("چاوشی شبانه", res)
        assertNotNull(trackTop)
        assertTrue(trackTop is TopMatch.TrackMatch)
        assertEquals("t1", (trackTop as TopMatch.TrackMatch).track.id)

        assertNull(computeTopMatch("عبارت نامرتبط", res))
    }
}
