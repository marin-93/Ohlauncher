package app.olauncher.helper

import android.content.Context
import app.olauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

data class Weather(val temperature: Float, val code: Int)

data class WeatherPlace(val name: String, val region: String, val latitude: String, val longitude: String)

private const val FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
private const val PLACES_URL = "https://geocoding-api.open-meteo.com/v1/search"
private const val METEOSWISS_MODEL = "meteoswiss_icon_seamless"
private const val TIMEOUT_MS = 10_000

/** Current weather from Open-Meteo: MeteoSwiss's model in and around Switzerland, the best local one elsewhere. */
suspend fun fetchWeather(latitude: String, longitude: String): Weather? = withContext(Dispatchers.IO) {
    val swiss = if (isAroundSwitzerland(latitude, longitude)) fetchWeather(latitude, longitude, METEOSWISS_MODEL) else null
    swiss ?: fetchWeather(latitude, longitude, null)
}

private fun fetchWeather(latitude: String, longitude: String, model: String?): Weather? {
    val url = "$FORECAST_URL?latitude=$latitude&longitude=$longitude&current=temperature_2m,weather_code" +
            if (model != null) "&models=$model" else ""
    return httpGet(url)?.let { parseWeather(it) }
}

fun parseWeather(json: String): Weather? {
    return try {
        val current = JSONObject(json).getJSONObject("current")
        val temperature = current.optDouble("temperature_2m")
        if (temperature.isNaN()) null
        else Weather(temperature.toFloat(), current.optInt("weather_code", -1))
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

fun isAroundSwitzerland(latitude: String, longitude: String): Boolean {
    val lat = latitude.toDoubleOrNull() ?: return false
    val lon = longitude.toDoubleOrNull() ?: return false
    return lat in 45.5..48.2 && lon in 5.5..11.0
}

/** Places matching a name or postcode. Null means the search itself failed, e.g. without a connection. */
suspend fun searchWeatherPlaces(name: String): List<WeatherPlace>? = withContext(Dispatchers.IO) {
    val query = URLEncoder.encode(name.trim(), "UTF-8")
    val language = Locale.getDefault().language
    httpGet("$PLACES_URL?name=$query&count=6&language=$language&format=json")?.let { parsePlaces(it) }
}

fun parsePlaces(json: String): List<WeatherPlace>? {
    return try {
        // The API leaves "results" out when nothing matches
        val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
        (0 until results.length()).map { index ->
            val place = results.getJSONObject(index)
            WeatherPlace(
                name = place.getString("name"),
                region = listOf(place.optString("admin1"), place.optString("country"))
                    .filter { it.isNotBlank() }
                    .joinToString(", "),
                // About 1 km precise, which is plenty for the weather
                latitude = String.format(Locale.ROOT, "%.2f", place.getDouble("latitude")),
                longitude = String.format(Locale.ROOT, "%.2f", place.getDouble("longitude")),
            )
        }
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

private fun httpGet(url: String): String? {
    var connection: HttpURLConnection? = null
    return try {
        connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        if (connection.responseCode != HttpURLConnection.HTTP_OK) null
        else connection.inputStream.bufferedReader().use { it.readText() }
    } catch (e: Exception) {
        e.printStackTrace()
        null
    } finally {
        connection?.disconnect()
    }
}

/** For example "12° bewölkt". */
fun Context.formatWeather(temperature: Float, code: Int): String {
    val description = weatherDescription(code)?.let { " " + getString(it) }.orEmpty()
    return "${temperature.roundToInt()}°$description"
}

// WMO weather codes as used by Open-Meteo
private fun weatherDescription(code: Int): Int? = when (code) {
    0 -> R.string.weather_clear
    1 -> R.string.weather_mainly_clear
    2 -> R.string.weather_partly_cloudy
    3 -> R.string.weather_overcast
    45, 48 -> R.string.weather_fog
    51, 53, 55 -> R.string.weather_drizzle
    56, 57, 66, 67 -> R.string.weather_freezing_rain
    61, 63, 65 -> R.string.weather_rain
    71, 73, 75, 77 -> R.string.weather_snow
    80, 81, 82 -> R.string.weather_showers
    85, 86 -> R.string.weather_snow_showers
    95, 96, 99 -> R.string.weather_thunderstorm
    else -> null
}
