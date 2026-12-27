package app.olauncher.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTest {
    @Test
    fun `current weather is read`() {
        val json = """{"latitude":46.95,"longitude":7.45,"current":{"time":"2026-12-27T21:00","temperature_2m":-1.6,"weather_code":71,"is_day":0}}"""
        assertEquals(Weather(-1.6f, 71, isDay = false), parseWeather(json))
    }

    @Test
    fun `a missing weather code still leaves the temperature`() {
        assertEquals(Weather(12f, -1, isDay = true), parseWeather("""{"current":{"temperature_2m":12,"weather_code":null}}"""))
    }

    @Test
    fun `no data means no weather`() {
        assertNull(parseWeather("""{"current":{"temperature_2m":null}}"""))
        assertNull(parseWeather("""{"error":true,"reason":"No data is available for this location"}"""))
    }

    @Test
    fun `places are read with rounded coordinates`() {
        val json = """{"results":[{"name":"Bern","latitude":46.94809,"longitude":7.44744,"country":"Schweiz","admin1":"Bern","timezone":"Europe/Zurich","country_code":"CH"},
            {"name":"São Paulo","latitude":-23.5475,"longitude":-46.63611,"country":"Brasilien","timezone":"America/Sao_Paulo","country_code":"BR"}]}"""
        assertEquals(
            listOf(
                Place("Bern", "Bern, Schweiz", "46.95", "7.45", "Europe/Zurich", "CH"),
                Place("São Paulo", "Brasilien", "-23.55", "-46.64", "America/Sao_Paulo", "BR"),
            ),
            parsePlaces(json)
        )
        assertEquals(emptyList<Place>(), parsePlaces("""{"generationtime_ms":0.5}"""))
    }

    @Test
    fun `the MeteoSwiss model is only used around Switzerland`() {
        assertTrue(isAroundSwitzerland("46.95", "7.45"))
        assertFalse(isAroundSwitzerland("-23.55", "-46.64"))
        assertFalse(isAroundSwitzerland("", ""))
    }

    @Test
    fun `every described weather has a symbol`() {
        val codes = listOf(0, 1, 2, 3, 45, 48, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99)
        codes.forEach { assertTrue("Code $it", weatherSymbol(it, isDay = true) != 0) }
        assertEquals(0, weatherSymbol(-1, isDay = true))
        assertTrue(weatherSymbol(0, isDay = true) != weatherSymbol(0, isDay = false))
    }

    @Test
    fun `MeteoSwiss opens in Switzerland only`() {
        assertTrue(isInSwitzerland("46.95", "7.45"))
        assertTrue(isInSwitzerland("46.20", "6.14"))
        assertFalse(isInSwitzerland("-25.43", "-49.27"))
        assertFalse(isInSwitzerland("48.14", "11.58"))
    }
}
