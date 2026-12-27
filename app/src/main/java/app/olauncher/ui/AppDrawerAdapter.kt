package app.olauncher.ui

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.os.Build
import android.os.UserHandle
import android.view.LayoutInflater
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Filter
import android.widget.Filterable
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import app.olauncher.R
import app.olauncher.data.AppModel
import app.olauncher.data.Constants
import app.olauncher.databinding.AdapterAppDrawerBinding
import app.olauncher.databinding.AdapterAppMenuBinding
import app.olauncher.databinding.AdapterAppRenameBinding
import app.olauncher.databinding.AdapterContactBinding
import app.olauncher.databinding.AdapterPrivateSpaceHeaderBinding
import app.olauncher.databinding.AdapterShortcutBinding
import app.olauncher.helper.WHATSAPP_PACKAGE
import app.olauncher.helper.appLabelMatches
import app.olauncher.helper.contactMatches
import app.olauncher.helper.dialNumber
import app.olauncher.helper.getAppShortcuts
import app.olauncher.helper.hideKeyboard
import app.olauncher.helper.indexLetter
import app.olauncher.helper.isPackageInstalled
import app.olauncher.helper.isSystemApp
import app.olauncher.helper.openContact
import app.olauncher.helper.openWhatsAppChat
import app.olauncher.helper.showKeyboard
import app.olauncher.helper.showPopupMenu
import app.olauncher.helper.writeSms

