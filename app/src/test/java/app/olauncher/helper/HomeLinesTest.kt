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
        assertEquals(listOf(brazilPlace), chooseClocks(places, "ch", now, zurich))
        assertEquals(listOf(swissPlace), chooseClocks(places, "br", now, saoPaulo))
    }

    @Test
    fun `anywhere else both are shown, even in the same time zone`() {
        assertEquals(places, chooseClocks(places, "jp", now, TimeZone.getTimeZone("Asia/Tokyo")))
        assertEquals(places, chooseClocks(places, "it", now, TimeZone.getTimeZone("Europe/Rome")))
    }

    @Test
    fun `without a mobile network the time zone decides`() {
        assertEquals(listOf(brazilPlace), chooseClocks(places, "", now, zurich))
        assertEquals(listOf(swissPlace), chooseClocks(places, "", now, saoPaulo))
        assertEquals(places, chooseClocks(places, "", now, TimeZone.getTimeZone("Asia/Tokyo")))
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
    fun `a face appears at 30 minutes and changes at 60 and 120`() {
        val faces = listOf(0, 29, 30, 59, 60, 119, 120, 600).map { screenTimeSymbol(it) }
        assertEquals(0, faces[0])
        assertEquals(0, faces[1])
        assertEquals(faces[2], faces[3])
        assertEquals(faces[4], faces[5])
        assertEquals(faces[6], faces[7])
        assertEquals(4, faces.toSet().size)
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
