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

    private val swissPlace = HomePlace("Bern", "Europe/Zurich", "CH", "46.95", "7.45")
    private val brazilPlace = HomePlace("Rio de Janeiro", "America/Sao_Paulo", "BR", "-22.91", "-43.17")
    private val places = listOf(swissPlace, brazilPlace)

    @Test
    fun `at one place the other one is shown`() {
        assertEquals(brazilPlace, chooseOtherPlace(places, "ch", now, zurich))
        assertEquals(swissPlace, chooseOtherPlace(places, "br", now, saoPaulo))
    }

    @Test
    fun `anywhere else the Swiss one is shown, whatever their order`() {
        val tokyo = TimeZone.getTimeZone("Asia/Tokyo")
        assertEquals(swissPlace, chooseOtherPlace(places, "jp", now, tokyo))
        assertEquals(swissPlace, chooseOtherPlace(places.reversed(), "jp", now, tokyo))
        assertEquals(swissPlace, chooseOtherPlace(places, "it", now, TimeZone.getTimeZone("Europe/Rome")))
        assertEquals(null, chooseOtherPlace(emptyList(), "jp", now, tokyo))
    }

    @Test
    fun `without a mobile network the time zone decides`() {
        assertEquals(brazilPlace, chooseOtherPlace(places, "", now, zurich))
        assertEquals(swissPlace, chooseOtherPlace(places, "", now, saoPaulo))
        assertEquals(swissPlace, chooseOtherPlace(places, "", now, TimeZone.getTimeZone("Asia/Tokyo")))
    }

    @Test
    fun `an event is read again when it has started or at midnight`() {
        val zone = ZoneId.of("Europe/Zurich")
        val today = LocalDate.of(2026, 12, 29)
        fun at(hour: Int, minute: Int) =
            LocalDateTime.of(2026, 12, 29, hour, minute).atZone(zone).toInstant().toEpochMilli()
        fun event(begin: Long) = NextEvent(1, "", begin, begin + 3_600_000L)
        assertEquals(at(8, 30), getEventExpiry(null, at(8, 0), today, zone))
        assertEquals(at(8, 30), getEventExpiry(event(at(14, 0)), at(8, 0), today, zone))
        assertEquals(at(8, 20), getEventExpiry(event(at(8, 5)), at(8, 0), today, zone))
        assertEquals(at(23, 0) + 3_600_000L, getEventExpiry(null, at(23, 50), today, zone))
    }

    @Test
    fun `clocks carry the flag of their country`() {
        // Drawn ones are next to the clock, not part of its text
        assertEquals("HH:mm", secondClockFormat(swissPlace, "HH:mm"))
        assertTrue(flagSymbol("CH") != 0 && flagSymbol("br") != 0 && flagSymbol("CH") != flagSymbol("BR"))
        assertEquals("'\uD83C\uDDEF\uD83C\uDDF5' HH:mm", secondClockFormat(swissPlace.copy(country = "JP"), "HH:mm"))
        assertEquals("", countryFlag(""))
        // Quotes in names can't break the pattern
        assertEquals("'L''Aquila' HH:mm", secondClockFormat(swissPlace.copy(name = "L'Aquila", country = ""), "HH:mm"))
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
