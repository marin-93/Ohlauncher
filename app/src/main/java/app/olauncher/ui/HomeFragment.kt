package app.olauncher.ui

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.view.setPadding
import androidx.core.view.updatePadding
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.findNavController
import app.olauncher.data.AppModel
import app.olauncher.data.Constants
import app.olauncher.data.Prefs
import app.olauncher.databinding.FragmentHomeBinding
import app.olauncher.databinding.HomeRowBinding
import app.olauncher.helper.appUsagePermissionGranted
import app.olauncher.helper.dpToPx
import app.olauncher.helper.expandNotificationDrawer
import app.olauncher.helper.flagSymbol
import app.olauncher.helper.formatScreenTime
import app.olauncher.helper.getScreenHeight
import app.olauncher.helper.getUserHandleFromString
import app.olauncher.helper.HomePlace
import app.olauncher.helper.isInSwitzerland
import app.olauncher.helper.isPackageInstalled
import app.olauncher.helper.openAlarmApp
import app.olauncher.helper.openCalendar
import app.olauncher.helper.openCameraApp
import app.olauncher.helper.openDialerApp
import app.olauncher.helper.openEvent
import app.olauncher.helper.openUrl
import app.olauncher.helper.openWorldClock
import app.olauncher.helper.searchWithGoogle
import app.olauncher.helper.secondClockFormat
import app.olauncher.helper.setTextIfChanged
import app.olauncher.helper.showToast
import app.olauncher.helper.WeatherDisplay
import app.olauncher.listener.OnSwipeTouchListener
import app.olauncher.listener.ViewSwipeTouchListener
import app.olauncher.MainViewModel
import app.olauncher.OtherPlace
import app.olauncher.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MIN_TEXT_SCALE = 0.65f

class HomeFragment : BaseFragment(), View.OnClickListener, View.OnLongClickListener {

    private lateinit var prefs: Prefs
    private lateinit var viewModel: MainViewModel

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    // What the screen shows at the moment. Returning to it usually changes nothing, and then nothing is laid out again
    private val shownRows = arrayOfNulls<RowContent>(Constants.MAX_HOME_APPS)
    private var shownLines: List<Any>? = null

    /** The texts of one row, null for what isn't visible */
    private data class RowContent(val app: String?, val pairApp: String?, val sideApp: String?, val hasSideApp: Boolean)

    // In the order of their positions, which start at 1
    private val rows: List<HomeRowBinding>
        get() = with(binding) { listOf(row1, row2, row3, row4, row5, row6, row7, row8, row9, row10) }

    // Every app view carries its location as its tag, see Constants.HOME_LOCATIONS
    private val homeAppViews: List<TextView>
        get() = rows.flatMap { listOf(it.app, it.pairApp, it.sideApp) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = Prefs(requireContext())
        viewModel = activity?.run {
            ViewModelProvider(this)[MainViewModel::class.java]
        } ?: throw Exception("Invalid Activity")

        initObservers()
        setHomeAlignment(prefs.homeAlignment)
        initSwipeTouchListener()
        initClickListeners()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshWeather()
        viewModel.refreshNextEvent()
        populateHomeScreen()
        viewModel.isOlauncherDefault()
        if (prefs.showStatusBar) showStatusBar()
        else hideStatusBar()
    }

    override fun onClick(view: View) {
        when (view.id) {
            // Home button for recents feature disabled
            // R.id.recents -> {}
            R.id.clock -> openClockApp()
            R.id.date -> openCalendarApp()
            R.id.weather -> openWeatherApp()
            R.id.nextEvent -> viewModel.nextEvent.value?.let { requireContext().openEvent(it.event) }
            R.id.setDefaultLauncher -> viewModel.resetLauncherLiveData.call()
            R.id.tvScreenTime -> openScreenTimeDigitalWellbeing()

            else -> (view.tag as? Int)?.let { homeAppClicked(it) }
        }
    }

