package app.olauncher.helper

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Build
import android.os.UserHandle
import android.os.UserManager
import androidx.annotation.RequiresApi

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
fun getConfigurableShortcuts(context: Context): List<LauncherActivityInfo> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return emptyList()
    val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    return userManager.userProfiles
        .filterNot { isPrivateSpaceProfile(context, it) }
        .flatMap { profile ->
            try {
                launcherApps.getShortcutConfigActivityList(null, profile)
            } catch (e: Exception) {
                e.printStackTrace()
                emptyList()
            }
        }
        .sortedBy { it.label.toString().lowercase() }
}
