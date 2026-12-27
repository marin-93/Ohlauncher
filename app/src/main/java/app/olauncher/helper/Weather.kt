package app.olauncher.helper

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.olauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

data class Weather(val temperature: Float, val code: Int, val isDay: Boolean)

/** What the home screen shows: a symbol, if the weather has one, next to the temperature. */
data class WeatherDisplay(val temperature: String, @DrawableRes val symbol: Int, val description: String)

data class Place(
    val name: String,
    val region: String,
    val latitude: String,
    val longitude: String,
    val timeZone: String,
    val country: String,
)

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
    val url = "$FORECAST_URL?latitude=$latitude&longitude=$longitude&current=temperature_2m,weather_code,is_day" +
            if (model != null) "&models=$model" else ""
    return httpGet(url)?.let { parseWeather(it) }
}

fun parseWeather(json: String): Weather? {
    return try {
        val current = JSONObject(json).getJSONObject("current")
        val temperature = current.optDouble("temperature_2m")
        if (temperature.isNaN()) null
        else Weather(temperature.toFloat(), current.optInt("weather_code", -1), current.optInt("is_day", 1) == 1)
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

/** The area where MeteoSwiss's model is the best choice. */
fun isAroundSwitzerland(latitude: String, longitude: String): Boolean =
    isWithin(latitude, longitude, 45.5..48.2, 5.5..11.0)

/** Close enough to the border, which is all that opening the MeteoSwiss app needs. */
fun isInSwitzerland(latitude: String, longitude: String): Boolean =
    isWithin(latitude, longitude, 45.8..47.85, 5.9..10.55)

private fun isWithin(
    latitude: String,
    longitude: String,
    latitudes: ClosedFloatingPointRange<Double>,
    longitudes: ClosedFloatingPointRange<Double>,
): Boolean {
    val lat = latitude.toDoubleOrNull() ?: return false
    val lon = longitude.toDoubleOrNull() ?: return false
    return lat in latitudes && lon in longitudes
}

/** Places matching a name or postcode. Null means the search itself failed, e.g. without a connection. */
suspend fun searchPlaces(name: String): List<Place>? = withContext(Dispatchers.IO) {
    val query = URLEncoder.encode(name.trim(), "UTF-8")
    val language = Locale.getDefault().language
    httpGet("$PLACES_URL?name=$query&count=6&language=$language&format=json")?.let { parsePlaces(it) }
}

fun parsePlaces(json: String): List<Place>? {
    return try {
        // The API leaves "results" out when nothing matches
        val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
        (0 until results.length()).map { index ->
            val place = results.getJSONObject(index)
            // About 1 km precise, which is plenty for the weather
            val (latitude, longitude) = roundCoordinates(place.getDouble("latitude"), place.getDouble("longitude"))
            Place(
                name = place.getString("name"),
                region = listOf(place.optString("admin1"), place.optString("country"))
                    .filter { it.isNotBlank() }
                    .joinToString(", "),
                latitude = latitude,
                longitude = longitude,
                timeZone = place.optString("timezone"),
                country = place.optString("country_code"),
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

fun Context.describeWeather(weather: Weather): WeatherDisplay {
    val temperature = "${weather.temperature.roundToInt()}°"
    val description = weatherDescription(weather.code)?.let { getString(it) }
    return WeatherDisplay(
        temperature = temperature,
        symbol = weatherSymbol(weather.code, weather.isDay),
        // Read aloud instead of the symbol
        description = listOfNotNull(temperature, description).joinToString(", "),
    )
}

// WMO weather codes as used by Open-Meteo

@DrawableRes
fun weatherSymbol(code: Int, isDay: Boolean): Int = when (code) {
    0, 1 -> if (isDay) R.drawable.ic_weather_sun else R.drawable.ic_weather_moon
    2 -> if (isDay) R.drawable.ic_weather_partly_day else R.drawable.ic_weather_partly_night
    3 -> R.drawable.ic_weather_cloud
    45, 48 -> R.drawable.ic_weather_fog
    51, 53, 55 -> R.drawable.ic_weather_drizzle
    56, 57, 66, 67 -> R.drawable.ic_weather_freezing_rain
    61, 63, 65, 80, 81, 82 -> R.drawable.ic_weather_rain
    71, 73, 75, 77, 85, 86 -> R.drawable.ic_weather_snow
    95, 96, 99 -> R.drawable.ic_weather_thunderstorm
    else -> 0
}

@StringRes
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
