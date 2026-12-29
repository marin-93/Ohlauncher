package app.olauncher.ui

import android.content.Context
import android.content.pm.ShortcutInfo
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.text.Spannable
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.appcompat.widget.SearchView
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.Recycler
import app.olauncher.MainViewModel
import app.olauncher.R
import app.olauncher.data.AppModel
import app.olauncher.data.Constants
import app.olauncher.data.Prefs
import app.olauncher.data.homeKey
import app.olauncher.databinding.FragmentAppDrawerBinding
import app.olauncher.helper.deletePinnedShortcut
import app.olauncher.helper.dpToPx
import app.olauncher.helper.getAppShortcuts
import app.olauncher.helper.getUserHandleFromString
import app.olauncher.helper.hideKeyboard
import app.olauncher.helper.isEinkDisplay
import app.olauncher.helper.isSystemAnimationsDisabled
import app.olauncher.helper.isSystemApp
import app.olauncher.helper.openAppInfo
import app.olauncher.helper.pinAppShortcut
import app.olauncher.helper.showKeyboard
import app.olauncher.helper.showToast
import app.olauncher.helper.startAppShortcut
import app.olauncher.helper.uninstall
import kotlin.math.abs

private const val MIN_SWIPE_DP = 60

class AppDrawerFragment : BaseFragment() {

    private lateinit var prefs: Prefs
    private lateinit var adapter: AppDrawerAdapter
    private lateinit var linearLayoutManager: LinearLayoutManager
    private var searchTextView: TextView? = null
    private var cachedIsCjkKeyboard: Boolean? = null

    private var flag = Constants.FLAG_LAUNCH_APP
    private var canRename = false
    private var currentAppList: List<AppModel>? = null
    private var currentPrivateSpaceApps: List<AppModel>? = null
    private var currentPrivateSpaceLocked: Boolean = true
    private var currentPrivateSpaceAvailable: Boolean = false

    // The list always opens with the personal apps
    private var showWorkApps = false

    // Opening the list delivers several values at once; they are combined into a single update
    private var redrawRows = false
    private val updateList = Runnable {
        if (_binding == null) return@Runnable
        updateCombinedAppList()
        if (redrawRows) adapter.notifyDataSetChanged()
        redrawRows = false
    }

    private val viewModel: MainViewModel by activityViewModels()
    private var _binding: FragmentAppDrawerBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentAppDrawerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = Prefs(requireContext())
        arguments?.let {
            flag = it.getInt(Constants.Key.FLAG, Constants.FLAG_LAUNCH_APP)
            canRename = it.getBoolean(Constants.Key.RENAME, false)
        }

