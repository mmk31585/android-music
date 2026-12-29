package ir.muse.app.feature.home

import ir.muse.app.data.music.UnreadCountResponse
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeNotificationsAndGreetingTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Test
    fun `formatNotificationBadgeCount handles zero negative exact and 99 plus`() {
        assertNull(formatNotificationBadgeCount(0))
        assertNull(formatNotificationBadgeCount(-4))
        assertEquals("1", formatNotificationBadgeCount(1))
        assertEquals("9", formatNotificationBadgeCount(9))
        assertEquals("10", formatNotificationBadgeCount(10))
        assertEquals("42", formatNotificationBadgeCount(42))
        assertEquals("99", formatNotificationBadgeCount(99))
        assertEquals("99+", formatNotificationBadgeCount(100))
        assertEquals("99+", formatNotificationBadgeCount(512))
    }

    @Test
    fun `buildHomeGreeting produces warm Persian greetings for each part of day`() {
        val morning = buildHomeGreeting(hourOfDay = 8, displayName = "سارا", isGuest = false)
        assertEquals("صبح بخیر، سارا", morning.headline)
        assertTrue(morning.subtitle.isNotBlank())

        val noon = buildHomeGreeting(hourOfDay = 13, displayName = " @آرش ", isGuest = false)
        assertEquals("ظهر بخیر، آرش", noon.headline)

        val evening = buildHomeGreeting(hourOfDay = 18, displayName = "   ", isGuest = false)
        assertEquals("عصر بخیر", evening.headline)

        val night = buildHomeGreeting(hourOfDay = 23, displayName = "مریم", isGuest = false)
        assertEquals("شب بخیر، مریم", night.headline)

        val lateNightGuest = buildHomeGreeting(hourOfDay = 2, displayName = "مریم", isGuest = true)
        assertEquals("شب بخیر", lateNightGuest.headline)
        assertFalse(lateNightGuest.headline.contains("مریم"))
    }

    @Test
    fun `UnreadCountResponse deserializes camelCase and snake_case JSON`() {
        val camel = json.decodeFromString(UnreadCountResponse.serializer(), """{"unreadCount": 14}""")
        assertEquals(14, camel.unreadCount)

        val snake = json.decodeFromString(UnreadCountResponse.serializer(), """{"unread_count": 3}""")
        assertEquals(3, snake.unreadCount)
    }
}
