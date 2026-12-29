package app.olauncher.helper

import android.app.usage.UsageEvents
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ONE_DAY = 24 * 60 * 60_000L

// Hidden constants of [Event], for apps that stay open while Android starts a new file for its log
private const val END_OF_DAY = 3
private const val CONTINUE_PREVIOUS_DAY = 4

/**
 * What has been counted for the day that starts at [day]. At [until] no app was open, so only
 * what happened after it still has to be counted.
 */
data class ScreenTime(val day: Long, val until: Long, val total: Long)

/**
 * Adds up the time in which at least one app was open. The launcher itself doesn't count.
 * Continues from [counted] if that is from the same day. Otherwise it starts a bit before midnight,
 * to know which app was open at that moment.
 */
class ScreenTimeCounter(private val day: Long, counted: ScreenTime?, private val ownPackage: String) {
    val from: Long = when {
        counted == null -> day - ONE_DAY
        counted.day == day || counted.until in (day - ONE_DAY)..day -> counted.until
        else -> day - ONE_DAY
    }
    private var total = if (counted?.day == day) counted.total else 0L
    private var until = from
    private val openActivities = HashSet<String>()
    private var openSince = 0L

    fun add(type: Int, time: Long, packageName: String?, className: String?) {
        when (type) {
            Event.ACTIVITY_RESUMED, CONTINUE_PREVIOUS_DAY -> {
                // On the home screen everything else is closed, even if Android didn't log it
                if (packageName == ownPackage) return closeAll(time)
                if (openActivities.isEmpty()) openSince = time
                openActivities.add("$packageName/$className")
            }

            Event.ACTIVITY_PAUSED, END_OF_DAY ->
                if (openActivities.remove("$packageName/$className") && openActivities.isEmpty()) count(time)

            Event.SCREEN_NON_INTERACTIVE, Event.DEVICE_SHUTDOWN -> closeAll(time)

            // Nobody knows when the battery ran out, so the last app doesn't count
            Event.DEVICE_STARTUP -> {
                openActivities.clear()
                until = time
            }
        }
    }

    private fun closeAll(time: Long) {
        if (openActivities.isEmpty()) {
            until = maxOf(until, time)
            return
        }
        openActivities.clear()
        count(time)
    }

    private fun count(end: Long) {
        total += timeSince(openSince, end)
        until = end
    }

    private fun timeSince(start: Long, end: Long) = (end - maxOf(start, day)).coerceAtLeast(0L)

    /** What the next count can continue from. */
    fun counted() = ScreenTime(day, until, total)

    /** Including an app whose end isn't in the log yet, because it was closed just now. */
    fun totalAt(now: Long): Long = total + if (openActivities.isEmpty()) 0L else timeSince(openSince, now)
}

/** Reads what happened since the last time. */
suspend fun countScreenTime(context: Context, day: Long, counted: ScreenTime?, now: Long): ScreenTimeCounter =
    withContext(Dispatchers.IO) {
        val counter = ScreenTimeCounter(day, counted, context.packageName)
        val usageStats = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events: UsageEvents? = usageStats.queryEvents(counter.from, now)
        val event = Event()
        while (events != null && events.getNextEvent(event))
            counter.add(event.eventType, event.timeStamp, event.packageName, event.className)
        counter
    }
