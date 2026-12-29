package app.olauncher

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.findNavController
import app.olauncher.data.AppModel
import app.olauncher.data.Constants
import app.olauncher.data.Prefs
import app.olauncher.databinding.ActivityMainBinding
import app.olauncher.databinding.DialogLinkBinding
import app.olauncher.helper.Backup
import app.olauncher.helper.appUsagePermissionGranted
import app.olauncher.helper.createDialog
import app.olauncher.helper.getColorFromAttr
import app.olauncher.helper.hasBeenMinutes
import app.olauncher.helper.hasCalendarPermission
import app.olauncher.helper.hasContactsPermission
import app.olauncher.helper.hasLocationPermission
import app.olauncher.helper.isDefaultLauncher
import app.olauncher.helper.OlDialog
import app.olauncher.helper.isEinkDisplay
import app.olauncher.helper.isSystemAnimationsDisabled
import app.olauncher.helper.isTablet
import app.olauncher.helper.openAppInfo
import app.olauncher.helper.pinLink
import app.olauncher.helper.resetLauncherViaFakeActivity
import app.olauncher.helper.showKeyboard
import app.olauncher.helper.showLauncherSelector
import app.olauncher.helper.showMessageDialog
import app.olauncher.helper.showToast
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var navController: NavController
    private lateinit var viewModel: MainViewModel
    private lateinit var binding: ActivityMainBinding
    private var timerJob: Job? = null
    private var isResumed = false
    private var systemReceiver: BroadcastReceiver? = null
    private var launcherAppsCallback: LauncherApps.Callback? = null
    private var messageDialog: OlDialog? = null

    private val contactsPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        prefs.searchContacts = granted
        if (!granted) showToast(R.string.contacts_permission_denied)
        viewModel.settingsChanged.value = Unit
    }

    private val calendarPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        prefs.showNextEvent = granted
        if (!granted) showToast(R.string.calendar_permission_denied)
        viewModel.settingsChanged.value = Unit
    }

    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // The two places are good enough to know where the phone is most of the time
        if (granted || prefs.homePlaces.isNotEmpty()) viewModel.setWeatherAtLocation()
        else showToast(R.string.location_permission_denied)
        viewModel.settingsChanged.value = Unit
    }

    private val backupFile = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { writeBackup(it) } }

    private val restoreFile = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { readBackup(it) } }

    private val shortcutSetup = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result -> if (result.resultCode == Activity.RESULT_OK) pinConfiguredShortcut(result.data) }

