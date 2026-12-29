package app.olauncher.helper

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.CalendarContract.Instances
import android.text.format.DateFormat
import app.olauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

data class NextEvent(val id: Long, val title: String, val begin: Long, val end: Long)

// An event that has just started is still worth showing, e.g. for its address or meeting link
private const val STARTED_GRACE_MS = 15 * 60_000L
private const val MAX_AGE_MS = 30 * 60_000L

fun Context.hasCalendarPermission(): Boolean =
    checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

/** The next event today or tomorrow from the visible calendars, without all-day and declined ones. */
suspend fun getNextEvent(context: Context): NextEvent? = withContext(Dispatchers.IO) {
    if (!context.hasCalendarPermission()) return@withContext null
    val earliest = System.currentTimeMillis() - STARTED_GRACE_MS
    val uri = Instances.CONTENT_URI.buildUpon().let {
        ContentUris.appendId(it, earliest)
        ContentUris.appendId(it, endOfTomorrow())
        it.build()
    }
    try {
        context.contentResolver.query(
            uri,
            arrayOf(Instances.EVENT_ID, Instances.TITLE, Instances.BEGIN, Instances.END),
            "${Instances.VISIBLE} = 1 AND ${Instances.ALL_DAY} = 0 AND ${Instances.BEGIN} >= ? AND " +
                    "${Instances.SELF_ATTENDEE_STATUS} != ${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}",
            arrayOf(earliest.toString()),
            "${Instances.BEGIN} ASC",
        )?.use { cursor ->
            if (!cursor.moveToFirst()) null
            else NextEvent(
                id = cursor.getLong(0),
                title = cursor.getString(1)?.trim().orEmpty(),
                begin = cursor.getLong(2),
                end = cursor.getLong(3),
            )
        }
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

private fun endOfTomorrow(): Long =
    LocalDate.now().plusDays(2).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1

fun isTomorrow(time: Long, today: LocalDate, zone: ZoneId): Boolean =
    Instant.ofEpochMilli(time).atZone(zone).toLocalDate() == today.plusDays(1)

/** The event together with its line on the home screen. */
data class NextEventDisplay(val event: NextEvent, val text: String)

/**
 * Until when the line stays right as long as no calendar changes: then the event has started,
 * or "tomorrow" has become today.
 */
fun getEventExpiry(event: NextEvent?, now: Long, today: LocalDate, zone: ZoneId): Long {
    val midnight = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return minOf(midnight, now + MAX_AGE_MS, event?.let { it.begin + STARTED_GRACE_MS } ?: Long.MAX_VALUE)
}

/** For example "14:00 Zahnarzt" or "Morgen 08:30 Sitzung". */
fun Context.describeEvent(event: NextEvent): String {
    val time = DateFormat.getTimeFormat(this).format(Date(event.begin))
    val title = event.title.ifEmpty { getString(R.string.event_without_title) }
    return if (isTomorrow(event.begin, LocalDate.now(), ZoneId.systemDefault()))
        getString(R.string.event_tomorrow, time, title)
    else "$time $title"
}

fun Context.openEvent(event: NextEvent) {
    try {
        startActivity(
            Intent(Intent.ACTION_VIEW)
                .setData(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.id))
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end)
        )
    } catch (e: Exception) {
        e.printStackTrace()
        showToast(R.string.unable_to_open_app)
    }
}
