package app.olauncher.data

fun shortcutIdentity(packageName: String, shortcutId: String, user: String): String =
    "shortcut:${packageName.length}:$packageName${shortcutId.length}:$shortcutId${user.length}:$user"

/** Tells apps on the home screen from others. Some apps have several entries in the list, so the package isn't enough. */
fun homeKey(packageName: String, activityClassName: String?, user: String): String =
    "$packageName|${activityClassName.orEmpty()}|$user"
