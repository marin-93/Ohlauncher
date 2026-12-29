package app.olauncher.data

import android.content.Context
import android.content.SharedPreferences
import android.view.Gravity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import app.olauncher.helper.HomePlace
import app.olauncher.helper.ScreenTime
import app.olauncher.helper.Weather
import app.olauncher.helper.hasBeenHours
import app.olauncher.helper.hasBeenMinutes

class Prefs(context: Context) {
    private val PREFS_FILENAME = "app.olauncher"

    private val FIRST_OPEN = "FIRST_OPEN"
    private val FIRST_OPEN_TIME = "FIRST_OPEN_TIME"
    private val FIRST_SETTINGS_OPEN = "FIRST_SETTINGS_OPEN"
    private val FIRST_HIDE = "FIRST_HIDE"
    private val HOME_APPS_NUM = "HOME_APPS_NUM"
    private val HIDE_PAUSED_WORK_APPS = "HIDE_PAUSED_WORK_APPS"
    private val HIDE_HOME_APPS = "HIDE_HOME_APPS"
    private val SEARCH_CONTACTS = "SEARCH_CONTACTS"
    private val SHOW_SIDE_APPS = "SHOW_SIDE_APPS"
    private val SHOW_NEXT_EVENT = "SHOW_NEXT_EVENT"
    private val SECOND_CLOCK_PLACE = "SECOND_CLOCK_PLACE"
    private val SECOND_CLOCK_ZONE = "SECOND_CLOCK_ZONE"
    private val SECOND_CLOCK_COUNTRY = "SECOND_CLOCK_COUNTRY"
    private val SECOND_CLOCK_LATITUDE = "SECOND_CLOCK_LATITUDE"
    private val SECOND_CLOCK_LONGITUDE = "SECOND_CLOCK_LONGITUDE"
    private val WEATHER_PLACE = "WEATHER_PLACE"
    private val WEATHER_AT_LOCATION = "WEATHER_AT_LOCATION"
    private val WEATHER_LATITUDE = "WEATHER_LATITUDE"
    private val WEATHER_LONGITUDE = "WEATHER_LONGITUDE"
    private val WEATHER_TEMPERATURE = "WEATHER_TEMPERATURE"
    private val WEATHER_CODE = "WEATHER_CODE"
    private val WEATHER_IS_DAY = "WEATHER_IS_DAY"
    private val LOCATION_UPDATED = "LOCATION_UPDATED"
    private val LOCATION_COUNTRY = "LOCATION_COUNTRY"
    private val WEATHER_LAST_UPDATED = "WEATHER_LAST_UPDATED"
    private val WEATHER_APP_PACKAGE = "WEATHER_APP_PACKAGE"
    private val WEATHER_APP_USER = "WEATHER_APP_USER"
    private val WEATHER_APP_CLASS_NAME = "WEATHER_APP_CLASS_NAME"
    private val AUTO_SHOW_KEYBOARD = "AUTO_SHOW_KEYBOARD"
    private val KEYBOARD_MESSAGE = "KEYBOARD_MESSAGE"
    private val HOME_ALIGNMENT = "HOME_ALIGNMENT"
    private val HOME_BOTTOM_ALIGNMENT = "HOME_BOTTOM_ALIGNMENT"
    private val APP_LABEL_ALIGNMENT = "APP_LABEL_ALIGNMENT"
    private val STATUS_BAR = "STATUS_BAR"
    private val DATE_TIME_VISIBILITY = "DATE_TIME_VISIBILITY"
    private val SWIPE_LEFT_ENABLED = "SWIPE_LEFT_ENABLED"
    private val SWIPE_RIGHT_ENABLED = "SWIPE_RIGHT_ENABLED"
    private val HIDDEN_APPS = "HIDDEN_APPS"
    private val HIDDEN_APPS_UPDATED = "HIDDEN_APPS_UPDATED"
    private val APP_THEME = "APP_THEME"
    private val TEXT_SIZE_SCALE = "TEXT_SIZE_SCALE"
    private val BOLD_FONT = "BOLD_FONT"
    private val HIDE_SET_DEFAULT_LAUNCHER = "HIDE_SET_DEFAULT_LAUNCHER"
    private val SCREEN_TIME_DAY = "SCREEN_TIME_DAY"
    private val SCREEN_TIME_UNTIL = "SCREEN_TIME_UNTIL"
    private val SCREEN_TIME_TOTAL = "SCREEN_TIME_TOTAL"
    private val LAUNCHER_RESTART_TIMESTAMP = "LAUNCHER_RECREATE_TIMESTAMP"
    // Home button for recents feature disabled
    // private val HOME_BUTTON_SHOW_RECENTS = "HOME_BUTTON_SHOW_RECENTS"

