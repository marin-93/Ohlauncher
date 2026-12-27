package app.olauncher.helper

import android.content.Context
import android.telephony.TelephonyManager
import java.util.TimeZone

/** One of the two places that matter, e.g. the old and the new home. [country] is a code like "CH". */
data class HomePlace(
    val name: String,
    val timeZone: String,
    val country: String,
    val latitude: String,
    val longitude: String,
)

/** The country the phone is in, according to its mobile network. Empty without one, e.g. in flight mode. */
fun Context.currentCountry(): String {
    val telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    return telephonyManager?.networkCountryIso.orEmpty()
}

/** Whether the phone is at this place: by country if known, otherwise by time zone. */
fun isAtPlace(place: HomePlace, country: String, now: Long, here: TimeZone): Boolean =
    if (country.isNotEmpty() && place.country.isNotEmpty()) place.country.equals(country, ignoreCase = true)
    else !hasOtherTime(place.timeZone, now, here)

/** At one of the places the time of the other one, anywhere else the times of both. */
fun chooseClocks(places: List<HomePlace>, country: String, now: Long, here: TimeZone): List<HomePlace> =
    places.filterNot { isAtPlace(it, country, now, here) }

fun hasOtherTime(timeZone: String, now: Long, here: TimeZone): Boolean =
    timeZone.isNotEmpty() && TimeZone.getTimeZone(timeZone).getOffset(now) != here.getOffset(now)

/** Pattern for a TextClock with the flag of the country in front, or the name if there is none. */
fun secondClockFormat(clock: HomePlace, timePattern: String): String {
    val label = countryFlag(clock.country).ifEmpty { clock.name }
    // Quotes keep letters in the name from being read as part of the pattern
    return "'${label.replace("'", "''")}' $timePattern"
}

/** "CH" becomes the Swiss flag: every letter has its own flag symbol, and fonts join two of them. */
fun countryFlag(country: String): String {
    val code = country.uppercase()
    if (code.length != 2 || code.any { it !in 'A'..'Z' }) return ""
    return code.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}
