package app.olauncher.ui

import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.text.format.DateUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.findNavController
import app.olauncher.BuildConfig
import app.olauncher.MainViewModel
import app.olauncher.PlaceSearch
import app.olauncher.R
import app.olauncher.data.Constants
import app.olauncher.data.Prefs
import app.olauncher.databinding.DialogTextSizeBinding
import app.olauncher.databinding.DialogPlaceBinding
import app.olauncher.databinding.FragmentSettingsBinding
import app.olauncher.helper.appUsagePermissionGranted
import app.olauncher.helper.createDialog
import app.olauncher.helper.Place
import app.olauncher.helper.HomePlace
import app.olauncher.helper.countryFlag
import app.olauncher.helper.getColorFromAttr
import app.olauncher.helper.hasCalendarPermission
import app.olauncher.helper.hasContactsPermission
import app.olauncher.helper.hasLocationPermission
import app.olauncher.helper.hideStatusBar
import app.olauncher.helper.isTablet
import app.olauncher.helper.openAppInfo
import app.olauncher.helper.openUrl
import app.olauncher.helper.setPlainWallpaper
import app.olauncher.helper.OlDialog
import app.olauncher.helper.showKeyboard
import app.olauncher.helper.showPopupMenu
import app.olauncher.helper.showStatusBar
import app.olauncher.helper.showToast

class SettingsFragment : BaseFragment(), View.OnClickListener, View.OnLongClickListener {

    private lateinit var prefs: Prefs
    private lateinit var viewModel: MainViewModel

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!
    private var dialog: OlDialog? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = Prefs(requireContext())
        viewModel = activity?.run {
            ViewModelProvider(this)[MainViewModel::class.java]
        } ?: throw Exception("Invalid Activity")
        viewModel.isOlauncherDefault()

