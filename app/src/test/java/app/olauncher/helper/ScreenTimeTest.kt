package app.olauncher.helper

import android.app.usage.UsageEvents.Event
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenTimeTest {
    private val own = "launcher"
    private val midnight = 1_798_498_800_000L
    private fun at(hour: Int, minute: Int = 0) = midnight + (hour * 60 + minute) * 60_000L
    private fun minutes(millis: Long) = (millis / 60_000L).toInt()

    private fun counter(counted: ScreenTime? = null, day: Long = midnight) = ScreenTimeCounter(day, counted, own)
    private fun ScreenTimeCounter.open(time: Long, app: String, page: String = "Main") = add(Event.ACTIVITY_RESUMED, time, app, page)
    private fun ScreenTimeCounter.close(time: Long, app: String, page: String = "Main") = add(Event.ACTIVITY_PAUSED, time, app, page)

    @Test
    fun `apps count, the launcher doesn't`() {
        val counter = counter()
        counter.open(at(7), "mail")
        counter.close(at(7, 10), "mail")
        counter.open(at(7, 10), own)
        counter.close(at(7, 30), own)
        counter.open(at(7, 30), "maps")
        counter.close(at(7, 35), "maps")
        assertEquals(15, minutes(counter.totalAt(at(8))))
    }

    @Test
    fun `the time goes on from what was counted, even if the log starts over`() {
        val morning = counter()
        morning.open(at(7), "mail")
        morning.close(at(7, 40), "mail")
        morning.open(at(7, 40), own)
        // Android has nothing left from before eight
        val later = counter(morning.counted())
        assertEquals(at(7, 40), later.from)
        assertEquals(40, minutes(later.totalAt(at(8))))
        later.open(at(8, 5), "maps")
        later.close(at(8, 15), "maps")
        assertEquals(50, minutes(later.totalAt(at(9))))
    }

    @Test
    fun `reading the same moment twice counts once`() {
        val first = counter()
        first.open(at(7), "mail")
        first.close(at(7, 10), "mail")
        first.open(at(7, 10), "maps")
        assertEquals(12, minutes(first.totalAt(at(7, 12))))
        val second = counter(first.counted())
        second.close(at(7, 10), "mail")
        second.open(at(7, 10), "maps")
        second.close(at(7, 20), "maps")
        assertEquals(20, minutes(second.totalAt(at(8))))
    }

    @Test
    fun `an app closed just now counts before Android has logged it`() {
        val first = counter()
        first.open(at(7), "mail")
        assertEquals(5, minutes(first.totalAt(at(7, 5))))
        val second = counter(first.counted())
        second.open(at(7), "mail")
        second.close(at(7, 5), "mail")
        assertEquals(5, minutes(second.totalAt(at(9))))
    }

    @Test
    fun `only the part after midnight counts`() {
        val yesterday = ScreenTime(midnight - 86_400_000L, at(-1), 5_000_000L)
        val counter = counter(yesterday)
        assertEquals(at(-1), counter.from)
        counter.open(at(-1, 30), "mail")
        counter.close(at(0, 20), "mail")
        assertEquals(20, minutes(counter.totalAt(at(8))))
    }

    @Test
    fun `a new day starts at zero`() {
        val yesterday = ScreenTime(midnight - 86_400_000L, at(-2), 5_000_000L)
        assertEquals(0, minutes(counter(yesterday).totalAt(at(8))))
    }

    @Test
    fun `another time zone means counting its day from the start`() {
        val counted = ScreenTime(midnight, at(10), 3_600_000L)
        // West: the day starts later, east: earlier
        assertEquals(at(4) - 86_400_000L, counter(counted, day = at(4)).from)
        assertEquals(at(-4) - 86_400_000L, counter(counted, day = at(-4)).from)
        assertEquals(0, minutes(counter(counted, day = at(4)).totalAt(at(11))))
    }

    @Test
    fun `two apps at once and two pages of one app count once`() {
        val counter = counter()
        counter.open(at(7), "mail")
        counter.open(at(7, 5), "maps")
        counter.close(at(7, 10), "mail")
        counter.close(at(7, 20), "maps")
        counter.open(at(8), "browser", "Tab")
        counter.close(at(8, 1), "browser", "Tab")
        counter.open(at(8, 1), "browser", "Tab")
        // The first page is stopped after the second has opened
        counter.add(Event.ACTIVITY_STOPPED, at(8, 1) + 500, "browser", "Tab")
        counter.close(at(8, 10), "browser", "Tab")
        assertEquals(30, minutes(counter.totalAt(at(9))))
    }

    @Test
    fun `apps without an end stop with the screen, the home screen or a restart`() {
        val counter = counter()
        counter.open(at(7), "mail")
        counter.add(Event.SCREEN_NON_INTERACTIVE, at(7, 10), "android", null)
        counter.open(at(8), "mail")
        counter.open(at(8, 10), own)
        counter.open(at(9), "mail")
        counter.add(Event.DEVICE_STARTUP, at(9, 30), "android", null)
        assertEquals(20, minutes(counter.totalAt(at(10))))
    }
}