    private fun openClockApp() {
        if (prefs.clockAppPackage.isBlank())
            openAlarmApp(requireContext())
        else
            launchApp(
                "Clock",
                prefs.clockAppPackage,
                prefs.clockAppClassName,
                prefs.clockAppUser
            )
    }

    private fun openCalendarApp() {
        if (prefs.calendarAppPackage.isBlank())
            openCalendar(requireContext())
        else
            launchApp(
                "Calendar",
                prefs.calendarAppPackage,
                prefs.calendarAppClassName,
                prefs.calendarAppUser
            )
    }

    // MeteoSwiss at home and a worldwide app elsewhere, unless another one was chosen with a long press
    private fun openWeatherApp() {
        if (prefs.weatherAppPackage.isNotBlank()) {
            launchApp("Weather", prefs.weatherAppPackage, prefs.weatherAppClassName, prefs.weatherAppUser)
            return
        }
        val inSwitzerland = isInSwitzerland(prefs.weatherLatitude, prefs.weatherLongitude)
        val apps = if (inSwitzerland) listOf(Constants.METEOSWISS_PACKAGE) else Constants.WORLD_WEATHER_PACKAGES
        val app = apps.firstOrNull { requireContext().isPackageInstalled(it) }
        if (app != null) launchApp("Weather", app, null, Process.myUserHandle().toString())
        else requireContext().openUrl(if (inSwitzerland) Constants.URL_METEOSWISS else Constants.URL_WORLD_WEATHER)
    }

    // The Pixel's weather app has no documented way to open a certain place, but a search shows the same forecast
    private fun openPlaceWeather(place: HomePlace) {
        if (place.country.equals("CH", ignoreCase = true) && requireContext().isPackageInstalled(Constants.METEOSWISS_PACKAGE)) {
            launchApp("Weather", Constants.METEOSWISS_PACKAGE, null, Process.myUserHandle().toString())
            return
        }
        val country = Locale("", place.country).displayCountry
        requireContext().searchWithGoogle(getString(R.string.weather_search, "${place.name} $country".trim()))
    }

    override fun onLongClick(view: View): Boolean {
        (view.tag as? Int)?.let { location ->
            chooseHomeApp(location)
            return true
        }
        when (view.id) {
            R.id.clock -> {
                showAppList(Constants.FLAG_SET_CLOCK_APP)
                prefs.clockAppPackage = ""
                prefs.clockAppClassName = ""
                prefs.clockAppUser = ""
            }

            R.id.date -> {
                showAppList(Constants.FLAG_SET_CALENDAR_APP)
                prefs.calendarAppPackage = ""
                prefs.calendarAppClassName = ""
                prefs.calendarAppUser = ""
            }

            R.id.weather -> {
                showAppList(Constants.FLAG_SET_WEATHER_APP)
                prefs.weatherAppPackage = ""
                prefs.weatherAppClassName = ""
                prefs.weatherAppUser = ""
            }

            R.id.tvScreenTime -> {
                showAppList(Constants.FLAG_SET_SCREEN_TIME_APP)
                prefs.screenTimeAppPackage = ""
                prefs.screenTimeAppClassName = ""
                prefs.screenTimeAppUser = ""
            }

            R.id.setDefaultLauncher -> {
                prefs.hideSetDefaultLauncher = true
                binding.setDefaultLauncher.visibility = View.GONE
                if (viewModel.isOlauncherDefault.value != true) {
                    requireContext().showToast(R.string.set_as_default_launcher)
                    findNavController().navigate(R.id.action_mainFragment_to_settingsFragment)
                }
            }
        }
        return true
    }

    // The flag for choosing a home screen app is its location
    private fun chooseHomeApp(location: Int) =
        showAppList(location, rename = prefs.getAppName(location).isNotEmpty(), includeHiddenApps = true)

