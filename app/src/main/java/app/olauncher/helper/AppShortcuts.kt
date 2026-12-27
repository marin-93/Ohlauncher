package app.olauncher.helper

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.annotation.RequiresApi
import app.olauncher.R
import app.olauncher.data.AppModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

private const val MAX_APP_SHORTCUTS = 5

/** The shortcuts an app offers on long press, in the order the app asks for. */
fun getAppShortcuts(context: Context, packageName: String, user: UserHandle): List<ShortcutInfo> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return emptyList()
    return try {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        // Only the default launcher may read shortcuts
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(packageName)
            setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
            )
        }
        launcherApps.getShortcuts(query, user).orEmpty()
            .filter { it.isEnabled }
            .sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank }))
            .take(MAX_APP_SHORTCUTS)
    } catch (e: Exception) {
        // Thrown while the profile is paused or locked
        e.printStackTrace()
        emptyList()
    }
}

@RequiresApi(Build.VERSION_CODES.N_MR1)
fun startAppShortcut(context: Context, shortcut: ShortcutInfo): Boolean {
    return try {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        launcherApps.startShortcut(shortcut, null, null)
        true
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}

/** Adds the shortcut to the app list, keeping the ones already pinned for this app. */
@RequiresApi(Build.VERSION_CODES.N_MR1)
fun pinAppShortcut(context: Context, shortcut: ShortcutInfo): Boolean {
    return try {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val query = LauncherApps.ShortcutQuery().apply {
            setPackage(shortcut.`package`)
            setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        }
        val pinned = launcherApps.getShortcuts(query, shortcut.userHandle).orEmpty().map { it.id }
        launcherApps.pinShortcuts(shortcut.`package`, (pinned + shortcut.id).distinct(), shortcut.userHandle)
        true
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}

/**
 * Shortcuts that have to be set up first, e.g. a Drive scan into a chosen folder or a
 * call to a chosen contact. Other launchers list these among the 1x1 widgets.
 */
suspend fun getShortcutSetups(context: Context): List<AppModel.ShortcutSetup> = withContext(Dispatchers.IO) {
    val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    val link = AppModel.ShortcutSetup(
        appLabel = context.getString(R.string.custom_link),
        appPackage = context.packageName,
        activityInfo = null,
        user = Process.myUserHandle(),
    )
    val setups = userManager.userProfiles
        .filterNot { isPrivateSpaceProfile(context, it) }
        .flatMap { profile ->
            try {
                launcherApps.getShortcutConfigActivityList(null, profile).map { info ->
                    AppModel.ShortcutSetup(
                        appLabel = shortcutSetupLabel(
                            app = info.applicationInfo.loadLabel(context.packageManager).toString(),
                            shortcut = info.label.toString(),
                        ),
                        appPackage = info.applicationInfo.packageName,
                        activityInfo = info,
                        user = profile,
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
                emptyList()
            }
        }
        .sortedWith(compareBy(Collator.getInstance()) { it.appLabel })
    listOf(link) + setups
}

/** "Kontakte: Direktwahl", but just "Google Drive-Scan" where the app is already named. */
fun shortcutSetupLabel(app: String, shortcut: String): String =
    if (shortcut.contains(app, ignoreCase = true)) shortcut else "$app: $shortcut"

/**
 * Pins a link as a shortcut of this launcher, so it behaves like the ones from other apps.
 * Returns false if no app on this phone can open it.
 */
fun pinLink(context: Context, name: String, link: String): Boolean {
    val address = if (link.contains(":")) link else "https://$link"
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(address)).addCategory(Intent.CATEGORY_BROWSABLE)
    if (intent.resolveActivity(context.packageManager) == null) return false
    return try {
        val shortcut = ShortcutInfo.Builder(context, "link-" + System.currentTimeMillis())
            .setShortLabel(name)
            .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()
        context.getSystemService(ShortcutManager::class.java).requestPinShortcut(shortcut, null)
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}