        binding.homeAppsNum.text = prefs.homeAppsNum.toString()
        populateKeyboardText()
        populateScreenTimeOnOff()
        populateNewSettings()
        populateAdvanced()
        populateAppThemeText()
        populateTextSize()
        populateBoldFont()
        populateAlignment()
        populateStatusBar()
        populateDateTime()
        populateSwipeApps()
        initClickListeners()
        initObservers()
    }

    override fun onClick(view: View) {
        when (view.id) {
            R.id.olauncherHiddenApps -> showHiddenApps()
            R.id.screenTimeOnOff -> viewModel.showDialog.postValue(Constants.Dialog.DIGITAL_WELLBEING)
            R.id.appInfo -> openAppInfo(requireContext(), Process.myUserHandle(), BuildConfig.APPLICATION_ID)
            R.id.setLauncher -> viewModel.resetLauncherLiveData.call()
            R.id.autoShowKeyboard -> toggleKeyboardText()
            R.id.homeAppsNum -> showHomeAppsNumMenu(view)
            R.id.weatherPlace -> showPlaceDialog(clockSlot = null)
            R.id.secondClockPlace -> showClockMenu(view)
            R.id.showNextEvent -> toggleNextEvent()
            R.id.hidePausedWorkApps -> {
                prefs.hidePausedWorkApps = !prefs.hidePausedWorkApps
                populateNewSettings()
                viewModel.refreshHome(true)
            }

            R.id.searchContacts -> toggleSearchContacts()
            R.id.hideHomeApps -> {
                prefs.hideHomeApps = !prefs.hideHomeApps
                populateNewSettings()
            }

            R.id.advanced -> {
                viewModel.showAdvancedSettings = !viewModel.showAdvancedSettings
                populateAdvanced()
            }

            R.id.updateLocation -> {
                binding.updateLocation.setText(R.string.location_searching)
                viewModel.updateLocationNow()
            }

            R.id.addShortcut -> findNavController().navigate(
                R.id.action_settingsFragment_to_appListFragment,
                bundleOf(Constants.Key.FLAG to Constants.FLAG_ADD_SHORTCUT)
            )

            R.id.showSideApps -> {
                prefs.showSideApps = !prefs.showSideApps
                populateNewSettings()
                viewModel.refreshHome(true)
                if (prefs.showSideApps) requireContext().showToast(R.string.side_apps_hint, Toast.LENGTH_LONG)
            }

            R.id.createBackup -> viewModel.createBackup.call()
            R.id.restoreBackup -> confirmRestore()
            R.id.alignment -> showAlignmentMenu(view)
            R.id.statusBar -> toggleStatusBar()
            R.id.dateTime -> showDateTimeMenu(view)
            R.id.appThemeText -> showAppThemeMenu(view, showSystem = false)
            R.id.textSizeValue -> showTextSizeDialog()
            R.id.boldFont -> toggleBoldFont()

            R.id.swipeLeftApp -> showAppListIfEnabled(Constants.FLAG_SET_SWIPE_LEFT_APP)
            R.id.swipeRightApp -> showAppListIfEnabled(Constants.FLAG_SET_SWIPE_RIGHT_APP)

            R.id.github -> requireContext().openUrl(Constants.URL_GITHUB)
        }
    }

    override fun onLongClick(view: View): Boolean {
        when (view.id) {
            R.id.alignment -> {
                prefs.appLabelAlignment = prefs.homeAlignment
                findNavController().navigate(R.id.action_settingsFragment_to_appListFragment)
                requireContext().showToast(getString(R.string.alignment_changed))
            }

            R.id.appThemeText -> showAppThemeMenu(view, showSystem = true)
            R.id.swipeLeftApp -> toggleSwipeLeft()
            R.id.swipeRightApp -> toggleSwipeRight()
        }
        return true
    }

    private fun initClickListeners() {
        binding.olauncherHiddenApps.setOnClickListener(this)
        binding.appInfo.setOnClickListener(this)
        binding.setLauncher.setOnClickListener(this)
        binding.autoShowKeyboard.setOnClickListener(this)
        binding.homeAppsNum.setOnClickListener(this)
        binding.screenTimeOnOff.setOnClickListener(this)
        binding.alignment.setOnClickListener(this)
        binding.statusBar.setOnClickListener(this)
        binding.dateTime.setOnClickListener(this)
        binding.swipeLeftApp.setOnClickListener(this)
        binding.swipeRightApp.setOnClickListener(this)
        binding.appThemeText.setOnClickListener(this)
        binding.textSizeValue.setOnClickListener(this)
        binding.boldFont.setOnClickListener(this)

        binding.weatherPlace.setOnClickListener(this)
        binding.secondClockPlace.setOnClickListener(this)
        binding.showNextEvent.setOnClickListener(this)
        binding.hidePausedWorkApps.setOnClickListener(this)
        binding.searchContacts.setOnClickListener(this)
        binding.hideHomeApps.setOnClickListener(this)
        binding.advanced.setOnClickListener(this)
        binding.updateLocation.setOnClickListener(this)
        binding.addShortcut.setOnClickListener(this)
        binding.showSideApps.setOnClickListener(this)
        binding.createBackup.setOnClickListener(this)
        binding.restoreBackup.setOnClickListener(this)
        binding.github.setOnClickListener(this)

        binding.alignment.setOnLongClickListener(this)
        binding.appThemeText.setOnLongClickListener(this)
        binding.swipeLeftApp.setOnLongClickListener(this)
        binding.swipeRightApp.setOnLongClickListener(this)
    }

    private fun initObservers() {
        if (prefs.firstSettingsOpen) {
            viewModel.showDialog.postValue(Constants.Dialog.ABOUT)
            prefs.firstSettingsOpen = false
        }
        viewModel.isOlauncherDefault.observe(viewLifecycleOwner) {
            if (it) {
                binding.setLauncher.text = getString(R.string.change_default_launcher)
            }
        }
        viewModel.homeAppAlignment.observe(viewLifecycleOwner) {
            populateAlignment()
        }
        viewModel.updateSwipeApps.observe(viewLifecycleOwner) {
            populateSwipeApps()
        }
        viewModel.settingsChanged.observe(viewLifecycleOwner) {
            populateNewSettings()
        }
        viewModel.locationUpdated.observe(viewLifecycleOwner) { found ->
            requireContext().showToast(if (found) R.string.location_found else R.string.location_not_found)
            populateNewSettings()
        }
        viewModel.placeSearch.observe(viewLifecycleOwner) {
            showPlaces(it)
        }
    }

    // Popup menus

    private fun showHomeAppsNumMenu(anchor: View) {
        anchor.showPopupMenu(
            configure = { menu ->
                for (num in 0..Constants.MAX_HOME_APPS) menu.add(Menu.NONE, num, num, num.toString())
            }
        ) { item -> updateHomeAppsNum(item.itemId) }
    }

    private fun showDateTimeMenu(anchor: View) {
        anchor.showPopupMenu(R.menu.date_time) { item ->
            when (item.itemId) {
                R.id.dateTimeOn -> toggleDateTime(Constants.DateTime.ON)
                R.id.dateTimeOff -> toggleDateTime(Constants.DateTime.OFF)
                R.id.dateOnly -> toggleDateTime(Constants.DateTime.DATE_ONLY)
            }
        }
    }

    private fun showAlignmentMenu(anchor: View) {
        anchor.showPopupMenu(
            R.menu.alignment,
            configure = { menu ->
                menu.findItem(R.id.alignmentBottom).setTitle(
                    if (prefs.homeBottomAlignment) R.string.bottom_on else R.string.bottom_off
                )
            }
        ) { item ->
            when (item.itemId) {
                R.id.alignmentLeft -> viewModel.updateHomeAlignment(Gravity.START)
                R.id.alignmentCenter -> viewModel.updateHomeAlignment(Gravity.CENTER)
                R.id.alignmentRight -> viewModel.updateHomeAlignment(Gravity.END)
                R.id.alignmentBottom -> updateHomeBottomAlignment()
            }
        }
    }

    // "System" stays hidden unless the row is long pressed
    private fun showAppThemeMenu(anchor: View, showSystem: Boolean) {
        anchor.showPopupMenu(
            R.menu.app_theme,
            configure = { menu -> menu.findItem(R.id.themeSystem).isVisible = showSystem }
        ) { item ->
            when (item.itemId) {
                R.id.themeLight -> updateTheme(AppCompatDelegate.MODE_NIGHT_NO)
                R.id.themeDark -> updateTheme(AppCompatDelegate.MODE_NIGHT_YES)
                R.id.themeSystem -> updateTheme(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            }
        }
    }

    // Dialogs

    private fun showDialog(newDialog: OlDialog) {
        dialog?.dismiss()
        dialog = newDialog
        newDialog.showRespectingStatusBar()
    }

    private fun showTextSizeDialog() {
        var stepper: DialogTextSizeBinding? = null
        val dialog = requireContext().createDialog(R.string.text_size, R.string.okay) { container ->
            DialogTextSizeBinding.inflate(layoutInflater, container, false).also { stepper = it }.root
        }
        stepper?.apply {
            textSizeCurrent.text = formatScale(pendingOrCurrentTextSizeScale())
            textSizeMinus.setOnClickListener { adjustTextSizePreview(-0.1f, this) }
            textSizePlus.setOnClickListener { adjustTextSizePreview(0.1f, this) }
        }
        dialog.setOnDismissListener { applyTextSizeScale() }
        showDialog(dialog)
    }

    // Two places are enough to swap them when travelling from one to the other
    private fun showClockMenu(anchor: View) {
        anchor.showPopupMenu(
            configure = { menu ->
                for (slot in 1..2) {
                    val clock = prefs.getHomePlace(slot)
                    val title = clock?.let { "${countryFlag(it.country)} ${it.name}".trim() }
                        ?: getString(R.string.second_clock_choose, slot)
                    menu.add(Menu.NONE, slot, slot, title)
                }
            }
        ) { item -> showPlaceDialog(clockSlot = item.itemId) }
    }

    /** For one of the two places of the second clock, or for the weather if [clockSlot] is null. */
    private fun showPlaceDialog(clockSlot: Int?) {
        var input: EditText? = null
        val forClock = clockSlot != null
        val current = if (clockSlot != null) prefs.getHomePlace(clockSlot)?.name.orEmpty() else prefs.weatherPlace
        val isOn = if (forClock) current.isNotEmpty() else prefs.isWeatherOn
        showDialog(
            requireContext().createDialog(
                title = if (forClock) R.string.second_clock else R.string.weather,
                action = R.string.search,
                message = if (forClock) R.string.second_clock_message else R.string.weather_place_message,
                neutral = if (!isOn) 0 else if (forClock) R.string.remove else R.string.turn_off,
                onNeutral = { setPlace(null, clockSlot) },
                onAction = {
                    val name = input?.text?.toString()?.trim().orEmpty()
                    if (name.isNotEmpty()) viewModel.findPlaces(name, clockSlot)
                },
            ) { container ->
                DialogPlaceBinding.inflate(layoutInflater, container, false).also {
                    input = it.placeInput
                    it.placeInput.setText(current)
                    it.placeInput.selectAll()
                    it.useLocation.isVisible = !forClock
                    it.useLocation.setOnClickListener {
                        dialog?.dismiss()
                        if (requireContext().hasLocationPermission()) viewModel.setWeatherAtLocation()
                        else viewModel.requestLocationPermission.call()
                        populateNewSettings()
                    }
                }.root
            }
        )
        input?.showKeyboard()
    }

    private fun showPlaces(search: PlaceSearch) {
        val places = search.places
        if (places == null) {
            requireContext().showToast(R.string.place_search_failed)
            return
        }
        if (places.isEmpty()) {
            requireContext().showToast(R.string.place_not_found)
            return
        }
        val anchor = if (search.clockSlot != null) binding.secondClockPlace else binding.weatherPlace
        anchor.showPopupMenu(
            configure = { menu ->
                places.forEachIndexed { index, place ->
                    val title = if (place.region.isEmpty()) place.name else "${place.name} (${place.region})"
                    menu.add(Menu.NONE, index, index, title)
                }
            }
        ) { item -> setPlace(places[item.itemId], search.clockSlot) }
    }

    private fun setPlace(place: Place?, clockSlot: Int?) {
        if (clockSlot != null) {
            prefs.setHomePlace(
                clockSlot,
                place?.let { HomePlace(it.name, it.timeZone, it.country, it.latitude, it.longitude) }
            )
            if (place != null && prefs.homePlaces.size < 2)
                requireContext().showToast(R.string.second_place_missing, Toast.LENGTH_LONG)
        } else viewModel.setWeatherPlace(place)
        populateNewSettings()
    }

    private fun toggleNextEvent() {
        if (!prefs.showNextEvent && !requireContext().hasCalendarPermission()) {
            viewModel.requestCalendarPermission.call()
            return
        }
        prefs.showNextEvent = !prefs.showNextEvent
        populateNewSettings()
    }

    private fun toggleSearchContacts() {
        if (!prefs.searchContacts && !requireContext().hasContactsPermission()) {
            viewModel.requestContactsPermission.call()
            return
        }
        prefs.searchContacts = !prefs.searchContacts
        viewModel.forgetContacts()
        populateNewSettings()
    }

    private fun confirmRestore() {
        showDialog(
            requireContext().createDialog(
                title = R.string.restore_backup,
                action = R.string.restore_choose_file,
                message = R.string.restore_message,
                onAction = { viewModel.restoreBackup.call() },
            )
        )
    }

    private fun populateAdvanced() {
        binding.advancedLayout.isVisible = viewModel.showAdvancedSettings
        val arrow = if (viewModel.showAdvancedSettings) "▴" else "▾"
        binding.advanced.text = getString(R.string.advanced, arrow)
    }

    private fun populateNewSettings() {
        binding.weatherPlace.text = when {
            prefs.weatherAtLocation -> getString(R.string.weather_here)
            else -> prefs.weatherPlace.ifEmpty { getString(R.string.off) }
        }
        binding.showSideApps.setText(if (prefs.showSideApps) R.string.on else R.string.off)
        binding.secondClockPlace.text = prefs.homePlaces
            .joinToString("  ") { clock -> countryFlag(clock.country).ifEmpty { clock.name } }
            .ifEmpty { getString(R.string.off) }
        binding.showNextEvent.setText(
            if (prefs.showNextEvent && requireContext().hasCalendarPermission()) R.string.on else R.string.off
        )
        binding.hidePausedWorkApps.setText(if (prefs.hidePausedWorkApps) R.string.on else R.string.off)
        binding.hidePausedWorkAppsLayout.isVisible = viewModel.workProfile != null
        binding.searchContacts.setText(
            if (prefs.searchContacts && requireContext().hasContactsPermission()) R.string.on else R.string.off
        )
        binding.hideHomeApps.setText(if (prefs.hideHomeApps) R.string.on else R.string.off)
        binding.updateLocationLayout.isVisible = prefs.weatherAtLocation
        binding.updateLocation.text = prefs.locationUpdated.takeIf { it > 0 }
            ?.let { DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS) }
            ?: getString(R.string.location_unknown)
    }

    private fun toggleSwipeLeft() {
        prefs.swipeLeftEnabled = !prefs.swipeLeftEnabled
        if (prefs.swipeLeftEnabled) {
            binding.swipeLeftApp.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColor))
            requireContext().showToast(getString(R.string.swipe_left_app_enabled))
        } else {
            binding.swipeLeftApp.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColorTrans50))
            requireContext().showToast(getString(R.string.swipe_left_app_disabled))
        }
    }

    private fun toggleSwipeRight() {
        prefs.swipeRightEnabled = !prefs.swipeRightEnabled
        if (prefs.swipeRightEnabled) {
            binding.swipeRightApp.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColor))
            requireContext().showToast(getString(R.string.swipe_right_app_enabled))
        } else {
            binding.swipeRightApp.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColorTrans50))
            requireContext().showToast(getString(R.string.swipe_right_app_disabled))
        }
    }

    private fun toggleStatusBar() {
        prefs.showStatusBar = !prefs.showStatusBar
        populateStatusBar()
    }

    private fun populateStatusBar() {
        if (prefs.showStatusBar) {
            requireActivity().window.showStatusBar()
            binding.statusBar.text = getString(R.string.on)
        } else {
            requireActivity().window.hideStatusBar()
            binding.statusBar.text = getString(R.string.off)
        }
    }

    private fun toggleDateTime(selected: Int) {
        prefs.dateTimeVisibility = selected
        populateDateTime()
        viewModel.toggleDateTime()
    }

    private fun populateDateTime() {
        binding.dateTime.text = getString(
            when (prefs.dateTimeVisibility) {
                Constants.DateTime.DATE_ONLY -> R.string.date
                Constants.DateTime.ON -> R.string.on
                else -> R.string.off
            }
        )
    }

    private fun showHiddenApps() {
        if (prefs.hiddenApps.isEmpty()) {
            requireContext().showToast(getString(R.string.no_hidden_apps))
            return
        }
        viewModel.getHiddenApps()
        findNavController().navigate(
            R.id.action_settingsFragment_to_appListFragment,
            bundleOf(Constants.Key.FLAG to Constants.FLAG_HIDDEN_APPS)
        )
    }

    private fun updateHomeAppsNum(num: Int) {
        binding.homeAppsNum.text = num.toString()
        prefs.homeAppsNum = num
        viewModel.refreshHome(true)
    }

    private var pendingTextSizeScale: Float = -1f

    private fun pendingOrCurrentTextSizeScale(): Float =
        if (pendingTextSizeScale > 0) pendingTextSizeScale else prefs.textSizeScale

    private fun formatScale(scale: Float): String = String.format("%.1f", scale)

    private fun adjustTextSizePreview(delta: Float, dialogBinding: DialogTextSizeBinding) {
        val maxScale = if (isTablet(requireContext())) 2.0f else 1.5f
        val current = pendingOrCurrentTextSizeScale()
        val newScale = Math.round((current + delta) * 10f) / 10f
        val clamped = newScale.coerceIn(0.5f, maxScale)
        if (clamped == current) return
        pendingTextSizeScale = clamped
        val formatted = formatScale(clamped)
        binding.textSizeValue.text = formatted
        dialogBinding.textSizeCurrent.text = formatted
    }

    private fun applyTextSizeScale() {
        if (pendingTextSizeScale < 0 || prefs.textSizeScale == pendingTextSizeScale) {
            pendingTextSizeScale = -1f
            return
        }
        prefs.textSizeScale = pendingTextSizeScale
        pendingTextSizeScale = -1f
        val activity = activity ?: return
        if (activity.isChangingConfigurations.not())
            activity.recreate()
    }

    private fun toggleKeyboardText() {
        if (prefs.autoShowKeyboard && prefs.keyboardMessageShown.not()) {
            viewModel.showDialog.postValue(Constants.Dialog.KEYBOARD)
            prefs.keyboardMessageShown = true
        } else {
            prefs.autoShowKeyboard = !prefs.autoShowKeyboard
            populateKeyboardText()
        }
    }

    private fun updateTheme(appTheme: Int) {
        if (AppCompatDelegate.getDefaultNightMode() == appTheme) return
        showThemeWallpaperDialog(appTheme)
    }

    private fun applyTheme(appTheme: Int) {
        prefs.appTheme = appTheme
        populateAppThemeText(appTheme)
        setAppTheme(appTheme)
    }

    // Keep the user's own wallpaper, or switch to a plain one matching the theme.
    // Closing the dialog (X or back) cancels the theme change.
    private fun showThemeWallpaperDialog(appTheme: Int) {
        val dark = when (appTheme) {
            AppCompatDelegate.MODE_NIGHT_YES -> true
            AppCompatDelegate.MODE_NIGHT_NO -> false
            else -> Resources.getSystem().configuration.uiMode and
                    Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        val color = if (dark) android.R.color.black else android.R.color.white
        showDialog(
            requireContext().createDialog(
                title = R.string.wallpaper,
                action = if (dark) R.string.black else R.string.white,
                message = R.string.theme_wallpaper_message,
                neutral = R.string.keep_current,
                onNeutral = { applyTheme(appTheme) },
                onAction = {
                    setPlainWallpaper(requireContext(), color)
                    applyTheme(appTheme)
                },
            )
        )
    }

    private fun setAppTheme(theme: Int) {
        if (AppCompatDelegate.getDefaultNightMode() == theme) return
        requireActivity().recreate()
    }

    private fun populateAppThemeText(appTheme: Int = prefs.appTheme) {
        when (appTheme) {
            AppCompatDelegate.MODE_NIGHT_YES -> binding.appThemeText.text = getString(R.string.dark)
            AppCompatDelegate.MODE_NIGHT_NO -> binding.appThemeText.text = getString(R.string.light)
            else -> binding.appThemeText.text = getString(R.string.system_default)
        }
    }

    private fun populateTextSize() {
        binding.textSizeValue.text = formatScale(prefs.textSizeScale)
    }

    private fun toggleBoldFont() {
        prefs.boldFont = !prefs.boldFont
        populateBoldFont()
        requireActivity().recreate()
    }

    private fun populateBoldFont() {
        binding.boldFont.text = getString(if (prefs.boldFont) R.string.on else R.string.off)
    }

    private fun populateScreenTimeOnOff() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (requireContext().appUsagePermissionGranted()) binding.screenTimeOnOff.text = getString(R.string.on)
            else binding.screenTimeOnOff.text = getString(R.string.off)
        } else binding.screenTimeLayout.visibility = View.GONE
    }

    private fun populateKeyboardText() {
        if (prefs.autoShowKeyboard) binding.autoShowKeyboard.text = getString(R.string.on)
        else binding.autoShowKeyboard.text = getString(R.string.off)
    }

    private fun updateHomeBottomAlignment() {
        if (viewModel.isOlauncherDefault.value != true) {
            requireContext().showToast(getString(R.string.please_set_olauncher_as_default_first), Toast.LENGTH_LONG)
            return
        }
        prefs.homeBottomAlignment = !prefs.homeBottomAlignment
        populateAlignment()
        viewModel.updateHomeAlignment(prefs.homeAlignment)
    }

    private fun populateAlignment() {
        when (prefs.homeAlignment) {
            Gravity.START -> binding.alignment.text = getString(R.string.left)
            Gravity.CENTER -> binding.alignment.text = getString(R.string.center)
            Gravity.END -> binding.alignment.text = getString(R.string.right)
        }
    }

    private fun populateSwipeApps() {
        binding.swipeLeftApp.text =
            if (prefs.appPackageSwipeLeft.isEmpty()) getString(R.string.camera) else prefs.appNameSwipeLeft
        binding.swipeRightApp.text =
            if (prefs.appPackageSwipeRight.isEmpty()) getString(R.string.phone) else prefs.appNameSwipeRight
        if (!prefs.swipeLeftEnabled)
            binding.swipeLeftApp.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColorTrans50))
        if (!prefs.swipeRightEnabled)
            binding.swipeRightApp.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColorTrans50))
    }

    private fun showAppListIfEnabled(flag: Int) {
        if ((flag == Constants.FLAG_SET_SWIPE_LEFT_APP) and !prefs.swipeLeftEnabled) {
            requireContext().showToast(getString(R.string.long_press_to_enable))
            return
        }
        if ((flag == Constants.FLAG_SET_SWIPE_RIGHT_APP) and !prefs.swipeRightEnabled) {
            requireContext().showToast(getString(R.string.long_press_to_enable))
            return
        }
        viewModel.getAppList(true)
        findNavController().navigate(
            R.id.action_settingsFragment_to_appListFragment,
            bundleOf(Constants.Key.FLAG to flag)
        )
    }

    override fun onDestroyView() {
        // Dismissing the text size dialog applies any pending scale via its dismiss listener
        dialog?.dismiss()
        dialog = null
        applyTextSizeScale()
        super.onDestroyView()
        _binding = null
    }
}
