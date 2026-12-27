package app.olauncher.helper

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager

private const val USER_TYPE_MANAGED = "android.os.usertype.profile.MANAGED"

/** The work profile, or null if the phone has none. */
fun getWorkProfile(context: Context): UserHandle? {
    return try {
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        userManager.userProfiles.firstOrNull { it != Process.myUserHandle() && isWorkProfile(context, it) }
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

private fun isWorkProfile(context: Context, user: UserHandle): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
        val userType = try {
            val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            launcherApps.getLauncherUserInfo(user)?.userType
        } catch (_: Exception) {
            null
        }
        if (userType != null) return userType == USER_TYPE_MANAGED
    }
    // Android 14 and older don't tell work profiles from cloned apps, so any second profile counts
    return !isPrivateSpaceProfile(context, user)
}

fun isProfilePaused(context: Context, user: UserHandle): Boolean {
    return try {
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        userManager.isQuietModeEnabled(user)
    } catch (_: Exception) {
        false
    }
}

/**
 * Pauses or resumes all work apps. Android only allows this for the default launcher.
 * Returns false if the request was refused.
 */
fun setProfilePaused(context: Context, user: UserHandle, paused: Boolean): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
    return try {
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        userManager.requestQuietModeEnabled(paused, user)
        // The result is false while Android asks for the work profile's own PIN, which isn't a refusal
        true
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}
