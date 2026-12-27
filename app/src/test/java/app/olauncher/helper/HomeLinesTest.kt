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
        assertEquals("'Bern' HH:mm", secondClockFormat(SecondClock("Bern", "Europe/Zurich", ""), "HH:mm"))
        assertEquals("'L''Aquila' HH:mm", secondClockFormat(SecondClock("L'Aquila", "Europe/Rome", ""), "HH:mm"))
    }

    @Test
    fun `the clock shows the flag of the place left behind`() {
        val clocks = listOf(
            SecondClock("Bern", "Europe/Zurich", "CH"),
            SecondClock("São Paulo", "America/Sao_Paulo", "BR"),
        )
        assertEquals("BR", chooseSecondClock(clocks, now, zurich)?.country)
        assertEquals("CH", chooseSecondClock(clocks, now, saoPaulo)?.country)
        assertEquals(null, chooseSecondClock(clocks.take(1), now, zurich))
        assertEquals("\uD83C\uDDE8\uD83C\uDDED", countryFlag("CH"))
        assertEquals("", countryFlag(""))
        assertEquals("'\uD83C\uDDE8\uD83C\uDDED' HH:mm", secondClockFormat(clocks[0], "HH:mm"))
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

    @Test
    fun `shortcuts name their app once`() {
        assertEquals("Kontakte: Direktwahl", shortcutSetupLabel("Kontakte", "Direktwahl"))
        assertEquals("Google Drive-Scan", shortcutSetupLabel("Drive", "Google Drive-Scan"))
    }

    @Test
    fun `places on the home screen never overlap with other flags`() {
        val locations = app.olauncher.data.Constants.HOME_LOCATIONS
        assertEquals(30, locations.size)
        assertTrue((11..17).none { it in locations })
    }
}
