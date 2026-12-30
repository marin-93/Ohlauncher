package app.olauncher

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.CalendarContract
import android.provider.ContactsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import app.olauncher.data.AppModel
import app.olauncher.data.Constants
import app.olauncher.data.homeKey
import app.olauncher.data.Prefs
import app.olauncher.data.shortcutIdentity
import app.olauncher.helper.chooseOtherPlace
import app.olauncher.helper.currentCountry
import app.olauncher.helper.describeEvent
import app.olauncher.helper.describeWeather
import app.olauncher.helper.fetchWeather
import app.olauncher.helper.getApproximateLocation
import app.olauncher.helper.getAppsList
import app.olauncher.helper.getContacts
import app.olauncher.helper.getEventExpiry
import app.olauncher.helper.getNextEvent
import app.olauncher.helper.getPrivateSpaceApps
import app.olauncher.helper.getPrivateSpaceUserHandle
import app.olauncher.helper.getShortcutSetups
import app.olauncher.helper.getWorkProfile
import app.olauncher.helper.hasBeenHours
import app.olauncher.helper.hasBeenMinutes
import app.olauncher.helper.hasCalendarPermission
import app.olauncher.helper.hasContactsPermission
import app.olauncher.helper.HomePlace
import app.olauncher.helper.isAtPlace
import app.olauncher.helper.isOlauncherDefault
import app.olauncher.helper.isPackageInstalled
import app.olauncher.helper.isPrivateSpaceLocked
import app.olauncher.helper.isProfilePaused
import app.olauncher.helper.NextEventDisplay
import app.olauncher.helper.Place
import app.olauncher.helper.searchPlaces
import app.olauncher.helper.setIfChanged
import app.olauncher.helper.setProfilePaused
import app.olauncher.helper.showToast
import app.olauncher.helper.SingleLiveEvent
import app.olauncher.helper.WeatherDisplay
import kotlinx.coroutines.delay
import app.olauncher.helper.usageStats.EventLogWrapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone


private const val NEW_APPS_REFRESH_MINUTES = 10
private const val LOCATION_RETRY_MINUTES = 5
private const val APPS_CHANGED_DELAY_MS = 200L

/** [clockSlot] is null when searching for the weather. [places] is null if the search itself failed, e.g. without a connection. */
class PlaceSearch(val clockSlot: Int?, val places: List<Place>?)

