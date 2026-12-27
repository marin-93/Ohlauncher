package app.olauncher.data

object Constants {

    object Key {
        const val FLAG = "flag"
        const val RENAME = "rename"
    }

    object Dialog {
        const val ABOUT = "ABOUT"
        const val HIDDEN = "HIDDEN"
        const val KEYBOARD = "KEYBOARD"
        const val DIGITAL_WELLBEING = "DIGITAL_WELLBEING"
    }

    object DateTime {
        const val OFF = 0
        const val ON = 1
        const val DATE_ONLY = 2

        fun isTimeVisible(dateTimeVisibility: Int): Boolean {
            return dateTimeVisibility == ON
        }

        fun isDateVisible(dateTimeVisibility: Int): Boolean {
            return dateTimeVisibility == ON || dateTimeVisibility == DATE_ONLY
        }
    }

    object CharacterIndicator {
        const val SHOW = 102
        const val HIDE = 101
    }

    val CLOCK_APP_PACKAGES = arrayOf(
        "com.google.android.deskclock", //Google Clock
        "com.sec.android.app.clockpackage", //Samsung Clock
        "com.oneplus.deskclock", //OnePlus Clock
        "com.miui.clock", //Xiaomi Clock
    )

//    const val THEME_MODE_DARK = 0
//    const val THEME_MODE_LIGHT = 1
//    const val THEME_MODE_SYSTEM = 2

    const val FLAG_LAUNCH_APP = 100
    const val FLAG_HIDDEN_APPS = 101

    // Flags 1 to 10 set the home screen app at that position
    const val FLAG_SET_HOME_APP_1 = 1
    const val FLAG_SET_HOME_APP_LAST = 10
    const val MAX_HOME_APPS = FLAG_SET_HOME_APP_LAST

    const val FLAG_SET_SWIPE_LEFT_APP = 11
    const val FLAG_SET_SWIPE_RIGHT_APP = 12
    const val FLAG_SET_CLOCK_APP = 13
    const val FLAG_SET_CALENDAR_APP = 14
    const val FLAG_SET_SCREEN_TIME_APP = 15
    const val FLAG_SET_WEATHER_APP = 16
    const val FLAG_ADD_SHORTCUT = 17

    // A row of the home screen has room for up to three apps: "app / pair app        side app".
    // Their locations are the row (1 to 10), plus 20 on the right, plus 40 for the one next to the first
    const val SIDE_APP_OFFSET = 20
    const val PAIR_APP_OFFSET = 40
    val ROWS = 1..MAX_HOME_APPS
    val PAIR_LOCATIONS = PAIR_APP_OFFSET + 1..PAIR_APP_OFFSET + MAX_HOME_APPS

    /** All places on the home screen. They double as the flag for choosing their app. */
    val HOME_LOCATIONS: Set<Int> =
        ROWS.toSet() + ROWS.map { SIDE_APP_OFFSET + it } + PAIR_LOCATIONS

    const val REQUEST_CODE_LAUNCHER_SELECTOR = 678

    const val LONG_PRESS_DELAY_MS = 500L
    const val ONE_DAY_IN_MILLIS = 86400000L
    const val ONE_HOUR_IN_MILLIS = 3600000L
    const val ONE_MINUTE_IN_MILLIS = 60000L

    const val MIN_ANIM_REFRESH_RATE = 30f

    const val URL_GITHUB = "https://github.com/marin-93/Ohlauncher"
    const val CLOCK_PACKAGE = "com.google.android.deskclock"
    const val ACTION_SHOW_WORLD_CLOCK = "com.android.deskclock.action.SHOW_CLOCK"
    const val GOOGLE_APP_PACKAGE = "com.google.android.googlequicksearchbox"
    const val URL_GOOGLE_SEARCH = "https://www.google.com/search?q="
    const val URL_METEOSWISS = "https://www.meteoschweiz.admin.ch"
    const val METEOSWISS_PACKAGE = "ch.admin.meteoswiss"

    // Outside Switzerland: Pixel Weather or Yr, both cover the whole world
    val WORLD_WEATHER_PACKAGES = listOf("com.google.android.apps.weather", "no.nrk.yr")
    const val URL_WORLD_WEATHER = "https://www.yr.no"

    const val WEATHER_REFRESH_MINUTES = 30
    const val WEATHER_EXPIRY_HOURS = 3

    const val DIGITAL_WELLBEING_PACKAGE_NAME = "com.google.android.apps.wellbeing"
    const val DIGITAL_WELLBEING_ACTIVITY = "com.google.android.apps.wellbeing.settings.TopLevelSettingsActivity"
    const val DIGITAL_WELLBEING_SAMSUNG_PACKAGE_NAME = "com.samsung.android.forest"
    const val DIGITAL_WELLBEING_SAMSUNG_ACTIVITY = "com.samsung.android.forest.launcher.LauncherActivity"
}