    private val APP_NAME_SWIPE_LEFT = "APP_NAME_SWIPE_LEFT"
    private val APP_NAME_SWIPE_RIGHT = "APP_NAME_SWIPE_RIGHT"
    private val APP_PACKAGE_SWIPE_LEFT = "APP_PACKAGE_SWIPE_LEFT"
    private val APP_PACKAGE_SWIPE_RIGHT = "APP_PACKAGE_SWIPE_RIGHT"
    private val APP_ACTIVITY_CLASS_NAME_SWIPE_LEFT = "APP_ACTIVITY_CLASS_NAME_SWIPE_LEFT"
    private val APP_ACTIVITY_CLASS_NAME_SWIPE_RIGHT = "APP_ACTIVITY_CLASS_NAME_SWIPE_RIGHT"
    private val APP_USER_SWIPE_LEFT = "APP_USER_SWIPE_LEFT"
    private val APP_USER_SWIPE_RIGHT = "APP_USER_SWIPE_RIGHT"
    private val CLOCK_APP_PACKAGE = "CLOCK_APP_PACKAGE"
    private val CLOCK_APP_USER = "CLOCK_APP_USER"
    private val CLOCK_APP_CLASS_NAME = "CLOCK_APP_CLASS_NAME"
    private val CALENDAR_APP_PACKAGE = "CALENDAR_APP_PACKAGE"
    private val CALENDAR_APP_USER = "CALENDAR_APP_USER"
    private val CALENDAR_APP_CLASS_NAME = "CALENDAR_APP_CLASS_NAME"
    private val SCREEN_TIME_APP_PACKAGE = "SCREEN_TIME_APP_PACKAGE"
    private val SCREEN_TIME_APP_USER = "SCREEN_TIME_APP_USER"
    private val SCREEN_TIME_APP_CLASS_NAME = "SCREEN_TIME_APP_CLASS_NAME"