data class OtherPlace(val place: HomePlace, val weather: WeatherDisplay?)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext by lazy { application.applicationContext }
    private val prefs = Prefs(appContext)

    val firstOpen = MutableLiveData<Boolean>()
    val refreshHome = MutableLiveData<Boolean>()
    val toggleDateTime = MutableLiveData<Unit>()
    val updateSwipeApps = MutableLiveData<Any>()
    val appList = MutableLiveData<List<AppModel>?>()
    val hiddenApps = MutableLiveData<List<AppModel>?>()
    private var appsJob: Job? = null
    private var appsChangedJob: Job? = null
    private var haveAppsChanged = false
    var isVisible = false
    private var appsLoadedAt = 0L
    private var appsIncludeHidden = false
    private var profiles: List<UserHandle> = emptyList()
    private val installedApps = HashMap<String, Boolean>()
    val isOlauncherDefault = MutableLiveData<Boolean>()
    val launcherResetFailed = MutableLiveData<Boolean>()
    val homeAppAlignment = MutableLiveData<Int>()

    /** In minutes, null as long as it isn't known for today */
    val screenTime = MutableLiveData<Int?>()
    private var screenTimeJob: Job? = null
    private var screenTimeUpdated = 0L

    val privateSpaceApps = MutableLiveData<List<AppModel>?>()
    val privateSpaceLocked = MutableLiveData<Boolean>()
    val privateSpaceAvailable = MutableLiveData<Boolean>()

    /** The work profile, or null if the phone has none */
    var workProfile: UserHandle? = null
        private set
    val workProfilePaused = MutableLiveData<Boolean>()

    val contacts = MutableLiveData<List<AppModel.Contact>>()
    private var contactsObserver: ContentObserver? = null

    val nextEvent = MutableLiveData<NextEventDisplay?>()
    private var nextEventExpiry = 0L
    private var nextEventZone: ZoneId? = null
    private var calendarObserver: ContentObserver? = null
    val shortcutSetups = MutableLiveData<List<AppModel>>()

    /** For the home screen, null when there is nothing to show */
    val weather = MutableLiveData<WeatherDisplay?>()

    /** The other of the two places with its weather */
    val otherPlace = MutableLiveData<OtherPlace?>()
    val locationUpdated = SingleLiveEvent<Boolean>()
    private var lastLocationAttempt = 0L
    private var weatherJob: Job? = null

    /** Search results for the weather or the second clock */
    val placeSearch = SingleLiveEvent<PlaceSearch>()

    // Suppress backToHomeScreen during Private Space lock/unlock auth
    var isPrivateSpaceToggling = false

    val showDialog = SingleLiveEvent<String>()
    val resetLauncherLiveData = SingleLiveEvent<Unit?>()

    // Handled by the activity, because the settings close as soon as another screen opens on top
    val requestContactsPermission = SingleLiveEvent<Unit?>()
    val requestCalendarPermission = SingleLiveEvent<Unit?>()
    val createBackup = SingleLiveEvent<Unit?>()
    val restoreBackup = SingleLiveEvent<Unit?>()
    val requestLocationPermission = SingleLiveEvent<Unit?>()
    val addShortcut = SingleLiveEvent<AppModel.ShortcutSetup>()
    val settingsChanged = MutableLiveData<Unit>()
    var showAdvancedSettings = false

    // Home button for recents feature disabled
    // val showRecentApps = SingleLiveEvent<Unit?>()

    fun selectedApp(appModel: AppModel, flag: Int) {
        if (appModel is AppModel.PrivateSpaceHeader) return
        when (flag) {
            Constants.FLAG_LAUNCH_APP -> {
                when (appModel) {
                    is AppModel.PinnedShortcut -> launchShortcut(appModel)
                    is AppModel.App ->
                        launchApp(appModel.appPackage, appModel.activityClassName, appModel.user)

                    else -> {}
                }
            }

            Constants.FLAG_HIDDEN_APPS -> {
                if (appModel is AppModel.App) {
                    launchApp(appModel.appPackage, appModel.activityClassName, appModel.user)
                }
            }

            in Constants.HOME_LOCATIONS -> saveHomeApp(appModel, flag)
            Constants.FLAG_ADD_SHORTCUT -> if (appModel is AppModel.ShortcutSetup) addShortcut.value = appModel

            Constants.FLAG_SET_SWIPE_LEFT_APP -> saveSwipeApp(appModel, isLeft = true)
            Constants.FLAG_SET_SWIPE_RIGHT_APP -> saveSwipeApp(appModel, isLeft = false)
            Constants.FLAG_SET_CLOCK_APP -> saveClockApp(appModel)
            Constants.FLAG_SET_CALENDAR_APP -> saveCalendarApp(appModel)
            Constants.FLAG_SET_SCREEN_TIME_APP -> saveScreenTimeApp(appModel)
            Constants.FLAG_SET_WEATHER_APP -> saveWeatherApp(appModel)
        }
    }

    private fun launchShortcut(appModel: AppModel.PinnedShortcut) {
        val launcher = appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(appModel.appPackage)
            setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        }
        try {
            val shortcut = launcher.getShortcuts(query, appModel.user)
                ?.find { it.id == appModel.shortcutId }
            if (shortcut == null) {
                appContext.showToast(appContext.getString(R.string.shortcut_not_found))
                return
            }
            launcher.startShortcut(shortcut, null, null)
        } catch (_: Exception) {
            appContext.showToast(appContext.getString(R.string.unable_to_open_shortcut))
        }
    }

    private fun saveHomeApp(appModel: AppModel, position: Int) {
        val activityClassName = (appModel as? AppModel.App)?.activityClassName
        val shortcutId = (appModel as? AppModel.PinnedShortcut)?.shortcutId
        if (appModel !is AppModel.App && shortcutId == null) return
        prefs.setHomeApp(
            location = position,
            name = appModel.appLabel,
            packageName = appModel.appPackage,
            user = appModel.user.toString(),
            activityClassName = activityClassName,
            shortcutId = shortcutId,
        )
        refreshHome(false)
    }

    /** Puts a new shortcut in the first free place on the home screen. Returns false if all are taken. */
    fun placeOnHomeScreen(shortcut: AppModel.PinnedShortcut): Boolean {
        val count = prefs.homeAppsNum
        val position = (1..count).firstOrNull { prefs.getAppPackage(it).isEmpty() } ?: (count + 1)
        if (position > Constants.MAX_HOME_APPS) return false
        if (position > count) prefs.homeAppsNum = position
        saveHomeApp(shortcut, position)
        refreshHome(true)
        return true
    }

    fun loadShortcutSetups() {
        viewModelScope.launch { shortcutSetups.value = getShortcutSetups(appContext) }
    }

    private fun saveSwipeApp(appModel: AppModel, isLeft: Boolean) {
        when (appModel) {
            is AppModel.App -> {
                if (isLeft) {
                    prefs.appNameSwipeLeft = appModel.appLabel
                    prefs.appPackageSwipeLeft = appModel.appPackage
                    prefs.appUserSwipeLeft = appModel.user.toString()
                    prefs.appActivityClassNameSwipeLeft = appModel.activityClassName
                    prefs.isShortcutSwipeLeft = false
                    prefs.shortcutIdSwipeLeft = ""
                } else {
                    prefs.appNameSwipeRight = appModel.appLabel
                    prefs.appPackageSwipeRight = appModel.appPackage
                    prefs.appUserSwipeRight = appModel.user.toString()
                    prefs.appActivityClassNameRight = appModel.activityClassName
                    prefs.isShortcutSwipeRight = false
                    prefs.shortcutIdSwipeRight = ""
                }
            }

            is AppModel.PinnedShortcut -> {
                if (isLeft) {
                    prefs.appNameSwipeLeft = appModel.appLabel
                    prefs.appPackageSwipeLeft = appModel.appPackage
                    prefs.appUserSwipeLeft = appModel.user.toString()
                    prefs.appActivityClassNameSwipeLeft = null
                    prefs.isShortcutSwipeLeft = true
                    prefs.shortcutIdSwipeLeft = appModel.shortcutId
                } else {
                    prefs.appNameSwipeRight = appModel.appLabel
                    prefs.appPackageSwipeRight = appModel.appPackage
                    prefs.appUserSwipeRight = appModel.user.toString()
                    prefs.appActivityClassNameRight = null
                    prefs.isShortcutSwipeRight = true
                    prefs.shortcutIdSwipeRight = appModel.shortcutId
                }
            }

            else -> return
        }
        updateSwipeApps()
    }

    private fun saveClockApp(appModel: AppModel) {
        if (appModel is AppModel.App) {
            prefs.clockAppPackage = appModel.appPackage
            prefs.clockAppUser = appModel.user.toString()
            prefs.clockAppClassName = appModel.activityClassName
        }
    }

    private fun saveCalendarApp(appModel: AppModel) {
        if (appModel is AppModel.App) {
            prefs.calendarAppPackage = appModel.appPackage
            prefs.calendarAppUser = appModel.user.toString()
            prefs.calendarAppClassName = appModel.activityClassName
        }
    }

    private fun saveScreenTimeApp(appModel: AppModel) {
        if (appModel is AppModel.App) {
            prefs.screenTimeAppPackage = appModel.appPackage
            prefs.screenTimeAppUser = appModel.user.toString()
            prefs.screenTimeAppClassName = appModel.activityClassName
        }
    }

    private fun saveWeatherApp(appModel: AppModel) {
        if (appModel is AppModel.App) {
            prefs.weatherAppPackage = appModel.appPackage
            prefs.weatherAppUser = appModel.user.toString()
            prefs.weatherAppClassName = appModel.activityClassName
        }
    }

    fun firstOpen(value: Boolean) {
        firstOpen.postValue(value)
    }

    fun refreshHome(appCountUpdated: Boolean) {
        refreshHome.value = appCountUpdated
    }

    fun toggleDateTime() {
        toggleDateTime.postValue(Unit)
    }

    private fun updateSwipeApps() {
        updateSwipeApps.postValue(Unit)
    }

    private fun launchApp(packageName: String, activityClassName: String?, userHandle: UserHandle) {
        val launcher = appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val activityInfo = launcher.getActivityList(packageName, userHandle)

        val isActivityValid = activityClassName.isNullOrBlank().not()
                && activityInfo.any { it.componentName.className == activityClassName }

        val component = if (isActivityValid)
            ComponentName(packageName, activityClassName)
        else {
            when (activityInfo.size) {
                0 -> {
                    appContext.showToast(appContext.getString(R.string.app_not_found))
                    return
                }

                1 -> ComponentName(packageName, activityInfo[0].name)
                else -> ComponentName(packageName, activityInfo[activityInfo.size - 1].name)
            }.also { prefs.updateAppActivityClassName(packageName, it.className) }
        }

        try {
            launcher.startMainActivity(component, userHandle, null, null)
        } catch (e: SecurityException) {
            try {
                launcher.startMainActivity(component, android.os.Process.myUserHandle(), null, null)
            } catch (e: Exception) {
                appContext.showToast(appContext.getString(R.string.unable_to_open_app))
            }
        } catch (e: Exception) {
            appContext.showToast(appContext.getString(R.string.unable_to_open_app))
        }
    }

    /** Shows the app list, from memory as long as nothing has changed since it was loaded. */
    fun getAppList(includeHiddenApps: Boolean = false) {
        if (appsJob?.isActive == true && appsIncludeHidden == includeHiddenApps) return
        val hasNewApps = appList.value?.any { it.isNew } == true
        val isCurrent = appsLoadedAt > 0
                && appsIncludeHidden == includeHiddenApps
                // New apps lose their star after an hour
                && !(hasNewApps && appsLoadedAt.hasBeenMinutes(NEW_APPS_REFRESH_MINUTES))
        if (!isCurrent) loadApps(includeHiddenApps)
    }

    /**
     * For changes from outside, like updates. They often come several at a time and while another app is open,
     * so they are collected and wait until the launcher is visible.
     */
    fun onAppsChanged() {
        haveAppsChanged = true
        if (!isVisible) return
        appsChangedJob?.cancel()
        appsChangedJob = viewModelScope.launch {
            delay(APPS_CHANGED_DELAY_MS)
            refreshApps()
        }
    }

    /** One quick question to Android on every return to the launcher, instead of loading everything again. */
    fun refreshApps() {
        if (haveAppsChanged || currentProfiles() != profiles) reloadApps()
    }

    /** For changes to the apps, their names or their profiles. */
    fun reloadApps() {
        haveAppsChanged = false
        installedApps.clear()
        profiles = currentProfiles()
        updateWorkProfile()
        getPrivateSpaceAppList()
        loadApps(appsIncludeHidden)
        refreshHome.value = true
    }

    fun hasPinnedShortcuts(packageName: String): Boolean =
        appList.value?.any { it is AppModel.PinnedShortcut && it.appPackage == packageName } == true

    private fun currentProfiles(): List<UserHandle> =
        (appContext.getSystemService(Context.USER_SERVICE) as UserManager).userProfiles

    private fun loadApps(includeHiddenApps: Boolean) {
        appsJob?.cancel()
        appsIncludeHidden = includeHiddenApps
        appsLoadedAt = 0L
        appsJob = viewModelScope.launch {
            appList.value = getAppsList(appContext, prefs, includeRegularApps = true, includeHiddenApps)
            appsLoadedAt = System.currentTimeMillis()
        }
    }

    /** Remembers for the home screen which of its apps exist. */
    fun isInstalled(key: String, check: () -> Boolean): Boolean = installedApps.getOrPut(key, check)

    /** The apps and shortcuts that can be opened from the home screen right now, see [homeKey]. */
    fun getHomeKeys(): Set<String> {
        val rows = 1..prefs.homeAppsNum
        val locations = rows + rows.map { Constants.PAIR_APP_OFFSET + it } +
                if (prefs.showSideApps) rows.map { Constants.SIDE_APP_OFFSET + it } else emptyList()
        return locations
            .filter { prefs.getAppPackage(it).isNotEmpty() }
            .filterNot { prefs.hidePausedWorkApps && isPausedWorkApp(prefs.getAppUser(it)) }
            .mapTo(HashSet()) {
                val shortcutId = prefs.getShortcutId(it).orEmpty()
                if (prefs.getIsShortcut(it) && shortcutId.isNotEmpty())
                    shortcutIdentity(prefs.getAppPackage(it), shortcutId, prefs.getAppUser(it))
                else homeKey(prefs.getAppPackage(it), prefs.getAppActivityClassName(it), prefs.getAppUser(it))
            }
    }

    fun getHiddenApps() {
        viewModelScope.launch {
            hiddenApps.value =
                getAppsList(appContext, prefs, includeRegularApps = false, includeHiddenApps = true)
        }
    }

    fun isOlauncherDefault() {
        val isDefault = isOlauncherDefault(appContext)
        // Only the default launcher gets to see shortcuts, so the list may have grown
        if (isDefault && isOlauncherDefault.value == false) reloadApps()
        isOlauncherDefault.setIfChanged(isDefault)
    }

    fun updateWorkProfile() {
        val profile = getWorkProfile(appContext)
        workProfile = profile
        val paused = profile != null && isProfilePaused(appContext, profile)
        if (workProfilePaused.value != paused) workProfilePaused.value = paused
    }

    fun toggleWorkProfile() {
        val profile = workProfile ?: return
        val pause = !isProfilePaused(appContext, profile)
        if (!setProfilePaused(appContext, profile, pause))
            appContext.showToast(appContext.getString(R.string.set_as_default_launcher_first))
    }

    fun isPausedWorkApp(userString: String): Boolean =
        workProfilePaused.value == true && workProfile?.toString() == userString

    /** Loads the contacts once and then only again after one has changed. */
    fun loadContacts() {
        if (!prefs.searchContacts || !appContext.hasContactsPermission()) {
            forgetContacts()
            contacts.value = emptyList()
            return
        }
        if (contactsObserver != null) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = forgetContacts()
        }
        contactsObserver = observer
        appContext.contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
        viewModelScope.launch { contacts.value = getContacts(appContext) }
    }

    fun forgetContacts() {
        contactsObserver?.let { appContext.contentResolver.unregisterContentObserver(it) }
        contactsObserver = null
    }

    override fun onCleared() {
        forgetContacts()
        calendarObserver?.let { appContext.contentResolver.unregisterContentObserver(it) }
        super.onCleared()
    }

    /** Asks the calendar only after a change, when the shown event is over or in another time zone. */
    fun refreshNextEvent() {
        if (!prefs.showNextEvent || !appContext.hasCalendarPermission()) {
            calendarObserver?.let { appContext.contentResolver.unregisterContentObserver(it) }
            calendarObserver = null
            nextEventExpiry = 0L
            nextEvent.setIfChanged(null)
            return
        }
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        if (now < nextEventExpiry && zone == nextEventZone) return
        nextEventZone = zone
        if (calendarObserver == null) {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    nextEventExpiry = 0L
                }
            }
            calendarObserver = observer
            appContext.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        }
        nextEventExpiry = now + Constants.ONE_MINUTE_IN_MILLIS
        viewModelScope.launch {
            val event = getNextEvent(appContext)
            nextEvent.setIfChanged(event?.let { NextEventDisplay(it, appContext.describeEvent(it)) })
            // Zero if something has changed in the meantime
            if (nextEventExpiry > 0L)
                nextEventExpiry = getEventExpiry(event, now, LocalDate.now(zone), zone)
        }
    }

    fun refreshWeather() {
        val country = appContext.currentCountry()
        showWeather(country)
        if (!prefs.isWeatherOn || weatherJob?.isActive == true) return
        val isLocationOutdated = isLocationOutdated(country)
        if (!isLocationOutdated && getOutdatedWeather(country).isEmpty()) return
        weatherJob = viewModelScope.launch {
            if (isLocationOutdated) updateLocation(fresh = false)
            loadWeather()
        }
    }

    /**
     * Once a day, after flight mode and in another country. The weather itself doesn't need
     * a new location, so this is enough and costs hardly any power.
     */
    private fun isLocationOutdated(country: String): Boolean {
        if (!prefs.weatherAtLocation) return false
        val isAbroad = country.isNotEmpty() && country != prefs.locationCountry
        if (!isAbroad && !prefs.locationUpdated.hasBeenHours(24)) return false
        // Without success, e.g. right after landing, try again a little later
        return lastLocationAttempt.hasBeenMinutes(LOCATION_RETRY_MINUTES)
    }

    private suspend fun updateLocation(fresh: Boolean): Boolean {
        lastLocationAttempt = System.currentTimeMillis()
        val location = getApproximateLocation(appContext, fresh)
        val coordinates = location ?: getCurrentHomePlace() ?: return false
        if (coordinates != prefs.weatherLatitude to prefs.weatherLongitude)
            prefs.setWeatherCoordinates(coordinates.first, coordinates.second)
        if (location == null) return false
        prefs.locationUpdated = System.currentTimeMillis()
        prefs.locationCountry = appContext.currentCountry()
        return true
    }

    /** For the button in the settings. */
    fun updateLocationNow() {
        weatherJob?.cancel()
        weatherJob = viewModelScope.launch {
            val found = updateLocation(fresh = true)
            loadWeather()
            locationUpdated.value = found
        }
    }

    fun onFlightModeEnded() {
        prefs.locationUpdated = 0L
        lastLocationAttempt = 0L
    }

    /** Where the weather is needed but too old, by its number: 0 is here, 1 and 2 are the two places. */
    private fun getOutdatedWeather(country: String): Map<Int, Pair<String, String>> {
        val needed = mutableMapOf(0 to (prefs.weatherLatitude to prefs.weatherLongitude))
        getOtherPlace(country)?.let { (slot, place) -> needed[slot] = place.latitude to place.longitude }
        return needed.filter { (slot, coordinates) -> coordinates.first.isNotEmpty() && prefs.isWeatherOld(slot) }
    }

    private suspend fun loadWeather() {
        val country = appContext.currentCountry()
        for ((slot, coordinates) in getOutdatedWeather(country))
            fetchWeather(coordinates.first, coordinates.second)?.let { prefs.setWeather(slot, it) }
        showWeather(country)
    }

    private fun getOtherPlace(country: String): Pair<Int, HomePlace>? {
        val places = listOf(1, 2).mapNotNull { slot -> prefs.getHomePlace(slot)?.let { slot to it } }
        val place = chooseOtherPlace(places.map { it.second }, country, System.currentTimeMillis(), TimeZone.getDefault())
        return places.firstOrNull { it.second == place }
    }

    /** Without a location, the country still tells which of the two places the phone is at. */
    private fun getCurrentHomePlace(): Pair<String, String>? {
        val country = appContext.currentCountry()
        val now = System.currentTimeMillis()
        return prefs.homePlaces
            .firstOrNull { it.latitude.isNotEmpty() && isAtPlace(it, country, now, TimeZone.getDefault()) }
            ?.let { it.latitude to it.longitude }
    }

    private fun showWeather(country: String) {
        fun display(slot: Int) = if (prefs.isWeatherOn) prefs.getWeather(slot)?.let(appContext::describeWeather) else null
        weather.setIfChanged(display(0))
        otherPlace.setIfChanged(getOtherPlace(country)?.let { (slot, place) -> OtherPlace(place, display(slot)) })
    }

    fun findPlaces(name: String, clockSlot: Int?) {
        viewModelScope.launch { placeSearch.value = PlaceSearch(clockSlot, searchPlaces(name)) }
    }

    fun setWeatherAtLocation() {
        weatherJob?.cancel()
        lastLocationAttempt = 0L
        prefs.setWeatherAtLocation()
        refreshWeather()
    }

    fun setWeatherPlace(place: Place?) {
        weatherJob?.cancel()
        prefs.setWeatherPlace(place?.name.orEmpty(), place?.latitude.orEmpty(), place?.longitude.orEmpty())
        refreshWeather()
    }

    fun updateHomeAlignment(gravity: Int) {
        prefs.homeAlignment = gravity
        homeAppAlignment.value = prefs.homeAlignment
    }

    /** Counted by Olauncher's own method, always for the whole day. */
    fun refreshScreenTime() {
        val startOfDay = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (screenTimeUpdated < startOfDay) screenTime.setIfChanged(null) // Yesterday's
        // Skip the once-a-minute limit when there's nothing to show yet, e.g. after a process restart
        if (screenTime.value != null && !screenTimeUpdated.hasBeenMinutes(1)) return
        if (screenTimeJob?.isActive == true) return

        screenTimeJob = viewModelScope.launch {
            val now = System.currentTimeMillis()
            // Querying a whole day of usage events is slow, so keep it off the main thread
            val timeSpent = withContext(Dispatchers.IO) {
                val eventLogWrapper = EventLogWrapper(appContext)
                eventLogWrapper.getTotalForegroundTime(
                    eventLogWrapper.getForegroundStatsByTimestamps(startOfDay, now)
                )
            }
            screenTime.setIfChanged((timeSpent / Constants.ONE_MINUTE_IN_MILLIS).toInt())
            screenTimeUpdated = now
        }
    }

    fun getPrivateSpaceAppList() {
        viewModelScope.launch {
            val handle = withContext(Dispatchers.IO) { getPrivateSpaceUserHandle(appContext) }
            privateSpaceAvailable.value = handle != null
            if (handle != null) {
                privateSpaceLocked.value = isPrivateSpaceLocked(appContext, handle)
                privateSpaceApps.value = getPrivateSpaceApps(appContext, prefs)
            } else {
                privateSpaceLocked.value = true
                privateSpaceApps.value = emptyList()
            }
        }
    }

    fun openPrivateSpaceSettings() {
        try {
            val intent = Intent("android.settings.PRIVATE_SPACE_SETTINGS")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
        } catch (_: Exception) {
            try {
                val intent = Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(intent)
            } catch (_: Exception) {
                appContext.showToast(appContext.getString(R.string.unable_to_open_app))
            }
        }
    }

    fun togglePrivateSpaceLock() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val handle = getPrivateSpaceUserHandle(appContext) ?: return
        try {
            isPrivateSpaceToggling = true
            val userManager = appContext.getSystemService(Context.USER_SERVICE) as UserManager
            val currentlyLocked = userManager.isQuietModeEnabled(handle)
            userManager.requestQuietModeEnabled(!currentlyLocked, handle)
        } catch (e: Exception) {
            isPrivateSpaceToggling = false
            e.printStackTrace()
        }
    }

    fun setDefaultClockApp() {
        viewModelScope.launch {
            try {
                Constants.CLOCK_APP_PACKAGES.firstOrNull { appContext.isPackageInstalled(it) }?.let { packageName ->
                    appContext.packageManager.getLaunchIntentForPackage(packageName)?.component?.className?.let {
                        prefs.clockAppPackage = packageName
                        prefs.clockAppClassName = it
                        prefs.clockAppUser = android.os.Process.myUserHandle().toString()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