class AppDrawerAdapter(
    private var flag: Int,
    private val appLabelGravity: Int,
    private val appClickListener: (AppModel) -> Unit,
    private val appInfoListener: (AppModel) -> Unit,
    private val appDeleteListener: (AppModel) -> Unit,
    private val appHideListener: (AppModel, Int) -> Unit,
    private val appRenameListener: (AppModel, String) -> Unit,
    private val privateSpaceToggleListener: () -> Unit = {},
    private val privateSpaceSettingsListener: () -> Unit = {},
    private val shortcutClickListener: (ShortcutInfo) -> Unit = {},
    private val shortcutPinListener: (ShortcutInfo) -> Unit = {},
    private val contactOpenedListener: () -> Unit = {},
) : ListAdapter<AppModel, RecyclerView.ViewHolder>(DIFF_CALLBACK), Filterable {

    companion object {
        const val VIEW_TYPE_APP = 0
        const val VIEW_TYPE_PRIVATE_HEADER = 1
        const val VIEW_TYPE_CONTACT = 2

        private const val MAX_CONTACTS = 8

        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<AppModel>() {
            override fun areItemsTheSame(oldItem: AppModel, newItem: AppModel): Boolean = when {
                oldItem is AppModel.App && newItem is AppModel.App ->
                    oldItem.appPackage == newItem.appPackage && oldItem.user == newItem.user

                oldItem is AppModel.PinnedShortcut && newItem is AppModel.PinnedShortcut ->
                    oldItem.identity == newItem.identity

                oldItem is AppModel.PrivateSpaceHeader && newItem is AppModel.PrivateSpaceHeader -> true

                oldItem is AppModel.AppShortcut && newItem is AppModel.AppShortcut ->
                    oldItem.shortcut.id == newItem.shortcut.id

                oldItem is AppModel.ShortcutSetup && newItem is AppModel.ShortcutSetup -> oldItem == newItem

                oldItem is AppModel.Contact && newItem is AppModel.Contact ->
                    oldItem.contactId == newItem.contactId

                else -> false
            }

            override fun areContentsTheSame(oldItem: AppModel, newItem: AppModel): Boolean =
                oldItem == newItem
        }
    }

    private var autoLaunch = true
    private var autoLaunchedQuery: String? = null
    var allowAutoLaunch = true
    private val appFilter = createAppFilter()
    private val myUserHandle = android.os.Process.myUserHandle()

    var appsList: MutableList<AppModel> = mutableListOf()
    var appFilteredList: MutableList<AppModel> = mutableListOf()

    /** Apps of the list that isn't shown, searched only when the shown one has no match */
    var otherListApps: List<AppModel> = emptyList()
    var contacts: List<AppModel.Contact> = emptyList()

    /** The profile whose list is shown; only apps from other profiles get the dot */
    var listUser: UserHandle = myUserHandle

    /** Paused work apps are shown dimmed */
    var isListPaused = false

    // The contact whose actions are shown
    private var openContactId: Long? = null

    override fun getItemViewType(position: Int): Int {
        return when (currentList.getOrNull(position)) {
            is AppModel.PrivateSpaceHeader -> VIEW_TYPE_PRIVATE_HEADER
            is AppModel.Contact -> VIEW_TYPE_CONTACT
            else -> VIEW_TYPE_APP
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_PRIVATE_HEADER -> PrivateSpaceHeaderViewHolder(
                AdapterPrivateSpaceHeaderBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )

            VIEW_TYPE_CONTACT -> ContactViewHolder(
                AdapterContactBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )

            else -> ViewHolder(
                AdapterAppDrawerBinding.inflate(
                    LayoutInflater.from(parent.context),
                    parent,
                    false
                )
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        try {
            // Not appFilteredList, which is already the next list while the shown one is still being replaced
            val appModel = currentList.getOrNull(position) ?: return
            when (holder) {
                is PrivateSpaceHeaderViewHolder -> {
                    holder.bind(
                        appLabelGravity,
                        privateSpaceToggleListener,
                        privateSpaceSettingsListener,
                    )
                }

                is ContactViewHolder -> {
                    val contact = appModel as? AppModel.Contact ?: return
                    holder.bind(
                        appLabelGravity,
                        contact,
                        isOpen = contact.contactId == openContactId,
                        clickListener = { toggleContact(contact) },
                        openedListener = contactOpenedListener,
                    )
                }

                is ViewHolder -> holder.bind(
                    flag,
                    appLabelGravity,
                    listUser,
                    isListPaused && appModel.user == listUser,
                    appModel,
                    appClickListener,
                    appDeleteListener,
                    appInfoListener,
                    appHideListener,
                    appRenameListener,
                    shortcutClickListener,
                    shortcutPinListener,
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun getFilter(): Filter = this.appFilter

    private fun createAppFilter(): Filter {
        return object : Filter() {
            override fun performFiltering(charSearch: CharSequence?): FilterResults {
                autoLaunch = allowAutoLaunch && (charSearch?.startsWith(" ")?.not() ?: true)

                val appFilteredList = if (charSearch.isNullOrBlank()) appsList else {
                    val matches = findApps(appsList, charSearch)
                        .ifEmpty { findApps(otherListApps, charSearch) }
                        .toMutableList()
                    contacts.asSequence()
                        .filter { contactMatches(it.searchKeys, charSearch) }
                        .take(MAX_CONTACTS)
                        .toCollection(matches)
                    matches
                }

                val filterResults = FilterResults()
                filterResults.values = appFilteredList
                return filterResults
            }

            @Suppress("UNCHECKED_CAST")
            override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
                results?.values?.let {
                    val items = it as MutableList<AppModel>
                    appFilteredList = items
                    submitList(appFilteredList) {
                        autoLaunch(constraint?.toString())
                    }
                }
            }
        }
    }

    private fun findApps(apps: List<AppModel>, query: CharSequence): List<AppModel> = apps.filter { app ->
        app !is AppModel.PrivateSpaceHeader && appLabelMatches(app.appLabel, query)
    }

    private fun toggleContact(contact: AppModel.Contact) {
        val previous = openContactId
        openContactId = if (previous == contact.contactId) null else contact.contactId
        currentList.forEachIndexed { index, item ->
            if (item is AppModel.Contact && (item.contactId == previous || item.contactId == openContactId))
                notifyItemChanged(index)
        }
    }

    private fun autoLaunch(query: String?) {
        // App list refreshes re-run the current query, so launch only once until it changes
        if (query == autoLaunchedQuery) return
        autoLaunchedQuery = null
        try {
            if (itemCount == 1
                && autoLaunch
                && flag == Constants.FLAG_LAUNCH_APP
                && appFilteredList.isNotEmpty()
                && appFilteredList[0] !is AppModel.PrivateSpaceHeader
                // Skip the empty bottom-padding item, left alone when the app list is empty
                && appFilteredList[0].appPackage.isNotEmpty()
            ) {
                autoLaunchedQuery = query
                appClickListener(appFilteredList[0])
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setAppList(appsList: MutableList<AppModel>) {
        // Add empty app for bottom padding in recyclerview and assign to list
        appsList.add(
            AppModel.App(
                appLabel = "",
                key = null,
                appPackage = "",
                activityClassName = "",
                isNew = false,
                user = android.os.Process.myUserHandle()
            )
        )
        this.appsList = appsList
        this.appFilteredList = appsList
        submitList(appsList)
    }

    fun launchFirstInList() {
        val first = appFilteredList.firstOrNull { it !is AppModel.PrivateSpaceHeader && it.appPackage.isNotEmpty() }
        if (first != null) {
            appClickListener(first)
            return
        }
        val contact = appFilteredList.firstOrNull { it is AppModel.Contact } as? AppModel.Contact ?: return
        if (contact.contactId != openContactId) toggleContact(contact)
    }

    /** Letters of the full list with the position of their first app. Private Space apps aren't indexed. */
    fun getLetterPositions(): Map<String, Int> {
        val positions = LinkedHashMap<String, Int>()
        for ((index, app) in appsList.withIndex()) {
            if (app is AppModel.PrivateSpaceHeader) break
            if (app.appPackage.isEmpty() || app is AppModel.AppShortcut) continue
            positions.getOrPut(indexLetter(app.appLabel)) { index }
        }
        return positions
    }

    class PrivateSpaceHeaderViewHolder(private val binding: AdapterPrivateSpaceHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(
            appLabelGravity: Int,
            toggleListener: () -> Unit,
            settingsListener: () -> Unit,
        ) = with(binding) {
            privateSpaceTitle.gravity = appLabelGravity
            privateSpaceTitle.setOnClickListener { toggleListener() }
            privateSpaceTitle.setOnLongClickListener {
                settingsListener()
                true
            }
        }
    }

    class ContactViewHolder(private val binding: AdapterContactBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(
            appLabelGravity: Int,
            contact: AppModel.Contact,
            isOpen: Boolean,
            clickListener: () -> Unit,
            openedListener: () -> Unit,
        ) = with(binding) {
            val context = root.context
            contactName.text = contact.appLabel
            contactName.gravity = appLabelGravity
            contactName.setOnClickListener { clickListener() }
            contactActions.isVisible = isOpen

            val hasNumber = contact.numbers.isNotEmpty()
            contactCall.isVisible = hasNumber
            contactSms.isVisible = hasNumber
            contactWhatsApp.isVisible =
                contact.chats.isNotEmpty() || (hasNumber && context.isPackageInstalled(WHATSAPP_PACKAGE))

            contactCall.setOnClickListener { view ->
                choose(view, contact.numbers, { it.label }) {
                    context.dialNumber(it.number)
                    openedListener()
                }
            }
            contactSms.setOnClickListener { view ->
                choose(view, contact.numbers, { it.label }) {
                    context.writeSms(it.number)
                    openedListener()
                }
            }
            contactWhatsApp.setOnClickListener { view ->
                if (contact.chats.isNotEmpty())
                    choose(view, contact.chats, { it.label }) {
                        context.openWhatsAppChat(it)
                        openedListener()
                    }
                else
                    choose(view, contact.numbers, { it.label }) {
                        context.openWhatsAppChat(it.number)
                        openedListener()
                    }
            }
            contactInfo.setOnClickListener {
                context.openContact(contact)
                openedListener()
            }
        }

        /** Asks which one only if there is more than one. */
        private fun <T> choose(anchor: View, options: List<T>, label: (T) -> String, onChosen: (T) -> Unit) {
            if (options.size == 1) {
                onChosen(options.first())
                return
            }
            anchor.showPopupMenu(
                configure = { menu ->
                    options.forEachIndexed { index, option -> menu.add(Menu.NONE, index, index, label(option)) }
                }
            ) { item -> onChosen(options[item.itemId]) }
        }
    }

    class ViewHolder(private val binding: AdapterAppDrawerBinding) :
        RecyclerView.ViewHolder(binding.root) {

        // Hardly any row ever opens its menu, so the views are only built once one does
        private var menu: AdapterAppMenuBinding? = null
        private var rename: AdapterAppRenameBinding? = null

        private fun requireMenu(): AdapterAppMenuBinding =
            menu ?: AdapterAppMenuBinding.bind(binding.menuStub.inflate()).also { menu = it }

        private fun requireRename(): AdapterAppRenameBinding =
            rename ?: AdapterAppRenameBinding.bind(binding.renameStub.inflate()).also { rename = it }

        private fun showTitleOnly() {
            binding.shortcutsLayout.removeAllViews()
            menu?.root?.visibility = View.GONE
            rename?.root?.visibility = View.GONE
            binding.appTitle.visibility = View.VISIBLE
        }

        fun bind(
            flag: Int,
            appLabelGravity: Int,
            listUser: UserHandle,
            isPaused: Boolean,
            appModel: AppModel,
            clickListener: (AppModel) -> Unit,
            appDeleteListener: (AppModel) -> Unit,
            appInfoListener: (AppModel) -> Unit,
            appHideListener: (AppModel, Int) -> Unit,
            appRenameListener: (AppModel, String) -> Unit,
            shortcutClickListener: (ShortcutInfo) -> Unit,
            shortcutPinListener: (ShortcutInfo) -> Unit,
        ) = with(binding) {
            showTitleOnly()

            // Show indicators in title based on app type and state
            appTitle.text = if (appModel.isNew) "${appModel.appLabel} ✦" else appModel.appLabel
            appTitle.gravity = appLabelGravity
            appTitle.alpha = if (isPaused) 0.5f else 1f
            otherProfileIndicator.isVisible = appModel.user != listUser && appModel.appPackage.isNotEmpty()

            appTitle.setOnClickListener { clickListener(appModel) }
            appTitle.setOnLongClickListener {
                val hasMenu = appModel is AppModel.App || appModel is AppModel.PinnedShortcut
                if (hasMenu && appModel.appPackage.isNotEmpty()) {
                    showMenu(flag, appModel, appDeleteListener, appInfoListener, appHideListener, appRenameListener)
                    if (appModel is AppModel.App && flag != Constants.FLAG_HIDDEN_APPS)
                        showShortcuts(appModel, appLabelGravity, shortcutClickListener, shortcutPinListener)
                }
                true
            }
        }

        private fun showMenu(
            flag: Int,
            appModel: AppModel,
            appDeleteListener: (AppModel) -> Unit,
            appInfoListener: (AppModel) -> Unit,
            appHideListener: (AppModel, Int) -> Unit,
            appRenameListener: (AppModel, String) -> Unit,
        ) = with(requireMenu()) {
            val isShortcut = appModel is AppModel.PinnedShortcut
            val canDelete = isShortcut || !root.context.isSystemApp(appModel.appPackage, appModel.user)
            appDelete.alpha = if (canDelete) 1.0f else 0.5f
            appDelete.setText(if (isShortcut) R.string.remove else R.string.delete)
            appHide.alpha = if (isShortcut) 0.5f else 1.0f
            appHide.setText(if (flag == Constants.FLAG_HIDDEN_APPS) R.string.adapter_show else R.string.adapter_hide)
            // Only allow renaming non hidden apps
            appRename.isVisible = flag != Constants.FLAG_HIDDEN_APPS

            appDelete.setOnClickListener { appDeleteListener(appModel) }
            appInfo.setOnClickListener { appInfoListener(appModel) }
            appHide.setOnClickListener { appHideListener(appModel, bindingAdapterPosition) }
            appRename.setOnClickListener { showRename(appModel, appRenameListener) }
            appMenuClose.setOnClickListener { showTitleOnly() }

            binding.appTitle.visibility = View.INVISIBLE
            root.visibility = View.VISIBLE
        }

        private fun showRename(
            appModel: AppModel,
            appRenameListener: (AppModel, String) -> Unit,
        ) = with(requireRename()) {
            showTitleOnly()
            binding.appTitle.visibility = View.INVISIBLE
            root.visibility = View.VISIBLE

            // An empty field gives the app its own name back
            val originalName = getAppName(root.context, appModel.appPackage, appModel.user)
            fun save() {
                etAppRename.hideKeyboard()
                val newName = etAppRename.text.toString().trim()
                appRenameListener(appModel, newName.ifEmpty { originalName })
                showTitleOnly()
            }

            etAppRename.hint = originalName
            etAppRename.imeOptions = EditorInfo.IME_ACTION_DONE
            etAppRename.setText(appModel.appLabel)
            etAppRename.setSelectAllOnFocus(true)
            etAppRename.setOnEditorActionListener { _, actionCode, _ ->
                val isDone = actionCode == EditorInfo.IME_ACTION_DONE
                if (isDone) save()
                isDone
            }
            tvSaveRename.setOnClickListener { save() }
            appRenameClose.setOnClickListener {
                etAppRename.hideKeyboard()
                showTitleOnly()
            }
            etAppRename.showKeyboard()
        }

        private fun showShortcuts(
            app: AppModel.App,
            appLabelGravity: Int,
            clickListener: (ShortcutInfo) -> Unit,
            pinListener: (ShortcutInfo) -> Unit,
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
            val layout = binding.shortcutsLayout
            layout.removeAllViews()
            getAppShortcuts(layout.context, app.appPackage, app.user).forEach { shortcut ->
                val label = shortcut.shortLabel ?: shortcut.longLabel ?: return@forEach
                AdapterShortcutBinding.inflate(LayoutInflater.from(layout.context), layout, true).shortcutTitle.apply {
                    text = label
                    gravity = appLabelGravity
                    setOnClickListener { clickListener(shortcut) }
                    setOnLongClickListener {
                        pinListener(shortcut)
                        true
                    }
                }
            }
            // The last app in view opens its shortcuts below the edge of the screen
            itemView.post { itemView.requestRectangleOnScreen(Rect(0, 0, itemView.width, itemView.height)) }
        }

        private fun getAppName(context: Context, appPackage: String, user: UserHandle): String {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            return try {
                val activityList = launcherApps.getActivityList(appPackage, user)
                if (activityList.isNotEmpty()) {
                    activityList.first().label.toString()
                } else {
                    val packageManager = context.packageManager
                    packageManager.getApplicationLabel(
                        packageManager.getApplicationInfo(appPackage, 0)
                    ).toString()
                }
            } catch (_: Exception) {
                "" // As a fallback, display an empty string.
            }
        }
    }
}