    private fun initObservers() {
        if (prefs.firstSettingsOpen) {
            binding.firstRunTips.visibility = View.VISIBLE
            binding.setDefaultLauncher.visibility = View.GONE
        } else binding.firstRunTips.visibility = View.GONE

        // Values from before are delivered while the view is still being set up, and onResume fills it anyway
        viewModel.refreshHome.observe(viewLifecycleOwner) {
            if (isResumed) populateHomeScreen()
        }
        viewModel.isOlauncherDefault.observe(viewLifecycleOwner, Observer {
            if (it != true) {
                prefs.homeBottomAlignment = false
                setHomeAlignment()
            }
            if (binding.firstRunTips.isVisible) return@Observer
            binding.setDefaultLauncher.isVisible = it.not() && prefs.hideSetDefaultLauncher.not()
        })
        viewModel.homeAppAlignment.observe(viewLifecycleOwner) {
            setHomeAlignment(it)
        }
        viewModel.toggleDateTime.observe(viewLifecycleOwner) {
            if (isResumed) populateDateTime()
        }
        viewModel.workProfilePaused.observe(viewLifecycleOwner) {
            if (isResumed) populateHomeScreen()
        }
        viewModel.nextEvent.observe(viewLifecycleOwner) {
            binding.nextEvent.text = it?.text
            binding.nextEvent.isVisible = it != null
            if (isResumed) fitHomeApps()
        }
        viewModel.weather.observe(viewLifecycleOwner) {
            showWeather(binding.weather, it)
            if (isResumed) fitHomeApps()
        }
        viewModel.otherPlace.observe(viewLifecycleOwner) {
            showOtherPlace(it)
            if (isResumed) fitHomeApps()
        }
        viewModel.screenTime.observe(viewLifecycleOwner) {
            binding.tvScreenTime.text = it?.let { minutes -> requireContext().formatScreenTime(minutes) }
        }
        // Home button for recents feature disabled
        // viewModel.showRecentApps.observe(viewLifecycleOwner) {
        //     binding.recents.performClick()
        // }
    }

    private fun initSwipeTouchListener() {
        val context = requireContext()
        binding.mainLayout.setOnTouchListener(getSwipeGestureListener(context))
        rows.forEachIndexed { index, row ->
            val location = index + 1
            row.app.tag = location
            row.pairApp.tag = Constants.PAIR_APP_OFFSET + location
            row.sideApp.tag = Constants.SIDE_APP_OFFSET + location
        }
        homeAppViews.forEach { it.setOnTouchListener(getViewSwipeTouchListener(context, it)) }
    }

    private fun initClickListeners() {
        // Home button for recents feature disabled
        // binding.recents.setOnClickListener(this)
        binding.clock.setOnClickListener(this)
        binding.date.setOnClickListener(this)
        binding.clock.setOnLongClickListener(this)
        binding.date.setOnLongClickListener(this)
        binding.weather.setOnClickListener(this)
        binding.weather.setOnLongClickListener(this)
        binding.nextEvent.setOnClickListener(this)
        binding.setDefaultLauncher.setOnClickListener(this)
        binding.setDefaultLauncher.setOnLongClickListener(this)
        binding.tvScreenTime.setOnClickListener(this)
        binding.tvScreenTime.setOnLongClickListener(this)

        // These fire only on d-pad/keyboard events; touch is consumed by ViewSwipeTouchListener
        homeAppViews.forEach {
            it.setOnClickListener(this)
            it.setOnLongClickListener(this)
        }
    }

    private fun setHomeAlignment(horizontalGravity: Int = prefs.homeAlignment) {
        val verticalGravity = if (prefs.homeBottomAlignment) Gravity.BOTTOM else Gravity.CENTER_VERTICAL
        binding.homeAppsLayout.gravity = horizontalGravity or verticalGravity
        binding.dateTimeLayout.gravity = horizontalGravity
        placeScreenTime(horizontalGravity)
        rows.forEach {
            it.root.gravity = horizontalGravity
            it.app.gravity = horizontalGravity
        }
    }

