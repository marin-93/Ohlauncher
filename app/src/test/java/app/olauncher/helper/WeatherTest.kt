package app.olauncher.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherTest {
    @Test
    fun `current weather is read`() {
        val json = """{"latitude":46.95,"longitude":7.45,"current":{"time":"2026-12-27T21:00","temperature_2m":-1.6,"weather_code":71}}"""
        assertEquals(Weather(-1.6f, 71), parseWeather(json))
    }

    @Test
    fun `a missing weather code still leaves the temperature`() {
        assertEquals(Weather(12f, -1), parseWeather("""{"current":{"temperature_2m":12,"weather_code":null}}"""))
    }

    @Test
    fun `no data means no weather`() {
        assertNull(parseWeather("""{"current":{"temperature_2m":null}}"""))
        assertNull(parseWeather("""{"error":true,"reason":"No data is available for this location"}"""))
    }

    @Test
    fun `places are read with rounded coordinates`() {
        val json = """{"results":[{"name":"Bern","latitude":46.94809,"longitude":7.44744,"country":"Schweiz","admin1":"Bern"},
            {"name":"São Paulo","latitude":-23.5475,"longitude":-46.63611,"country":"Brasilien"}]}"""
        assertEquals(
            listOf(
                WeatherPlace("Bern", "Bern, Schweiz", "46.95", "7.45"),
                WeatherPlace("São Paulo", "Brasilien", "-23.55", "-46.64"),
            ),
            parsePlaces(json)
        )
        assertEquals(emptyList<WeatherPlace>(), parsePlaces("""{"generationtime_ms":0.5}"""))
    }

    @Test
    fun `the MeteoSwiss model is only used around Switzerland`() {
        assertTrue(isAroundSwitzerland("46.95", "7.45"))
        assertFalse(isAroundSwitzerland("-23.55", "-46.64"))
        assertFalse(isAroundSwitzerland("", ""))
    }
}
