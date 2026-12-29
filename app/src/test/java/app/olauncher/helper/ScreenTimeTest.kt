package app.olauncher.helper

import android.app.usage.UsageEvents.Event
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenTimeTest {
    private val midnight = 1_798_498_800_000L
    private fun at(hour: Int, minute: Int = 0) = midnight + (hour * 60 + minute) * 60_000L

    private fun counter(counted: ScreenTime? = null, day: Long = midnight) = ScreenTimeCounter(day, counted, "launcher")
    private fun ScreenTimeCounter.minutesAt(time: Long) = (totalAt(time) / 60_000L).toInt()
    private fun ScreenTimeCounter.system(type: Int, time: Long) = add(type, time, "android", null)

    private fun ScreenTimeCounter.open(time: Long, app: String, page: String = "Main") =
        add(Event.ACTIVITY_RESUMED, time, app, page)

    private fun ScreenTimeCounter.close(time: Long, app: String, page: String = "Main") =
        add(Event.ACTIVITY_PAUSED, time, app, page)

    /** From the launcher to an app and back, as Android logs it. */
    private fun ScreenTimeCounter.use(app: String, from: Long, to: Long) {
        close(from, "launcher")
        open(from, app)
        close(to, app)
        open(to, "launcher")
    }

    @Test
    fun `apps count, the launcher doesn't`() {
        val counter = counter()
        counter.use("mail", at(7), at(7, 10))
        counter.use("maps", at(7, 30), at(7, 35))
        assertEquals(15, counter.minutesAt(at(8)))
    }

    @Test
    fun `work apps count, although they aren't in the log`() {
        val counter = counter()
        counter.close(at(9), "launcher")
        counter.open(at(9, 20), "launcher")
        assertEquals(20, counter.minutesAt(at(10)))
        // Also after the screen was off for a while and the phone was locked
        counter.close(at(10), "launcher")
        counter.system(Event.SCREEN_NON_INTERACTIVE, at(10, 5))
        counter.system(Event.KEYGUARD_SHOWN, at(10, 6))
        counter.system(Event.SCREEN_INTERACTIVE, at(11))
        counter.system(Event.KEYGUARD_HIDDEN, at(11, 1))
        counter.open(at(11, 11), "launcher")
        assertEquals(35, counter.minutesAt(at(12)))
    }

    @Test
    fun `the lock screen doesn't count, but an app on top of it does`() {
        val counter = counter()
        counter.close(at(7), "launcher")
        counter.system(Event.SCREEN_NON_INTERACTIVE, at(7))
        counter.system(Event.KEYGUARD_SHOWN, at(7))
        counter.system(Event.SCREEN_INTERACTIVE, at(8))
        assertEquals(0, counter.minutesAt(at(8, 5)))
        counter.open(at(8, 10), "camera")
        counter.close(at(8, 14), "camera")
        counter.system(Event.SCREEN_NON_INTERACTIVE, at(8, 20))
        assertEquals(4, counter.minutesAt(at(9)))
    }

    @Test
    fun `the time goes on from what was counted, even if the log starts over`() {
        val morning = counter()
        morning.use("mail", at(7), at(7, 40))
        // Android has nothing left from before eight
        val later = counter(morning.counted())
        assertEquals(at(7, 40), later.from)
        assertEquals(40, later.minutesAt(at(8)))
        later.use("maps", at(8, 5), at(8, 15))
        assertEquals(50, later.minutesAt(at(9)))
    }

    @Test
    fun `reading the same moment twice counts once`() {
        val first = counter()
        first.use("mail", at(7), at(7, 10))
        first.close(at(7, 10), "launcher")
        first.open(at(7, 10), "maps")
        assertEquals(12, first.minutesAt(at(7, 12)))
        val second = counter(first.counted())
        second.close(at(7, 10), "mail")
        second.open(at(7, 10), "launcher")
        second.use("maps", at(7, 10), at(7, 20))
        assertEquals(20, second.minutesAt(at(8)))
    }

    @Test
    fun `an app closed just now counts before Android has logged it`() {
        val first = counter()
        first.close(at(7), "launcher")
        first.open(at(7), "mail")
        assertEquals(5, first.minutesAt(at(7, 5)))
        val second = counter(first.counted())
        second.use("mail", at(7), at(7, 5))
        assertEquals(5, second.minutesAt(at(9)))
    }

    @Test
    fun `only the part after midnight counts`() {
        val yesterday = ScreenTime(midnight - 86_400_000L, at(-1), 5_000_000L)
        val counter = counter(yesterday)
        assertEquals(at(-1), counter.from)
        assertEquals(0, counter.minutesAt(at(8)))
        counter.use("mail", at(-1, 30), at(0, 20))
        assertEquals(20, counter.minutesAt(at(8)))
    }

    @Test
    fun `another time zone means counting its day from the start`() {
        val counted = ScreenTime(midnight, at(10), 3_600_000L)
        // West: the day starts later, east: earlier
        assertEquals(at(4) - 86_400_000L, counter(counted, day = at(4)).from)
        assertEquals(at(-4) - 86_400_000L, counter(counted, day = at(-4)).from)
        assertEquals(0, counter(counted, day = at(4)).minutesAt(at(11)))
    }

    @Test
    fun `two apps at once and two pages of one app count once`() {
        val counter = counter()
        counter.close(at(7), "launcher")
        counter.open(at(7), "mail")
        counter.open(at(7, 5), "maps")
        counter.close(at(7, 10), "mail")
        counter.close(at(7, 20), "maps")
        counter.open(at(7, 20), "launcher")
        counter.close(at(8), "launcher")
        counter.open(at(8), "browser", "Tab")
        counter.close(at(8, 1), "browser", "Tab")
        counter.open(at(8, 1), "browser", "Tab")
        // The first page is stopped after the second has opened
        counter.add(Event.ACTIVITY_STOPPED, at(8, 1) + 500, "browser", "Tab")
        counter.close(at(8, 10), "browser", "Tab")
        counter.open(at(8, 10), "launcher")
        assertEquals(30, counter.minutesAt(at(9)))
    }

    @Test
    fun `apps without an end stop with the screen, the launcher or a restart`() {
        val counter = counter()
        counter.open(at(7), "mail")
        counter.system(Event.SCREEN_NON_INTERACTIVE, at(7, 10))
        counter.open(at(8), "mail")
        counter.open(at(8, 10), "launcher")
        counter.open(at(9), "mail")
        counter.system(Event.DEVICE_STARTUP, at(9, 30))
        assertEquals(20, counter.minutesAt(at(10)))
    }
}
