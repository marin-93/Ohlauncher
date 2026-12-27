package app.olauncher.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

class HomeLinesTest {
    private val zurich = TimeZone.getTimeZone("Europe/Zurich")
    private val saoPaulo = TimeZone.getTimeZone("America/Sao_Paulo")
    private val now = 1_798_405_320_000L

    @Test
    fun `the second clock only shows where the time differs`() {
        assertTrue(hasOtherTime("Europe/Zurich", now, saoPaulo))
        assertFalse(hasOtherTime("Europe/Zurich", now, zurich))
        assertFalse(hasOtherTime("Europe/Rome", now, zurich))
        assertFalse(hasOtherTime("", now, saoPaulo))
    }

    @Test
    fun `place names can't break the clock pattern`() {
        assertEquals("'Bern' HH:mm", secondClockFormat("Bern", "HH:mm"))
        assertEquals("'L''Aquila' HH:mm", secondClockFormat("L'Aquila", "HH:mm"))
    }

    @Test
    fun `tomorrow follows the calendar, not 24 hours`() {
        val zone = ZoneId.of("Europe/Zurich")
        val today = LocalDate.of(2026, 12, 27)
        fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0).atZone(zone).toInstant().toEpochMilli()
        assertFalse(isTomorrow(at(27, 23), today, zone))
        assertTrue(isTomorrow(at(28, 0), today, zone))
        assertTrue(isTomorrow(at(28, 23), today, zone))
        assertFalse(isTomorrow(at(29, 0), today, zone))
    }
}
