package app.olauncher.data

import android.content.pm.LauncherActivityInfo
import android.content.pm.ShortcutInfo
import android.os.UserHandle
import java.text.CollationKey

sealed class AppModel : Comparable<AppModel> {
    abstract val appLabel: String
    abstract val key: CollationKey?
    abstract val appPackage: String
    abstract val user: UserHandle
    abstract val isNew: Boolean

    data class App(
        override val appLabel: String,
        override val key: CollationKey?,
        override val appPackage: String,
        val activityClassName: String?,
        override val isNew: Boolean = false,
        override val user: UserHandle,
    ) : AppModel()

    data class PinnedShortcut(
        override val appLabel: String,
        override val key: CollationKey?,
        override val appPackage: String,
        val shortcutId: String,
        override val isNew: Boolean = false,
        override val user: UserHandle,
    ) : AppModel() {
        val identity: String
            get() = shortcutIdentity(appPackage, shortcutId, user.toString())
    }

    data class PrivateSpaceHeader(
        val isLocked: Boolean = true,
        override val user: UserHandle = android.os.Process.myUserHandle(),
    ) : AppModel() {
        override val appLabel: String = ""
        override val key: CollationKey? = null
        override val appPackage: String = ""
        override val isNew: Boolean = false
    }

    data class Contact(
        override val appLabel: String,
        val contactId: Long,
        val lookupKey: String,
        val numbers: List<ContactNumber>,
        val chats: List<WhatsAppChat>,
        /** The name from each of its words on, prepared once so that typing stays fast */
        val searchKeys: List<String>,
        override val user: UserHandle = android.os.Process.myUserHandle(),
    ) : AppModel() {
        override val key: CollationKey? = null
        override val appPackage: String = ""
        override val isNew: Boolean = false
    }

    /** A shortcut that still has to be set up. Without [activityInfo] it is a link typed in by hand. */
    data class ShortcutSetup(
        override val appLabel: String,
        override val appPackage: String,
        val activityInfo: LauncherActivityInfo?,
        override val user: UserHandle,
    ) : AppModel() {
        override val key: CollationKey? = null
        override val isNew: Boolean = false
    }

    /** One of the shortcuts an app offers, listed on its own while choosing what goes next to that app. */
    data class AppShortcut(
        override val appLabel: String,
        val shortcut: ShortcutInfo,
    ) : AppModel() {
        override val key: CollationKey? = null
        override val appPackage: String = shortcut.`package`
        override val user: UserHandle = shortcut.userHandle
        override val isNew: Boolean = false
    }

    override fun compareTo(other: AppModel): Int = when {
        key != null && other.key != null -> key!!.compareTo(other.key)
        else -> appLabel.compareTo(other.appLabel, true)
    }
}

/** [label] is for choosing between several numbers, e.g. "Mobil: 079 123 45 67". */
data class ContactNumber(val number: String, val label: String)

data class WhatsAppChat(val dataId: Long, val label: String)