    private fun populateDateTime() {
        binding.dateTimeLayout.isVisible = prefs.dateTimeVisibility != Constants.DateTime.OFF
        binding.clock.isVisible = Constants.DateTime.isTimeVisible(prefs.dateTimeVisibility)
        binding.date.isVisible = Constants.DateTime.isDateVisible(prefs.dateTimeVisibility)

        // The battery level is in Android's status bar already
        val dateText = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date())
        binding.date.setTextIfChanged(dateText.replace(".,", ","))
    }

    private fun showWeather(view: TextView, weather: WeatherDisplay?) {
        view.text = weather?.temperature
        view.contentDescription = weather?.description
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(weather?.symbol ?: 0, 0, 0, 0)
        view.isVisible = weather != null
    }

    private fun showOtherPlace(other: OtherPlace?) = with(binding.place) {
        root.isVisible = other != null
        if (other == null) return@with
        val place = other.place
        placeClock.setCompoundDrawablesRelativeWithIntrinsicBounds(flagSymbol(place.country), 0, 0, 0)
        placeClock.timeZone = place.timeZone
        placeClock.format24Hour = secondClockFormat(place, "HH:mm")
        placeClock.format12Hour = secondClockFormat(place, "h:mm a")
        placeClock.setOnClickListener { openWorldClock(requireContext()) }
        showWeather(placeWeather, other.weather)
        placeWeather.setOnClickListener { openPlaceWeather(place) }
    }

    // Keeps the apps clear of the lines at the top and moves them closer together if they wouldn't fit
    private fun fitHomeApps() = with(binding) {
        val visibleRows = rows.count { it.root.isVisible }
        val lines = listOf(dateTimeLayout, clock, date, weather, nextEvent, place.root).map { it.isVisible } + visibleRows
        if (lines == shownLines) return@with
        shownLines = lines
        val hasMoreLines = listOf(weather, nextEvent, place.root).any { it.isVisible }
        val anySize = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        val top = if (dateTimeLayout.isVisible && hasMoreLines) {
            dateTimeLayout.measure(anySize, anySize)
            (dateTimeLayout.layoutParams as FrameLayout.LayoutParams).topMargin + dateTimeLayout.measuredHeight + 8.dpToPx()
        } else 112.dpToPx()
        homeAppsLayout.updatePadding(top = top)

        if (visibleRows == 0) return@with
        // Rows with several apps may have smaller letters
        val sample = rows.map { it.app }.maxBy { it.textSize }
        sample.measure(anySize, anySize)
        val textHeight = sample.measuredHeight - sample.paddingTop - sample.paddingBottom
        val available = getScreenHeight(requireContext()) - top - homeAppsLayout.paddingBottom
        val padding = ((available / visibleRows - textHeight) / 2)
            .coerceIn(2.dpToPx(), resources.getDimensionPixelSize(R.dimen.home_app_padding_vertical))
        if (sample.paddingTop != padding)
            (homeAppViews + rows.map { it.pairSeparator }).forEach { it.updatePadding(top = padding, bottom = padding) }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun populateScreenTime() {
        val isAllowed = requireContext().appUsagePermissionGranted()
        binding.tvScreenTime.isVisible = isAllowed
        if (isAllowed) viewModel.refreshScreenTime()
    }

    // Next to the clock, on the side without apps
    private fun placeScreenTime(horizontalGravity: Int) {
        val marginTop = if (prefs.dateTimeVisibility == Constants.DateTime.DATE_ONLY) 45.dpToPx() else 72.dpToPx()
        binding.tvScreenTime.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = marginTop
            marginStart = 10.dpToPx()
            marginEnd = 10.dpToPx()
            gravity = if (horizontalGravity == Gravity.END) Gravity.START else Gravity.END
        }
        binding.tvScreenTime.setPadding(10.dpToPx())
    }

    private fun populateHomeScreen() {
        populateDateTime()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            populateScreenTime()

        populateHomeApps()
        fitHomeApps()
    }

    private fun populateHomeApps() {
        val count = prefs.homeAppsNum
        val showSideApps = prefs.showSideApps
        // Shows where to tap until the first one is set, after that empty places stay empty
        val showPlus = showSideApps
                && (1..count).none { prefs.getAppPackage(Constants.SIDE_APP_OFFSET + it).isNotEmpty() }

        rows.forEachIndexed { index, row ->
            val location = index + 1
            val isUsed = location <= count
            val pairLocation = Constants.PAIR_APP_OFFSET + location
            val sideLocation = Constants.SIDE_APP_OFFSET + location
            // Checked first: while work apps are paused their shortcuts can't be read and would look deleted
            val hasSideApp = isUsed && showSideApps && hasVisibleApp(sideLocation)
            val content = RowContent(
                app = if (isUsed && !isHiddenWorkApp(location)) getHomeAppText(location) else null,
                pairApp = if (isUsed && hasVisibleApp(pairLocation)) getHomeAppText(pairLocation) else null,
                sideApp = when {
                    !isUsed || !showSideApps -> null
                    hasSideApp -> getHomeAppText(sideLocation)
                    else -> if (showPlus) "+" else ""
                },
                hasSideApp = hasSideApp,
            )
            if (content != shownRows[index]) {
                shownRows[index] = content
                showRow(row, content)
            }
        }
    }

    private fun showRow(row: HomeRowBinding, content: RowContent) {
        row.app.text = content.app.orEmpty()
        row.app.isVisible = content.app != null
        row.pairApp.text = content.pairApp.orEmpty()
        row.pairApp.isVisible = content.pairApp != null
        row.pairSeparator.isVisible = content.app != null && !content.pairApp.isNullOrEmpty()
        row.sideApp.text = content.sideApp.orEmpty()
        row.sideApp.alpha = if (content.hasSideApp) 1f else 0.5f
        row.sideApp.isVisible = content.sideApp != null
        row.root.isVisible = content.app != null || content.pairApp != null || content.hasSideApp
        fitRowWidth(row)
    }

    // Several apps in one row get smaller letters if they wouldn't fit side by side
    private fun fitRowWidth(row: HomeRowBinding) {
        val views = listOf(row.app, row.pairSeparator, row.pairApp, row.sideApp)
        val normalSize = resources.getDimension(R.dimen.text_large)
        views.forEach { it.setTextSize(TypedValue.COMPLEX_UNIT_PX, normalSize) }
        val layout = binding.homeAppsLayout
        val margins = layout.layoutParams as ViewGroup.MarginLayoutParams
        val rowWidth = resources.displayMetrics.widthPixels -
                layout.paddingLeft - layout.paddingRight - margins.leftMargin - margins.rightMargin

        // Only the letters shrink, the gaps between them stay
        var gaps = 0f
        var letters = 0f
        views.filter { it.isVisible }.forEach {
            gaps += it.paddingLeft + it.paddingRight
            val text = it.text.ifEmpty { it.hint ?: "" }.toString()
            // An empty place on the right still needs room for a finger
            if (it === row.sideApp && text.isEmpty()) gaps += 40.dpToPx()
            else letters += it.paint.measureText(text) + 1
        }
        if (letters + gaps <= rowWidth) return
        val size = normalSize * maxOf(MIN_TEXT_SCALE, (rowWidth - gaps) / letters)
        views.forEach { it.setTextSize(TypedValue.COMPLEX_UNIT_PX, size) }
    }

    private fun hasVisibleApp(location: Int): Boolean =
        prefs.getAppPackage(location).isNotEmpty() && !isHiddenWorkApp(location)

    private fun isHiddenWorkApp(location: Int): Boolean =
        prefs.hidePausedWorkApps && viewModel.isPausedWorkApp(prefs.getAppUser(location))

    /** The name of the app, or nothing if it is no longer installed. */
    private fun getHomeAppText(location: Int): String {
        val packageName = prefs.getAppPackage(location)
        if (packageName.isEmpty()) return ""
        val userString = prefs.getAppUser(location)
        val shortcutId = prefs.getShortcutId(location)
        val isInstalled = try {
            viewModel.isInstalled("$packageName|$userString|${shortcutId.orEmpty()}") {
                if (prefs.getIsShortcut(location)) isShortcutPinned(packageName, userString, shortcutId)
                else isPackageInstalled(requireContext(), packageName, userString)
            }
        } catch (e: IllegalStateException) {
            // The profile is paused or locked, so the shortcut is out of reach but not gone
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
        // The setting itself stays, so an app that is installed again returns to its place
        return if (isInstalled) prefs.getAppName(location) else ""
    }

    private fun isShortcutPinned(packageName: String, userString: String, shortcutId: String?): Boolean {
        val launcherApps = requireContext().getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(packageName)
            setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        }
        return launcherApps.getShortcuts(query, getUserHandleFromString(requireContext(), userString))
            ?.any { it.id == shortcutId } == true
    }

    private fun launchAppOrShortcut(
        appName: String,
        packageName: String,
        activityClassName: String?,
        shortcutId: String?,
        isShortcut: Boolean,
        userString: String,
        fallback: (() -> Unit)? = null,
    ) {
        if (appName.isEmpty()) {
            showLongPressToast()
            return
        }
        if (isShortcut && !shortcutId.isNullOrEmpty()) {
            launchShortcut(
                packageName = packageName,
                shortcutId = shortcutId,
                shortcutLabel = appName,
                userString = userString
            )
        } else if (packageName.isNotEmpty()) {
            launchApp(
                appName = appName,
                packageName = packageName,
                activityClassName = activityClassName,
                userString = userString
            )
        } else {
            fallback?.invoke()
        }
    }

    private fun launchShortcut(shortcutId: String, packageName: String, shortcutLabel: String, userString: String) {
        viewModel.selectedApp(
            AppModel.PinnedShortcut(
                shortcutId = shortcutId,
                appLabel = shortcutLabel,
                user = getUserHandleFromString(requireContext(), userString),
                key = null,
                appPackage = packageName,
                isNew = false,
            ),
            Constants.FLAG_LAUNCH_APP
        )
    }

    private fun launchApp(appName: String, packageName: String, activityClassName: String?, userString: String) {
        viewModel.selectedApp(
            AppModel.App(
                appLabel = appName,
                key = null,
                appPackage = packageName,
                activityClassName = activityClassName,
                isNew = false,
                user = getUserHandleFromString(requireContext(), userString)
            ),
            Constants.FLAG_LAUNCH_APP
        )
    }

    private fun homeAppClicked(location: Int) {
        if (location !in Constants.ROWS && prefs.getAppPackage(location).isEmpty()) {
            // An empty place on the right only reacts while it shows its plus sign
            if (homeAppViews.first { it.tag == location }.text.isNotEmpty()) chooseHomeApp(location)
            return
        }
        launchAppOrShortcut(
            appName = prefs.getAppName(location),
            packageName = prefs.getAppPackage(location),
            activityClassName = prefs.getAppActivityClassName(location),
            shortcutId = prefs.getShortcutId(location),
            isShortcut = prefs.getIsShortcut(location),
            userString = prefs.getAppUser(location)
        )
    }

    private fun openSwipeRightApp() {
        if (!prefs.swipeRightEnabled) return
        launchAppOrShortcut(
            appName = prefs.appNameSwipeRight,
            packageName = prefs.appPackageSwipeRight,
            activityClassName = prefs.appActivityClassNameRight,
            shortcutId = prefs.shortcutIdSwipeRight,
            isShortcut = prefs.isShortcutSwipeRight,
            userString = prefs.appUserSwipeRight,
            fallback = { openDialerApp(requireContext()) }
        )
    }

    private fun openSwipeLeftApp() {
        if (!prefs.swipeLeftEnabled) return
        launchAppOrShortcut(
            appName = prefs.appNameSwipeLeft,
            packageName = prefs.appPackageSwipeLeft,
            activityClassName = prefs.appActivityClassNameSwipeLeft,
            shortcutId = prefs.shortcutIdSwipeLeft,
            isShortcut = prefs.isShortcutSwipeLeft,
            userString = prefs.appUserSwipeLeft,
            fallback = { openCameraApp(requireContext()) }
        )
    }

    private fun showAppList(flag: Int, rename: Boolean = false, includeHiddenApps: Boolean = false) {
        viewModel.getAppList(includeHiddenApps)
        try {
            findNavController().navigate(
                R.id.action_mainFragment_to_appListFragment,
                bundleOf(
                    Constants.Key.FLAG to flag,
                    Constants.Key.RENAME to rename
                )
            )
        } catch (e: Exception) {
            findNavController().navigate(
                R.id.appListFragment,
                bundleOf(
                    Constants.Key.FLAG to flag,
                    Constants.Key.RENAME to rename
                )
            )
            e.printStackTrace()
        }
    }

    private fun showStatusBar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            requireActivity().window.insetsController?.show(WindowInsets.Type.statusBars())
        else
            @Suppress("DEPRECATION", "InlinedApi")
            requireActivity().window.decorView.apply {
                systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            }
    }

    private fun hideStatusBar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            requireActivity().window.insetsController?.hide(WindowInsets.Type.statusBars())
        else {
            @Suppress("DEPRECATION")
            requireActivity().window.decorView.apply {
                systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE or View.SYSTEM_UI_FLAG_FULLSCREEN
            }
        }
    }

    private fun openScreenTimeDigitalWellbeing() {
        if (prefs.screenTimeAppPackage.isNotBlank()) {
            launchApp(
                "Screen Time",
                prefs.screenTimeAppPackage,
                prefs.screenTimeAppClassName,
                prefs.screenTimeAppUser
            )
            return
        }
        val intent = Intent()
        try {
            intent.setClassName(
                Constants.DIGITAL_WELLBEING_PACKAGE_NAME,
                Constants.DIGITAL_WELLBEING_ACTIVITY
            )
            startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
            try {
                intent.setClassName(
                    Constants.DIGITAL_WELLBEING_SAMSUNG_PACKAGE_NAME,
                    Constants.DIGITAL_WELLBEING_SAMSUNG_ACTIVITY
                )
                startActivity(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun showLongPressToast() = requireContext().showToast(getString(R.string.long_press_to_select_app))

    private fun textOnClick(view: View) = onClick(view)

    private fun textOnLongClick(view: View) = onLongClick(view)

    private fun getSwipeGestureListener(context: Context): View.OnTouchListener {
        return object : OnSwipeTouchListener(context) {
            override fun onSwipeLeft() {
                super.onSwipeLeft()
                openSwipeLeftApp()
            }

            override fun onSwipeRight() {
                super.onSwipeRight()
                openSwipeRightApp()
            }

            override fun onSwipeUp() {
                super.onSwipeUp()
                showAppList(Constants.FLAG_LAUNCH_APP)
            }

            override fun onSwipeDown() {
                super.onSwipeDown()
                expandNotificationDrawer(requireContext())
            }

            override fun onLongClick() {
                super.onLongClick()
                try {
                    findNavController().navigate(R.id.action_mainFragment_to_settingsFragment)
                    viewModel.firstOpen(false)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    private fun getViewSwipeTouchListener(context: Context, view: View): View.OnTouchListener {
        return object : ViewSwipeTouchListener(context, view) {
            override fun onSwipeLeft() {
                super.onSwipeLeft()
                openSwipeLeftApp()
            }

            override fun onSwipeRight() {
                super.onSwipeRight()
                openSwipeRightApp()
            }

            override fun onSwipeUp() {
                super.onSwipeUp()
                showAppList(Constants.FLAG_LAUNCH_APP)
            }

            override fun onSwipeDown() {
                super.onSwipeDown()
                expandNotificationDrawer(requireContext())
            }

            override fun onLongClick(view: View) {
                super.onLongClick(view)
                textOnLongClick(view)
            }

            override fun onClick(view: View) {
                super.onClick(view)
                textOnClick(view)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
        shownRows.fill(null)
        shownLines = null
    }
}