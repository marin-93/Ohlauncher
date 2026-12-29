package app.olauncher.helper

import android.app.usage.UsageEvents
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ONE_DAY = 24 * 60 * 60_000L

/** What has been counted for the day that starts at [day], up to the return to the launcher at [until]. */
data class ScreenTime(val day: Long, val until: Long, val total: Long)

/**
 * Adds up the time in which the phone was used, but not on the lock screen or in the launcher.
 *
 * Android's log only has the apps of the personal profile. A work app shows as a gap: the screen is on and
 * unlocked, but the launcher isn't open. So that is what counts, and personal apps also on top of the lock screen.
 *
 * Continues from [counted] if that is from the same day. Otherwise it starts a bit before midnight,
 * to know what was open at that moment.
 */
class ScreenTimeCounter(private val day: Long, counted: ScreenTime?, private val ownPackage: String) {
    val from: Long = when {
        counted == null -> day - ONE_DAY
        counted.day == day || counted.until in (day - ONE_DAY)..day -> counted.until
        else -> day - ONE_DAY
    }
    private var total = if (counted?.day == day) counted.total else 0L
    private var lastTime = from
    private var counted = ScreenTime(day, from, total)

    // The state after a return to the launcher. It is also the safe guess when nothing is known yet
    private var isLauncherOpen = true
    private var isScreenOn = true
    private var isLocked = false
    private val openActivities = HashSet<String>()

    private val isUsed: Boolean
        get() = openActivities.isNotEmpty() || (isScreenOn && !isLocked && !isLauncherOpen)

    fun add(type: Int, time: Long, packageName: String?, className: String?) {
        // Nobody knows when the battery ran out before a restart, so that time doesn't count
        if (type != Event.DEVICE_STARTUP) total = totalAt(time)
        lastTime = maxOf(lastTime, time)
        when (type) {
            Event.ACTIVITY_RESUMED ->
                if (packageName == ownPackage) returnToLauncher(time)
                else {
                    isLauncherOpen = false
                    openActivities.add("$packageName/$className")
                }

            Event.ACTIVITY_PAUSED ->
                if (packageName == ownPackage) isLauncherOpen = false
                else openActivities.remove("$packageName/$className")

            Event.SCREEN_INTERACTIVE -> isScreenOn = true
            Event.SCREEN_NON_INTERACTIVE, Event.DEVICE_SHUTDOWN, Event.DEVICE_STARTUP -> {
                isScreenOn = false
                openActivities.clear()
            }

            Event.KEYGUARD_SHOWN -> isLocked = true
            Event.KEYGUARD_HIDDEN -> isLocked = false
        }
    }

    // Everything else is closed now, even if Android didn't log it. The next count can continue from here
    private fun returnToLauncher(time: Long) {
        isLauncherOpen = true
        isScreenOn = true
        isLocked = false
        openActivities.clear()
        counted = ScreenTime(day, time, total)
    }

    /** What the next count can continue from. */
    fun counted() = counted

    /** Including an app whose end isn't in the log yet, because it was closed just now. */
    fun totalAt(now: Long): Long =
        total + if (isUsed) (now - maxOf(lastTime, day)).coerceAtLeast(0L) else 0L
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
