package app.olauncher.helper

import java.util.TimeZone

/** Pattern for a TextClock that shows the place next to its time, e.g. "Bern 21:54". */
fun secondClockFormat(place: String, timePattern: String): String {
    // Quotes keep letters in the name from being read as part of the pattern
    val quoted = place.replace("'", "''")
    return "'$quoted' $timePattern"
}

/** A second clock only helps while the other place really has another time. */
fun hasOtherTime(timeZone: String, now: Long, here: TimeZone): Boolean =
    timeZone.isNotEmpty() && TimeZone.getTimeZone(timeZone).getOffset(now) != here.getOffset(now)