//    override fun onBackPressed() {
//        if (navController.currentDestination?.id != R.id.mainFragment)
//            super.onBackPressed()
//    }

    override fun attachBaseContext(context: Context) {
        val newConfig = Configuration(context.resources.configuration)
        newConfig.fontScale = Prefs(context).textSizeScale
        applyOverrideConfiguration(newConfig)
        super.attachBaseContext(context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        if (isEinkDisplay()) prefs.appTheme = AppCompatDelegate.MODE_NIGHT_NO
        AppCompatDelegate.setDefaultNightMode(prefs.appTheme)
        super.onCreate(savedInstanceState)
        if (prefs.boldFont) theme.applyStyle(R.style.BoldFontOverlay, true)
        if (isEinkDisplay() || isSystemAnimationsDisabled()) theme.applyStyle(R.style.NoAnimationOverlay, true)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        navController = this.findNavController(R.id.nav_host_fragment)
        viewModel = ViewModelProvider(this)[MainViewModel::class.java]

        val onBackPressedCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Back never leaves the home screen; elsewhere it pops the nav stack
                if (navController.currentDestination?.id != R.id.mainFragment)
                    navController.popBackStack()
            }
        }
        onBackPressedDispatcher.addCallback(this, onBackPressedCallback)

        if (prefs.firstOpen) {
            viewModel.firstOpen(true)
            prefs.firstOpen = false
            prefs.firstOpenTime = System.currentTimeMillis()
            viewModel.setDefaultClockApp()
            viewModel.resetLauncherLiveData.call()
        }

        initObservers(viewModel)
        // Also after a change of language or a restored backup, which both create the activity again
        viewModel.reloadApps()
        registerShortcutCallback()
        setupOrientation()

        window.addFlags(FLAG_LAYOUT_NO_LIMITS)

        registerSystemReceiver()
    }

    private fun registerSystemReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_AIRPLANE_MODE_CHANGED) {
                    if (!intent.getBooleanExtra("state", true)) viewModel.onFlightModeEnded()
                    return
                }
                viewModel.isPrivateSpaceToggling = false
                viewModel.onAppsChanged()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                addAction(Intent.ACTION_PROFILE_AVAILABLE)
                addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
            }
        }
        // Only the system sends these, so other apps don't need to reach the receiver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else
            registerReceiver(receiver, filter)
        systemReceiver = receiver
    }

    override fun onStart() {
        super.onStart()
        viewModel.isVisible = true
        checkTheme()
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        viewModel.isPrivateSpaceToggling = false
        viewModel.refreshApps()
        viewModel.getAppList()
    }

    private fun registerShortcutCallback() {
        val launcherApps = getSystemService(LauncherApps::class.java)
        launcherAppsCallback = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String, user: android.os.UserHandle) = viewModel.onAppsChanged()
            override fun onPackageAdded(packageName: String, user: android.os.UserHandle) = viewModel.onAppsChanged()
            override fun onPackageChanged(packageName: String, user: android.os.UserHandle) = viewModel.onAppsChanged()
            override fun onPackagesAvailable(
                packageNames: Array<out String>,
                user: android.os.UserHandle,
                replacing: Boolean,
            ) = viewModel.onAppsChanged()

            override fun onPackagesUnavailable(
                packageNames: Array<out String>,
                user: android.os.UserHandle,
                replacing: Boolean,
            ) {
                // While an app is being updated it is only gone for a moment
                if (!replacing) viewModel.onAppsChanged()
            }

            override fun onShortcutsChanged(
                packageName: String,
                shortcuts: MutableList<ShortcutInfo>,
                user: android.os.UserHandle,
            ) {
                // Many apps update their shortcuts all the time, only pinned ones are in the list
                if (shortcuts.any { it.isPinned } || viewModel.hasPinnedShortcuts(packageName)) viewModel.onAppsChanged()
            }
        }
        launcherApps.registerCallback(launcherAppsCallback!!)
    }

    override fun onStop() {
        viewModel.isVisible = false
        isResumed = false
        backToHomeScreen()
        super.onStop()
    }

    override fun onUserLeaveHint() {
        backToHomeScreen()
        super.onUserLeaveHint()
    }

    override fun onNewIntent(intent: Intent?) {
        // Home button for recents feature disabled
        // val alreadyHome = navController.currentDestination?.id == R.id.mainFragment
        backToHomeScreen()
        // if (alreadyHome && isResumed && prefs.homeButtonShowRecents)
        //     viewModel.showRecentApps.call()
        super.onNewIntent(intent)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AppCompatDelegate.setDefaultNightMode(prefs.appTheme)
    }

    private fun initObservers(viewModel: MainViewModel) {
        viewModel.launcherResetFailed.observe(this) {
            openLauncherChooser(it)
        }
        viewModel.resetLauncherLiveData.observe(this) {
            if (isDefaultLauncher() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q)
                resetLauncherViaFakeActivity()
            else
                showLauncherSelector(Constants.REQUEST_CODE_LAUNCHER_SELECTOR)
        }
        viewModel.requestContactsPermission.observe(this) {
            contactsPermission.launch(Manifest.permission.READ_CONTACTS)
        }
        viewModel.requestCalendarPermission.observe(this) {
            calendarPermission.launch(Manifest.permission.READ_CALENDAR)
        }
        viewModel.requestLocationPermission.observe(this) {
            locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        viewModel.createBackup.observe(this) {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
            launchPicker { backupFile.launch("ohlauncher-$date.json") }
        }
        viewModel.restoreBackup.observe(this) {
            // Some file managers don't know the JSON type, so allow any file
            launchPicker { restoreFile.launch(arrayOf("*/*")) }
        }
        viewModel.addShortcut.observe(this) { setup ->
            if (setup.activityInfo == null) showLinkDialog() else setUpShortcut(setup.activityInfo)
        }
        viewModel.showDialog.observe(this) {
            when (it) {
                Constants.Dialog.ABOUT -> {
                    showMessage(R.string.app_name, R.string.welcome_to_olauncher_settings, R.string.okay) {}
                }

                Constants.Dialog.HIDDEN -> {
                    showMessage(R.string.hidden_apps, R.string.hidden_apps_message, R.string.okay) {
                    }
                }

                Constants.Dialog.KEYBOARD -> {
                    showMessage(R.string.app_name, R.string.keyboard_message, R.string.okay) {
                    }
                }

                Constants.Dialog.DIGITAL_WELLBEING -> showScreenTimeDialog()
            }
        }
    }

    private fun showMessage(title: Int, message: Int, action: Int, clickListener: () -> Unit) {
        messageDialog?.dismiss()
        messageDialog = showMessageDialog(title, message, action, clickListener)
    }

    private fun launchPicker(launch: () -> Unit) {
        try {
            launch()
        } catch (e: Exception) {
            e.printStackTrace()
            showToast(R.string.unable_to_open_app)
        }
    }

    private fun writeBackup(uri: Uri) {
        val saved = try {
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(Backup.create(this).toByteArray()) } != null
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
        showToast(if (saved) R.string.backup_saved else R.string.backup_failed)
    }

    private fun readBackup(uri: Uri) {
        val json = try {
            contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
        if (json == null || !Backup.restore(this, json)) {
            showToast(R.string.backup_invalid)
            return
        }
        // Permissions aren't part of a backup
        if (prefs.searchContacts && !hasContactsPermission()) prefs.searchContacts = false
        if (prefs.showNextEvent && !hasCalendarPermission()) prefs.showNextEvent = false
        if (prefs.weatherAtLocation && !hasLocationPermission() && prefs.homePlaces.isEmpty())
            viewModel.setWeatherPlace(null)
        showToast(R.string.backup_restored)
        recreate()
    }

    // Android blocks this permission for apps that don't come from a store, until it is allowed in the app info
    private fun showScreenTimeDialog() {
        val isGranted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && appUsagePermissionGranted()
        messageDialog?.dismiss()
        messageDialog = createDialog(
            title = R.string.screen_time,
            action = R.string.screen_time_access,
            message = if (isGranted) R.string.app_usage_message else R.string.screen_time_steps,
            neutral = if (isGranted) 0 else R.string.app_info,
            onNeutral = { openAppInfo(this, Process.myUserHandle(), packageName) },
            onAction = {
                launchPicker {
                    startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$packageName")))
                }
            },
        ).also { it.showRespectingStatusBar() }
    }

    private fun showLinkDialog() {
        var fields: DialogLinkBinding? = null
        messageDialog?.dismiss()
        messageDialog = createDialog(
            title = R.string.custom_link,
            action = R.string.add,
            message = R.string.custom_link_message,
            onAction = {
                val name = fields?.linkName?.text?.toString()?.trim().orEmpty()
                val address = fields?.linkAddress?.text?.toString()?.trim().orEmpty()
                if (name.isEmpty() || address.isEmpty()) showToast(R.string.custom_link_incomplete)
                // The shortcut arrives through PinItemActivity like any other
                else if (!pinLink(this, name, address)) showToast(R.string.custom_link_not_supported)
            },
        ) { container ->
            DialogLinkBinding.inflate(layoutInflater, container, false).also { fields = it }.root
        }.also { it.showRespectingStatusBar() }
        fields?.linkName?.showKeyboard()
    }

    private fun setUpShortcut(activityInfo: LauncherActivityInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val launcherApps = getSystemService(LauncherApps::class.java)
            val intentSender = launcherApps.getShortcutConfigActivityIntent(activityInfo)
            if (intentSender == null) showToast(R.string.unable_to_open_app)
            else shortcutSetup.launch(IntentSenderRequest.Builder(intentSender).build())
        } catch (e: Exception) {
            e.printStackTrace()
            showToast(R.string.set_as_default_launcher_first)
        }
    }

    private fun pinConfiguredShortcut(data: Intent?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val shortcut = try {
            data?.let { getSystemService(LauncherApps::class.java).getPinItemRequest(it) }
                ?.takeIf { it.accept() }
                ?.shortcutInfo
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
        viewModel.reloadApps()
        if (shortcut == null) showToast(R.string.shortcut_pin_failed)
        else offerHomeScreen(shortcut)
    }

    private fun offerHomeScreen(shortcut: ShortcutInfo) {
        messageDialog?.dismiss()
        messageDialog = createDialog(
            title = R.string.shortcut_pinned,
            action = R.string.shortcut_to_home,
            message = R.string.shortcut_pinned_message,
            neutral = R.string.shortcut_list_only,
            onAction = {
                val placed = viewModel.placeOnHomeScreen(
                    AppModel.PinnedShortcut(
                        appLabel = (shortcut.shortLabel ?: shortcut.longLabel ?: "").toString(),
                        key = null,
                        appPackage = shortcut.`package`,
                        shortcutId = shortcut.id,
                        user = shortcut.userHandle,
                    )
                )
                if (!placed) showToast(R.string.home_screen_full)
            },
        ).also { it.showRespectingStatusBar() }
    }

    @SuppressLint("SourceLockedOrientationActivity")
    private fun setupOrientation() {
        if (isTablet(this) || Build.VERSION.SDK_INT == Build.VERSION_CODES.O)
            return
        // In Android 8.0, windowIsTranslucent cannot be used with screenOrientation=portrait
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }

    private fun backToHomeScreen() {
        if (viewModel.isPrivateSpaceToggling) return
        messageDialog?.dismiss()
        if (navController.currentDestination?.id != R.id.mainFragment)
            navController.popBackStack(R.id.mainFragment, false)
    }

    private fun openLauncherChooser(resetFailed: Boolean) {
        if (resetFailed) {
            val intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            startActivity(intent)
        }
    }

    private fun checkTheme() {
        timerJob?.cancel()
        timerJob = lifecycleScope.launch {
            delay(200)
            val themeMismatch =
                (prefs.appTheme == AppCompatDelegate.MODE_NIGHT_YES && getColorFromAttr(R.attr.primaryColor) != getColor(R.color.white))
                        || (prefs.appTheme == AppCompatDelegate.MODE_NIGHT_NO && getColorFromAttr(R.attr.primaryColor) != getColor(R.color.black))
            // If recreating doesn't fix the theme (e.g. an OEM ROM overriding it), don't recreate in an endless loop (#734)
            if (themeMismatch && prefs.launcherRestartTimestamp.hasBeenMinutes(1)) {
                prefs.launcherRestartTimestamp = System.currentTimeMillis()
                recreate()
            }
        }
    }

    override fun onDestroy() {
        messageDialog?.dismiss()
        messageDialog = null
        launcherAppsCallback?.let {
            getSystemService(LauncherApps::class.java).unregisterCallback(it)
        }
        systemReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (_: Exception) {
            }
        }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            Constants.REQUEST_CODE_LAUNCHER_SELECTOR -> {
                if (resultCode == Activity.RESULT_OK)
                    resetLauncherViaFakeActivity()
            }
        }
    }
}
