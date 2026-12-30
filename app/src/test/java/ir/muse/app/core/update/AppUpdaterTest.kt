package ir.muse.app.core.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun `does not offer an older patch release`() {
        assertFalse(AppUpdater.isNewerVersion("v1.0.22", "1.0.25"))
    }

    @Test
    fun `offers a newer patch release`() {
        assertTrue(AppUpdater.isNewerVersion("v1.0.26", "1.0.25"))
    }

    @Test
    fun `compares numeric components rather than lexically`() {
        assertTrue(AppUpdater.isNewerVersion("v1.0.100", "1.0.25"))
    }

    @Test
    fun `matches valid Content-Range start offset`() {
        assertTrue(AppUpdater.isMatchingContentRange("bytes 1024-2047/4096", 1024L))
        assertFalse(AppUpdater.isMatchingContentRange("bytes 0-2047/4096", 1024L))
        assertFalse(AppUpdater.isMatchingContentRange(null, 1024L))
    }
}
