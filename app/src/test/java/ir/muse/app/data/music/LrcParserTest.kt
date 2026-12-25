package ir.muse.app.data.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun `parse handles blank input`() {
        val result = LrcParser.parse("t1", "   ")
        assertEquals("t1", result.trackId)
        assertTrue(result.lines.isEmpty())
        assertFalse(result.isSynced)
    }

    @Test
    fun `parse extracts synced LRC timestamps and sorts them`() {
        val raw = """
            [00:12.50] خط دوم
            [00:05.00] خط اول
            [01:02.123] Line three
        """.trimIndent()
        val result = LrcParser.parse("t2", raw)
        assertTrue(result.isSynced)
        assertEquals(3, result.lines.size)
        assertEquals(5_000L, result.lines[0].timeMs)
        assertEquals("خط اول", result.lines[0].text)
        assertEquals(12_500L, result.lines[1].timeMs)
        assertEquals(62_123L, result.lines[2].timeMs)
    }

    @Test
    fun `parse falls back to plain lyrics when no timestamps`() {
        val raw = "سطر اول\nسطر دوم"
        val result = LrcParser.parse("t3", raw)
        assertFalse(result.isSynced)
        assertEquals(2, result.lines.size)
        assertEquals(0L, result.lines[0].timeMs)
    }

    @Test
    fun `activeLineIndex selects latest line at or before position`() {
        val lines = LrcParser.parse(
            "t4",
            "[00:02.00] a\n[00:06.00] b\n[00:10.00] c",
        ).lines
        assertEquals(0, LrcParser.activeLineIndex(lines, 500L))
        assertEquals(0, LrcParser.activeLineIndex(lines, 2_000L))
        assertEquals(1, LrcParser.activeLineIndex(lines, 7_500L))
        assertEquals(2, LrcParser.activeLineIndex(lines, 15_000L))
        assertEquals(-1, LrcParser.activeLineIndex(emptyList(), 0L))
    }
}
