package app.olauncher.helper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTest {
    private val settings = mapOf(
        "HOME_APPS_NUM" to 10,
        "BOLD_FONT" to true,
        "TEXT_SIZE_SCALE" to 1.1f,
        "APP_USER_1" to "UserHandle{10}",
        "HIDDEN_APPS" to setOf("com.a|UserHandle{0}", "com.a|UserHandle{10}"),
        "com.b" to "Mein «Name»",
        "FIRST_OPEN_TIME" to 123L,
        "WEATHER_CODE_2" to 3,
    )

    private fun toBackup(text: String) =
        text.replace("UserHandle{0}", "@personal@").replace("UserHandle{10}", "@work@")

    @Test
    fun `settings survive the move to a phone with another work profile id`() {
        val json = Backup.encode(settings, ::toBackup)
        val restored = Backup.decode(json) { it.replace("@personal@", "UserHandle{0}").replace("@work@", "UserHandle{11}") }
        val expected = settings - "FIRST_OPEN_TIME" - "WEATHER_CODE_2" +
                ("APP_USER_1" to "UserHandle{11}") +
                ("HIDDEN_APPS" to setOf("com.a|UserHandle{0}", "com.a|UserHandle{11}"))
        assertEquals(expected, restored)
    }

    @Test
    fun `other files are rejected`() {
        assertNull(Backup.decode("") { it })
        assertNull(Backup.decode("{\"app\":\"something\"}") { it })
        assertNull(Backup.decode("{\"app\":\"ohlauncher\",\"version\":99,\"settings\":{}}") { it })
    }
}
