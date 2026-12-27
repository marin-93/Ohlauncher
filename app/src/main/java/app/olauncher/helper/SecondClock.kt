package app.olauncher.helper

import java.util.TimeZone

/** A place whose time is of interest while being elsewhere. [country] is a code like "CH". */
data class SecondClock(val name: String, val timeZone: String, val country: String)

/** The first of the places with another time than here, so that travelling from one to the other swaps them. */
fun chooseSecondClock(clocks: List<SecondClock>, now: Long, here: TimeZone): SecondClock? =
    clocks.firstOrNull { hasOtherTime(it.timeZone, now, here) }

fun hasOtherTime(timeZone: String, now: Long, here: TimeZone): Boolean =
    timeZone.isNotEmpty() && TimeZone.getTimeZone(timeZone).getOffset(now) != here.getOffset(now)

/** Pattern for a TextClock with the flag of the country in front, or the name if there is none. */
fun secondClockFormat(clock: SecondClock, timePattern: String): String {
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