        initViews()
        initSearch()
        initAdapter()
        initSwipe()
        initObservers()
        initClickListeners()
    }

    private fun initViews() {
        updateHeader()
        try {
            searchTextView = binding.search.findViewById(R.id.search_src_text)
            searchTextView?.gravity = prefs.appLabelAlignment
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateHeader() {
        binding.search.queryHint = when (flag) {
            Constants.FLAG_LAUNCH_APP -> binding.search.queryHint
            Constants.FLAG_HIDDEN_APPS -> getString(R.string.hidden_apps)
            Constants.FLAG_ADD_SHORTCUT -> getString(R.string.select_shortcut)
            in Constants.PAIR_LOCATIONS -> getString(R.string.select_pair_app)
            else -> getString(R.string.select_app)
        }
        // An occupied place on the home screen can be emptied, or get a second app next to it
        val isOccupied = canRename && flag in Constants.HOME_LOCATIONS
        binding.placeBar.isVisible = isOccupied
        binding.addPairApp.isVisible = isOccupied
                && flag in Constants.ROWS
                && prefs.getAppPackage(Constants.PAIR_APP_OFFSET + flag).isEmpty()
    }

    private fun choosePairApp() {
        flag += Constants.PAIR_APP_OFFSET
        canRename = false
        updateHeader()
        updateCombinedAppList()
        binding.recyclerView.scrollToPosition(0)
    }

    /** The neighbour's own shortcuts are the most likely choice, e.g. the SwissPass next to the timetable. */
    private fun getNeighbourShortcuts(): List<AppModel.AppShortcut> {
        if (flag !in Constants.PAIR_LOCATIONS) return emptyList()
        val neighbour = flag - Constants.PAIR_APP_OFFSET
        val user = getUserHandleFromString(requireContext(), prefs.getAppUser(neighbour))
        return getAppShortcuts(requireContext(), prefs.getAppPackage(neighbour), user).mapNotNull {
            val label = it.shortLabel ?: it.longLabel ?: return@mapNotNull null
            AppModel.AppShortcut(label.toString(), it)
        }
    }

    private fun initSearch() {
        binding.search.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                adapter.launchFirstInList()
                return true
            }

            override fun onQueryTextChange(newText: String): Boolean {
                try {
                    adapter.allowAutoLaunch = !isSearchComposing()
                    adapter.filter.filter(newText)
                    binding.appRename.visibility =
                        if (canRename && newText.isNotBlank()) View.VISIBLE else View.GONE
                    return true
                } catch (e: Exception) {
                    e.printStackTrace()
                }
                return false
            }
        })
    }

    private fun isSearchComposing(): Boolean {
        val text = searchTextView?.text
        if (text !is Spannable) return false
        val start = BaseInputConnection.getComposingSpanStart(text)
        val end = BaseInputConnection.getComposingSpanEnd(text)
        if (start !in 0 until end) return false
        return isCjkKeyboard()
    }

    private fun isCjkKeyboard(): Boolean {
        cachedIsCjkKeyboard?.let { return it }
        val result = try {
            val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            val subtype = imm.currentInputMethodSubtype
            val language = when {
                subtype == null -> ""
                subtype.languageTag.isNotEmpty() -> subtype.languageTag // e.g. "zh-CN", "ja-JP", "en-US"
                else -> subtype.locale // deprecated fallback, e.g. "zh_CN"
            }
            language.startsWith("zh") || language.startsWith("ja") || language.startsWith("ko")
        } catch (e: Exception) {
            false
        }
        cachedIsCjkKeyboard = result
        return result
    }

    private fun initAdapter() {
        adapter = AppDrawerAdapter(
            flag,
            prefs.appLabelAlignment,
            appClickListener = { appModel ->
                if (appModel is AppModel.AppShortcut) {
                    shortcutClicked(appModel.shortcut)
                    return@AppDrawerAdapter
                }
                viewModel.selectedApp(appModel, flag)
                when {
                    // An app that opens fast has already closed the list
                    !isAdded -> {}
                    flag == Constants.FLAG_LAUNCH_APP || flag == Constants.FLAG_HIDDEN_APPS ->
                        findNavController().popBackStack(R.id.mainFragment, false)

                    else -> closeDrawer()
                }
            },
            appInfoListener = {
                openAppInfo(
                    requireContext(),
                    it.user,
                    it.appPackage
                )
                findNavController().popBackStack(R.id.mainFragment, false)
            },
            appDeleteListener = { appModel ->
                when (appModel) {
                    is AppModel.App -> {
                        if (appModel.user != Process.myUserHandle()) {
                            openAppInfo(requireContext(), appModel.user, appModel.appPackage)
                        } else if (requireContext().isSystemApp(appModel.appPackage, appModel.user)) {
                            requireContext().showToast(getString(R.string.system_app_cannot_delete))
                            openAppInfo(requireContext(), appModel.user, appModel.appPackage)
                        } else {
                            requireContext().uninstall(appModel.appPackage)
                        }
                    }

                    is AppModel.PinnedShortcut ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                            requireContext().deletePinnedShortcut(
                                packageName = appModel.appPackage,
                                shortcutIdToDelete = appModel.shortcutId,
                                user = appModel.user,
                            )
                        }

                    else -> {}
                }
                viewModel.reloadApps()
            },
            appHideListener = { appModel, position ->
                if (appModel is AppModel.PinnedShortcut) {
                    requireContext().showToast("Hiding pinned shortcuts is not supported")
                    return@AppDrawerAdapter
                }
                adapter.appFilteredList.removeAt(position)
                adapter.notifyItemRemoved(position)
                adapter.appsList.remove(appModel)

                val newSet = mutableSetOf<String>()
                newSet.addAll(prefs.hiddenApps)
                if (flag == Constants.FLAG_HIDDEN_APPS)
                    newSet.remove(appModel.appPackage + "|" + appModel.user.toString())
                else
                    newSet.add(appModel.appPackage + "|" + appModel.user.toString())

                prefs.hiddenApps = newSet
                if (newSet.isEmpty())
                    closeDrawer()
                if (prefs.firstHide) {
                    binding.search.hideKeyboard()
                    prefs.firstHide = false
                    viewModel.showDialog.postValue(Constants.Dialog.HIDDEN)
                    findNavController().navigate(R.id.action_appListFragment_to_settingsFragment2)
                }
                viewModel.reloadApps()
                viewModel.getHiddenApps()
            },
            appRenameListener = { appModel, renameLabel ->
                val identifier = when (appModel) {
                    is AppModel.PinnedShortcut -> appModel.identity
                    is AppModel.App -> appModel.appPackage
                    else -> return@AppDrawerAdapter
                }
                prefs.setAppRenameLabel(identifier, renameLabel)
                viewModel.reloadApps()
            },
            privateSpaceToggleListener = {
                viewModel.togglePrivateSpaceLock()
            },
            privateSpaceSettingsListener = {
                viewModel.openPrivateSpaceSettings()
                findNavController().popBackStack(R.id.mainFragment, false)
            },
            shortcutClickListener = { shortcutClicked(it) },
            shortcutPinListener = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                    val pinned = pinAppShortcut(requireContext(), it)
                    requireContext().showToast(if (pinned) R.string.shortcut_pinned else R.string.shortcut_pin_failed)
                    viewModel.reloadApps()
                }
            },
            contactOpenedListener = { closeDrawer() },
        )

        linearLayoutManager = object : LinearLayoutManager(requireContext()) {
            override fun scrollVerticallyBy(
                dx: Int,
                recycler: Recycler,
                state: RecyclerView.State,
            ): Int {
                val scrollRange = super.scrollVerticallyBy(dx, recycler, state)
                val overScroll = dx - scrollRange
                if (overScroll < -10 && binding.recyclerView.scrollState == RecyclerView.SCROLL_STATE_DRAGGING)
                    closeDrawer()
                return scrollRange
            }
        }

        binding.recyclerView.layoutManager = linearLayoutManager
        binding.recyclerView.adapter = adapter
        binding.recyclerView.addOnScrollListener(getRecyclerViewOnScrollListener())
        binding.recyclerView.itemAnimator = null
        binding.recyclerView.setHasFixedSize(true)
        if (requireContext().isEinkDisplay())
            binding.recyclerView.overScrollMode = View.OVER_SCROLL_NEVER
        else if (requireContext().isSystemAnimationsDisabled().not())
            binding.recyclerView.layoutAnimation =
                AnimationUtils.loadLayoutAnimation(requireContext(), R.anim.layout_anim_from_bottom)
    }

    private fun shortcutClicked(shortcut: ShortcutInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        if (flag == Constants.FLAG_LAUNCH_APP) {
            if (startAppShortcut(requireContext(), shortcut)) findNavController().popBackStack(R.id.mainFragment, false)
            else requireContext().showToast(R.string.unable_to_open_shortcut)
            return
        }
        // Choosing for the home screen or a swipe, which takes pinned shortcuts only
        if (!pinAppShortcut(requireContext(), shortcut)) {
            requireContext().showToast(R.string.shortcut_pin_failed)
            return
        }
        viewModel.selectedApp(
            AppModel.PinnedShortcut(
                appLabel = (shortcut.shortLabel ?: shortcut.longLabel ?: "").toString(),
                key = null,
                appPackage = shortcut.`package`,
                shortcutId = shortcut.id,
                user = shortcut.userHandle,
            ),
            flag
        )
        closeDrawer()
    }

    private fun initObservers() {
        viewModel.firstOpen.observe(viewLifecycleOwner) {
        }
        if (flag == Constants.FLAG_HIDDEN_APPS) {
            viewModel.hiddenApps.observe(viewLifecycleOwner) {
                it?.let {
                    adapter.setAppList(it.toMutableList())
                }
            }
        } else if (flag == Constants.FLAG_ADD_SHORTCUT) {
            viewModel.shortcutSetups.observe(viewLifecycleOwner) {
                currentAppList = it
                scheduleListUpdate()
            }
            viewModel.loadShortcutSetups()
        } else {
            viewModel.appList.observe(viewLifecycleOwner) {
                currentAppList = it
                scheduleListUpdate()
            }
            viewModel.workProfilePaused.observe(viewLifecycleOwner) {
                // The apps are the same, only dimmed or not, so the list wouldn't notice by itself
                redrawRows = true
                scheduleListUpdate()
            }
            if (flag == Constants.FLAG_LAUNCH_APP) {
                viewModel.contacts.observe(viewLifecycleOwner) {
                    adapter.contacts = it
                    if (!binding.search.query.isNullOrBlank()) adapter.filter.filter(binding.search.query)
                }
                viewModel.loadContacts()
                viewModel.privateSpaceAvailable.observe(viewLifecycleOwner) {
                    currentPrivateSpaceAvailable = it
                    scheduleListUpdate()
                }
                viewModel.privateSpaceLocked.observe(viewLifecycleOwner) {
                    currentPrivateSpaceLocked = it
                    scheduleListUpdate()
                }
                viewModel.privateSpaceApps.observe(viewLifecycleOwner) {
                    currentPrivateSpaceApps = it
                    scheduleListUpdate()
                }
            }
        }
    }

    private fun scheduleListUpdate() {
        binding.recyclerView.removeCallbacks(updateList)
        binding.recyclerView.post(updateList)
    }

    private fun updateCombinedAppList() {
        val apps = currentAppList ?: return
        val workProfile = viewModel.workProfile
        val hasWorkApps = workProfile != null && apps.any { it.user == workProfile }
        if (!hasWorkApps) showWorkApps = false

        val (workApps, personalApps) = apps.partition { hasWorkApps && it.user == workProfile }
        val homeKeys = if (flag == Constants.FLAG_LAUNCH_APP && prefs.hideHomeApps) viewModel.getHomeKeys() else emptySet()
        val (homeApps, listApps) = (if (showWorkApps) workApps else personalApps).partition { isOnHomeScreen(it, homeKeys) }
        val combined = listApps.toMutableList()
        adapter.homeApps = homeApps
        adapter.otherListApps = if (showWorkApps) personalApps else workApps
        adapter.listUser = if (showWorkApps && workProfile != null) workProfile else Process.myUserHandle()
        adapter.isListPaused = showWorkApps && viewModel.workProfilePaused.value == true

        if (flag == Constants.FLAG_LAUNCH_APP && currentPrivateSpaceAvailable && !showWorkApps) {
            combined.add(AppModel.PrivateSpaceHeader(isLocked = currentPrivateSpaceLocked))
            if (!currentPrivateSpaceLocked) {
                currentPrivateSpaceApps?.let { combined.addAll(it) }
            }
        }

        if (!showWorkApps) combined.addAll(0, getNeighbourShortcuts())

        adapter.setAppList(combined)
        if (!binding.search.query.isNullOrBlank()) adapter.filter.filter(binding.search.query)
        updateProfileBar(hasWorkApps)
    }

    private fun isOnHomeScreen(app: AppModel, homeKeys: Set<String>): Boolean = when (app) {
        is AppModel.App -> homeKey(app.appPackage, app.activityClassName, app.user.toString()) in homeKeys
        is AppModel.PinnedShortcut -> app.identity in homeKeys
        else -> false
    }

    private fun updateProfileBar(hasWorkApps: Boolean) = with(binding) {
        // The settings button makes the bar useful without a work profile as well
        val isAppList = flag == Constants.FLAG_LAUNCH_APP
        profileBar.isVisible = hasWorkApps || isAppList
        openSettings.isVisible = isAppList
        profilePersonal.isVisible = hasWorkApps
        profileWork.isVisible = hasWorkApps
        profilePersonal.alpha = if (showWorkApps) 0.5f else 1f
        profileWork.alpha = if (showWorkApps) 1f else 0.5f
        val paused = viewModel.workProfilePaused.value == true
        profilePause.isVisible = showWorkApps && flag == Constants.FLAG_LAUNCH_APP && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        profilePause.setText(if (paused) R.string.work_resume else R.string.work_pause)
    }

    // There are only two lists, so a swipe to either side brings up the other one
    private fun initSwipe() {
        val detector = GestureDetector(requireContext(), object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(start: MotionEvent?, end: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (start == null || !binding.profileWork.isVisible) return false
                val distanceX = abs(end.x - start.x)
                val distanceY = abs(end.y - start.y)
                if (distanceX < MIN_SWIPE_DP.dpToPx() || distanceX < 2 * distanceY) return false
                showProfile(!showWorkApps)
                return true
            }
        })
        binding.recyclerView.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            // True takes the touch away from the app below the finger, so the swipe doesn't open it
            override fun onInterceptTouchEvent(view: RecyclerView, event: MotionEvent): Boolean =
                detector.onTouchEvent(event)
        })
    }

    private fun showProfile(work: Boolean) {
        if (showWorkApps == work) return
        showWorkApps = work
        if (!binding.search.query.isNullOrEmpty()) binding.search.setQuery("", false)
        updateCombinedAppList()
        binding.recyclerView.scrollToPosition(0)
    }

    private fun initClickListeners() {
        binding.addPairApp.setOnClickListener { choosePairApp() }
        binding.clearApp.setOnClickListener {
            prefs.clearHomeApp(flag)
            viewModel.refreshHome(true)
            closeDrawer()
        }
        binding.profilePersonal.setOnClickListener { showProfile(work = false) }
        binding.profileWork.setOnClickListener { showProfile(work = true) }
        binding.profilePause.setOnClickListener { viewModel.toggleWorkProfile() }
        binding.openSettings.setOnClickListener {
            binding.search.hideKeyboard()
            findNavController().navigate(R.id.action_appListFragment_to_settingsFragment2)
        }
        binding.appRename.setOnClickListener {
            val name = binding.search.query.toString().trim()
            if (name.isEmpty()) {
                requireContext().showToast(getString(R.string.type_a_new_app_name_first))
                binding.search.showKeyboard()
                return@setOnClickListener
            }

            if (flag in Constants.HOME_LOCATIONS)
                prefs.setAppName(flag, name)
            closeDrawer()
        }
    }

    private fun getRecyclerViewOnScrollListener(): RecyclerView.OnScrollListener {
        return object : RecyclerView.OnScrollListener() {

            var onTop = false

            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                super.onScrollStateChanged(recyclerView, newState)
                when (newState) {

                    RecyclerView.SCROLL_STATE_DRAGGING -> {
                        onTop = !recyclerView.canScrollVertically(-1)
                        if (onTop)
                            binding.search.hideKeyboard()
                    }

                    RecyclerView.SCROLL_STATE_IDLE -> {
                        if (!recyclerView.canScrollVertically(1))
                            binding.search.hideKeyboard()
                        else if (!recyclerView.canScrollVertically(-1))
                            if (!onTop && isRemoving.not())
                                binding.search.showKeyboard(prefs.autoShowKeyboard)
                    }
                }
            }
        }
    }

    // Pops only the drawer. A plain popBackStack() from a late overscroll frame could pop the
    // home screen too, leaving a drawer that auto-launch and back can't close (#766)
    private fun closeDrawer() = findNavController().popBackStack(R.id.appListFragment, true)

    override fun onStart() {
        super.onStart()
        cachedIsCjkKeyboard = null
        binding.search.showKeyboard(prefs.autoShowKeyboard)
    }

    override fun onStop() {
        binding.search.hideKeyboard()
        super.onStop()
    }

    override fun onDestroyView() {
        binding.recyclerView.removeCallbacks(updateList)
        super.onDestroyView()
        searchTextView = null
        _binding = null
    }
}