    private val SHORTCUT_ID_SWIPE_LEFT = "SHORTCUT_ID_SWIPE_LEFT"
    private val IS_SHORTCUT_SWIPE_LEFT = "IS_SHORTCUT_SWIPE_LEFT"
    private val SHORTCUT_ID_SWIPE_RIGHT = "SHORTCUT_ID_SWIPE_RIGHT"
    private val IS_SHORTCUT_SWIPE_RIGHT = "IS_SHORTCUT_SWIPE_RIGHT"

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_FILENAME, 0)

    /** Raw access for [app.olauncher.helper.Backup] */
    val raw: SharedPreferences get() = prefs

    var hidePausedWorkApps: Boolean
        get() = prefs.getBoolean(HIDE_PAUSED_WORK_APPS, true)
        set(value) = prefs.edit { putBoolean(HIDE_PAUSED_WORK_APPS, value) }

    var hideHomeApps: Boolean
        get() = prefs.getBoolean(HIDE_HOME_APPS, false)
        set(value) = prefs.edit { putBoolean(HIDE_HOME_APPS, value) }

    var searchContacts: Boolean
        get() = prefs.getBoolean(SEARCH_CONTACTS, false)
        set(value) = prefs.edit { putBoolean(SEARCH_CONTACTS, value) }

    var showSideApps: Boolean
        get() = prefs.getBoolean(SHOW_SIDE_APPS, true)
        set(value) = prefs.edit { putBoolean(SHOW_SIDE_APPS, value) }

    var showNextEvent: Boolean
        get() = prefs.getBoolean(SHOW_NEXT_EVENT, false)
        set(value) = prefs.edit { putBoolean(SHOW_NEXT_EVENT, value) }

    /** The place in this slot (1 or 2), or null if it is empty */
    fun getHomePlace(slot: Int): HomePlace? {
        fun read(key: String) = prefs.getString(clockKey(key, slot), "").toString()
        val name = read(SECOND_CLOCK_PLACE)
        if (name.isEmpty()) return null
        return HomePlace(
            name = name,
            timeZone = read(SECOND_CLOCK_ZONE),
            country = read(SECOND_CLOCK_COUNTRY),
            latitude = read(SECOND_CLOCK_LATITUDE),
            longitude = read(SECOND_CLOCK_LONGITUDE),
        )
    }

    fun setHomePlace(slot: Int, place: HomePlace?) = prefs.edit {
        putString(clockKey(SECOND_CLOCK_PLACE, slot), place?.name.orEmpty())
        putString(clockKey(SECOND_CLOCK_ZONE, slot), place?.timeZone.orEmpty())
        putString(clockKey(SECOND_CLOCK_COUNTRY, slot), place?.country.orEmpty())
        putString(clockKey(SECOND_CLOCK_LATITUDE, slot), place?.latitude.orEmpty())
        putString(clockKey(SECOND_CLOCK_LONGITUDE, slot), place?.longitude.orEmpty())
        putLong(weatherKey(WEATHER_LAST_UPDATED, slot), 0L)
    }

    private fun clockKey(key: String, slot: Int) = if (slot == 1) key else "${key}_$slot"

    val homePlaces: List<HomePlace> get() = listOfNotNull(getHomePlace(1), getHomePlace(2))

    // Weather is for a fixed place, for wherever the phone is, or off if neither is set
    val weatherPlace: String get() = prefs.getString(WEATHER_PLACE, "").toString()
    val weatherAtLocation: Boolean get() = prefs.getBoolean(WEATHER_AT_LOCATION, false)
    val isWeatherOn: Boolean get() = weatherAtLocation || weatherPlace.isNotEmpty()
    val weatherLatitude: String get() = prefs.getString(WEATHER_LATITUDE, "").toString()
    val weatherLongitude: String get() = prefs.getString(WEATHER_LONGITUDE, "").toString()

    fun setWeatherAtLocation() = prefs.edit {
        putString(WEATHER_PLACE, "")
        putBoolean(WEATHER_AT_LOCATION, true)
        putLong(LOCATION_UPDATED, 0L)
        putLong(WEATHER_LAST_UPDATED, 0L)
    }

    /** The last known location, for when a new one can't be found */
    fun setWeatherCoordinates(latitude: String, longitude: String) = prefs.edit {
        putString(WEATHER_LATITUDE, latitude)
        putString(WEATHER_LONGITUDE, longitude)
        putLong(WEATHER_LAST_UPDATED, 0L)
    }

    fun setWeatherPlace(place: String, latitude: String, longitude: String) = prefs.edit {
        putString(WEATHER_PLACE, place)
        putBoolean(WEATHER_AT_LOCATION, false)
        putString(WEATHER_LATITUDE, latitude)
        putString(WEATHER_LONGITUDE, longitude)
        putLong(WEATHER_LAST_UPDATED, 0L)
    }

    /** [slot] is 0 for the weather here, 1 and 2 for the two places */
    fun getWeather(slot: Int): Weather? {
        val updated = prefs.getLong(weatherKey(WEATHER_LAST_UPDATED, slot), 0L)
        // Rather nothing than the weather from this morning
        if (updated.hasBeenHours(Constants.WEATHER_EXPIRY_HOURS)) return null
        return Weather(
            temperature = prefs.getFloat(weatherKey(WEATHER_TEMPERATURE, slot), 0f),
            code = prefs.getInt(weatherKey(WEATHER_CODE, slot), -1),
            isDay = prefs.getBoolean(weatherKey(WEATHER_IS_DAY, slot), true),
        )
    }

    fun setWeather(slot: Int, weather: Weather) = prefs.edit {
        putFloat(weatherKey(WEATHER_TEMPERATURE, slot), weather.temperature)
        putInt(weatherKey(WEATHER_CODE, slot), weather.code)
        putBoolean(weatherKey(WEATHER_IS_DAY, slot), weather.isDay)
        putLong(weatherKey(WEATHER_LAST_UPDATED, slot), System.currentTimeMillis())
    }

    fun isWeatherOld(slot: Int): Boolean =
        prefs.getLong(weatherKey(WEATHER_LAST_UPDATED, slot), 0L).hasBeenMinutes(Constants.WEATHER_REFRESH_MINUTES)

    private fun weatherKey(key: String, slot: Int) = if (slot == 0) key else "${key}_$slot"

    /** When and in which country the location was last found */
    var locationUpdated: Long
        get() = prefs.getLong(LOCATION_UPDATED, 0L)
        set(value) = prefs.edit { putLong(LOCATION_UPDATED, value) }

    var locationCountry: String
        get() = prefs.getString(LOCATION_COUNTRY, "").toString()
        set(value) = prefs.edit { putString(LOCATION_COUNTRY, value) }

    var weatherAppPackage: String
        get() = prefs.getString(WEATHER_APP_PACKAGE, "").toString()
        set(value) = prefs.edit { putString(WEATHER_APP_PACKAGE, value) }

    var weatherAppUser: String
        get() = prefs.getString(WEATHER_APP_USER, "").toString()
        set(value) = prefs.edit { putString(WEATHER_APP_USER, value) }

    var weatherAppClassName: String?
        get() = prefs.getString(WEATHER_APP_CLASS_NAME, "").toString()
        set(value) = prefs.edit { putString(WEATHER_APP_CLASS_NAME, value) }

    var firstOpen: Boolean
        get() = prefs.getBoolean(FIRST_OPEN, true)
        set(value) = prefs.edit { putBoolean(FIRST_OPEN, value).apply() }

    var firstOpenTime: Long
        get() = prefs.getLong(FIRST_OPEN_TIME, 0L)
        set(value) = prefs.edit { putLong(FIRST_OPEN_TIME, value).apply() }

    var firstSettingsOpen: Boolean
        get() = prefs.getBoolean(FIRST_SETTINGS_OPEN, true)
        set(value) = prefs.edit { putBoolean(FIRST_SETTINGS_OPEN, value).apply() }

    var firstHide: Boolean
        get() = prefs.getBoolean(FIRST_HIDE, true)
        set(value) = prefs.edit { putBoolean(FIRST_HIDE, value).apply() }

    var autoShowKeyboard: Boolean
        get() = prefs.getBoolean(AUTO_SHOW_KEYBOARD, true)
        set(value) = prefs.edit { putBoolean(AUTO_SHOW_KEYBOARD, value).apply() }

    var keyboardMessageShown: Boolean
        get() = prefs.getBoolean(KEYBOARD_MESSAGE, false)
        set(value) = prefs.edit { putBoolean(KEYBOARD_MESSAGE, value).apply() }

    var homeAppsNum: Int
        get() = prefs.getInt(HOME_APPS_NUM, 4)
        set(value) = prefs.edit { putInt(HOME_APPS_NUM, value).apply() }

    var homeAlignment: Int
        get() = prefs.getInt(HOME_ALIGNMENT, Gravity.START)
        set(value) = prefs.edit { putInt(HOME_ALIGNMENT, value).apply() }

    var homeBottomAlignment: Boolean
        get() = prefs.getBoolean(HOME_BOTTOM_ALIGNMENT, false)
        set(value) = prefs.edit { putBoolean(HOME_BOTTOM_ALIGNMENT, value).apply() }

    var appLabelAlignment: Int
        get() = prefs.getInt(APP_LABEL_ALIGNMENT, Gravity.START)
        set(value) = prefs.edit { putInt(APP_LABEL_ALIGNMENT, value).apply() }

    var showStatusBar: Boolean
        get() = prefs.getBoolean(STATUS_BAR, false)
        set(value) = prefs.edit { putBoolean(STATUS_BAR, value).apply() }

    var dateTimeVisibility: Int
        get() = prefs.getInt(DATE_TIME_VISIBILITY, Constants.DateTime.ON)
        set(value) = prefs.edit { putInt(DATE_TIME_VISIBILITY, value).apply() }

    var swipeLeftEnabled: Boolean
        get() = prefs.getBoolean(SWIPE_LEFT_ENABLED, true)
        set(value) = prefs.edit { putBoolean(SWIPE_LEFT_ENABLED, value).apply() }

    var swipeRightEnabled: Boolean
        get() = prefs.getBoolean(SWIPE_RIGHT_ENABLED, true)
        set(value) = prefs.edit { putBoolean(SWIPE_RIGHT_ENABLED, value).apply() }

    var appTheme: Int
        get() = prefs.getInt(APP_THEME, AppCompatDelegate.MODE_NIGHT_YES)
        set(value) = prefs.edit { putInt(APP_THEME, value).apply() }

    var textSizeScale: Float
        get() = prefs.getFloat(TEXT_SIZE_SCALE, 1.0f)
        set(value) = prefs.edit { putFloat(TEXT_SIZE_SCALE, value).apply() }

    var boldFont: Boolean
        get() = prefs.getBoolean(BOLD_FONT, false)
        set(value) = prefs.edit { putBoolean(BOLD_FONT, value).apply() }

    var hideSetDefaultLauncher: Boolean
        get() = prefs.getBoolean(HIDE_SET_DEFAULT_LAUNCHER, false)
        set(value) = prefs.edit { putBoolean(HIDE_SET_DEFAULT_LAUNCHER, value).apply() }

    var screenTime: ScreenTime?
        get() {
            val day = prefs.getLong(SCREEN_TIME_DAY, 0L)
            if (day == 0L) return null
            return ScreenTime(day, prefs.getLong(SCREEN_TIME_UNTIL, 0L), prefs.getLong(SCREEN_TIME_TOTAL, 0L))
        }
        set(value) = prefs.edit {
            putLong(SCREEN_TIME_DAY, value?.day ?: 0L)
            putLong(SCREEN_TIME_UNTIL, value?.until ?: 0L)
            putLong(SCREEN_TIME_TOTAL, value?.total ?: 0L)
        }

    var launcherRestartTimestamp: Long
        get() = prefs.getLong(LAUNCHER_RESTART_TIMESTAMP, 0L)
        set(value) = prefs.edit { putLong(LAUNCHER_RESTART_TIMESTAMP, value).apply() }

    // Home button for recents feature disabled
    // var homeButtonShowRecents: Boolean
    //     get() = prefs.getBoolean(HOME_BUTTON_SHOW_RECENTS, false)
    //     set(value) = prefs.edit { putBoolean(HOME_BUTTON_SHOW_RECENTS, value).apply() }

    var hiddenApps: MutableSet<String>
        get() = prefs.getStringSet(HIDDEN_APPS, mutableSetOf()) as MutableSet<String>
        set(value) = prefs.edit { putStringSet(HIDDEN_APPS, value).apply() }

    var hiddenAppsUpdated: Boolean
        get() = prefs.getBoolean(HIDDEN_APPS_UPDATED, false)
        set(value) = prefs.edit { putBoolean(HIDDEN_APPS_UPDATED, value).apply() }

    var appNameSwipeLeft: String
        get() = prefs.getString(APP_NAME_SWIPE_LEFT, "Camera").toString()
        set(value) = prefs.edit { putString(APP_NAME_SWIPE_LEFT, value).apply() }

    var appNameSwipeRight: String
        get() = prefs.getString(APP_NAME_SWIPE_RIGHT, "Phone").toString()
        set(value) = prefs.edit { putString(APP_NAME_SWIPE_RIGHT, value).apply() }

    var appPackageSwipeLeft: String
        get() = prefs.getString(APP_PACKAGE_SWIPE_LEFT, "").toString()
        set(value) = prefs.edit { putString(APP_PACKAGE_SWIPE_LEFT, value).apply() }

    var appActivityClassNameSwipeLeft: String?
        get() = prefs.getString(APP_ACTIVITY_CLASS_NAME_SWIPE_LEFT, "").toString()
        set(value) = prefs.edit { putString(APP_ACTIVITY_CLASS_NAME_SWIPE_LEFT, value).apply() }

    var appPackageSwipeRight: String
        get() = prefs.getString(APP_PACKAGE_SWIPE_RIGHT, "").toString()
        set(value) = prefs.edit { putString(APP_PACKAGE_SWIPE_RIGHT, value).apply() }

    var appActivityClassNameRight: String?
        get() = prefs.getString(APP_ACTIVITY_CLASS_NAME_SWIPE_RIGHT, "").toString()
        set(value) = prefs.edit { putString(APP_ACTIVITY_CLASS_NAME_SWIPE_RIGHT, value).apply() }

    var appUserSwipeLeft: String
        get() = prefs.getString(APP_USER_SWIPE_LEFT, "").toString()
        set(value) = prefs.edit { putString(APP_USER_SWIPE_LEFT, value).apply() }

    var appUserSwipeRight: String
        get() = prefs.getString(APP_USER_SWIPE_RIGHT, "").toString()
        set(value) = prefs.edit { putString(APP_USER_SWIPE_RIGHT, value).apply() }

    var clockAppPackage: String
        get() = prefs.getString(CLOCK_APP_PACKAGE, "").toString()
        set(value) = prefs.edit { putString(CLOCK_APP_PACKAGE, value).apply() }

    var clockAppUser: String
        get() = prefs.getString(CLOCK_APP_USER, "").toString()
        set(value) = prefs.edit { putString(CLOCK_APP_USER, value).apply() }

    var clockAppClassName: String?
        get() = prefs.getString(CLOCK_APP_CLASS_NAME, "").toString()
        set(value) = prefs.edit { putString(CLOCK_APP_CLASS_NAME, value).apply() }

    var calendarAppPackage: String
        get() = prefs.getString(CALENDAR_APP_PACKAGE, "").toString()
        set(value) = prefs.edit { putString(CALENDAR_APP_PACKAGE, value).apply() }

    var calendarAppUser: String
        get() = prefs.getString(CALENDAR_APP_USER, "").toString()
        set(value) = prefs.edit { putString(CALENDAR_APP_USER, value).apply() }

    var calendarAppClassName: String?
        get() = prefs.getString(CALENDAR_APP_CLASS_NAME, "").toString()
        set(value) = prefs.edit { putString(CALENDAR_APP_CLASS_NAME, value).apply() }

    var screenTimeAppPackage: String
        get() = prefs.getString(SCREEN_TIME_APP_PACKAGE, "").toString()
        set(value) = prefs.edit { putString(SCREEN_TIME_APP_PACKAGE, value).apply() }

    var screenTimeAppUser: String
        get() = prefs.getString(SCREEN_TIME_APP_USER, "").toString()
        set(value) = prefs.edit { putString(SCREEN_TIME_APP_USER, value).apply() }

    var screenTimeAppClassName: String?
        get() = prefs.getString(SCREEN_TIME_APP_CLASS_NAME, "").toString()
        set(value) = prefs.edit { putString(SCREEN_TIME_APP_CLASS_NAME, value).apply() }

    var shortcutIdSwipeLeft: String
        get() = prefs.getString(SHORTCUT_ID_SWIPE_LEFT, "").toString()
        set(value) = prefs.edit { putString(SHORTCUT_ID_SWIPE_LEFT, value) }

    var isShortcutSwipeLeft: Boolean
        get() = prefs.getBoolean(IS_SHORTCUT_SWIPE_LEFT, false)
        set(value) = prefs.edit { putBoolean(IS_SHORTCUT_SWIPE_LEFT, value) }

    var shortcutIdSwipeRight: String
        get() = prefs.getString(SHORTCUT_ID_SWIPE_RIGHT, "").toString()
        set(value) = prefs.edit { putString(SHORTCUT_ID_SWIPE_RIGHT, value) }

    var isShortcutSwipeRight: Boolean
        get() = prefs.getBoolean(IS_SHORTCUT_SWIPE_RIGHT, false)
        set(value) = prefs.edit { putBoolean(IS_SHORTCUT_SWIPE_RIGHT, value) }

    // Home screen apps are stored per position, see Constants.HOME_LOCATIONS

    fun getAppName(location: Int): String = prefs.getString("APP_NAME_$location", "").toString()

    fun setAppName(location: Int, name: String) = prefs.edit { putString("APP_NAME_$location", name) }

    fun getAppPackage(location: Int): String = prefs.getString("APP_PACKAGE_$location", "").toString()

    fun getAppActivityClassName(location: Int): String =
        prefs.getString("APP_ACTIVITY_CLASS_NAME_$location", "").toString()

    fun getAppUser(location: Int): String = prefs.getString("APP_USER_$location", "").toString()

    fun getShortcutId(location: Int): String = prefs.getString("SHORTCUT_ID_$location", "").toString()

    fun getIsShortcut(location: Int): Boolean = prefs.getBoolean("IS_SHORTCUT_$location", false)

    fun setAppActivityClassName(location: Int, activityClassName: String) =
        prefs.edit { putString("APP_ACTIVITY_CLASS_NAME_$location", activityClassName) }

    fun setHomeApp(
        location: Int,
        name: String,
        packageName: String,
        user: String,
        activityClassName: String?,
        shortcutId: String?,
    ) = prefs.edit {
        putString("APP_NAME_$location", name)
        putString("APP_PACKAGE_$location", packageName)
        putString("APP_USER_$location", user)
        putString("APP_ACTIVITY_CLASS_NAME_$location", activityClassName)
        putBoolean("IS_SHORTCUT_$location", shortcutId != null)
        putString("SHORTCUT_ID_$location", shortcutId.orEmpty())
    }

    fun clearHomeApp(location: Int) = setHomeApp(location, "", "", "", "", null)

    fun updateAppActivityClassName(packageName: String, activityClassName: String) {
        for (i in Constants.HOME_LOCATIONS) {
            if (getAppPackage(i) == packageName) setAppActivityClassName(i, activityClassName)
        }
        if (clockAppPackage == packageName) clockAppClassName = activityClassName
        if (calendarAppPackage == packageName) calendarAppClassName = activityClassName
        if (screenTimeAppPackage == packageName) screenTimeAppClassName = activityClassName
        if (weatherAppPackage == packageName) weatherAppClassName = activityClassName
        if (appPackageSwipeLeft == packageName) appActivityClassNameSwipeLeft = activityClassName
        if (appPackageSwipeRight == packageName) appActivityClassNameRight = activityClassName
    }

    fun getAppRenameLabel(appPackage: String): String = prefs.getString(appPackage, "").toString()

    fun setAppRenameLabel(appPackage: String, renameLabel: String) = prefs.edit { putString(appPackage, renameLabel) }
}