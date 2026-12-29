package app.olauncher.helper

import android.content.Context
import android.os.Process
import app.olauncher.data.Prefs
import org.json.JSONArray
import org.json.JSONObject

/** Saves all launcher settings as JSON and reads them back. */
object Backup {
    private const val APP = "ohlauncher"
    private const val VERSION = 1

    // User ids differ between phones, so apps are stored as personal or work instead
    private const val PERSONAL = "@personal@"
    private const val WORK = "@work@"

    // Only meaningful on the phone they were written on
    private val skippedKeys = setOf(
        "FIRST_OPEN",
        "FIRST_OPEN_TIME",
        "FIRST_SETTINGS_OPEN",
        "LAUNCHER_RECREATE_TIMESTAMP",
        "SCREEN_TIME_LAST_UPDATED",
        "SCREEN_TIME_DAY",
        "SCREEN_TIME_UNTIL",
        "SCREEN_TIME_TOTAL",
        "WEATHER_TEMPERATURE",
        "WEATHER_CODE",
        "WEATHER_IS_DAY",
        "WEATHER_LAST_UPDATED",
        "LOCATION_UPDATED",
        "LOCATION_COUNTRY",
    )

    // The weather of the two places is stored under the same names with their number added
    private fun isSkipped(key: String) = key in skippedKeys || key.replace(Regex("_[12]$"), "") in skippedKeys

    fun create(context: Context): String {
        val personalUser = Process.myUserHandle().toString()
        val workUser = getWorkProfile(context)?.toString()
        return encode(Prefs(context).raw.all) { text ->
            val withoutPersonal = text.replace(personalUser, PERSONAL)
            if (workUser == null) withoutPersonal else withoutPersonal.replace(workUser, WORK)
        }
    }

    /** Replaces all settings. Returns false, changing nothing, if the text isn't a valid backup. */
    fun restore(context: Context, json: String): Boolean {
        val personalUser = Process.myUserHandle().toString()
        val workUser = getWorkProfile(context)?.toString()
        val settings = decode(json) { text ->
            val withPersonal = text.replace(PERSONAL, personalUser)
            if (workUser == null) withPersonal else withPersonal.replace(WORK, workUser)
        } ?: return false

        val prefs = Prefs(context).raw
        val editor = prefs.edit()
        prefs.all.keys.filterNot { isSkipped(it) }.forEach { editor.remove(it) }
        // The places may be different ones now, so the last weather no longer applies
        listOf("WEATHER_LAST_UPDATED", "WEATHER_LAST_UPDATED_1", "WEATHER_LAST_UPDATED_2").forEach { editor.remove(it) }
        settings.forEach { (key, value) ->
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is String -> editor.putString(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        return editor.commit()
    }

    fun encode(settings: Map<String, *>, mapText: (String) -> String): String {
        val entries = JSONObject()
        settings.filterKeys { !isSkipped(it) }.toSortedMap().forEach { (key, value) ->
            val entry = JSONObject()
            when (value) {
                is Boolean -> entry.put("type", "boolean").put("value", value)
                is Int -> entry.put("type", "int").put("value", value)
                is Long -> entry.put("type", "long").put("value", value)
                is Float -> entry.put("type", "float").put("value", value.toString())
                is String -> entry.put("type", "string").put("value", mapText(value))
                is Set<*> -> entry.put("type", "set")
                    .put("value", JSONArray(value.filterIsInstance<String>().sorted().map(mapText)))

                else -> return@forEach
            }
            entries.put(mapText(key), entry)
        }
        return JSONObject().put("app", APP).put("version", VERSION).put("settings", entries).toString(2)
    }

    fun decode(json: String, mapText: (String) -> String): Map<String, Any>? {
        return try {
            val root = JSONObject(json)
            if (root.getString("app") != APP || root.getInt("version") > VERSION) return null
            val entries = root.getJSONObject("settings")
            val settings = LinkedHashMap<String, Any>()
            for (key in entries.keys()) {
                if (isSkipped(key)) continue
                val entry = entries.getJSONObject(key)
                settings[mapText(key)] = when (entry.getString("type")) {
                    "boolean" -> entry.getBoolean("value")
                    "int" -> entry.getInt("value")
                    "long" -> entry.getLong("value")
                    "float" -> entry.getString("value").toFloat()
                    "string" -> mapText(entry.getString("value"))
                    "set" -> entry.getJSONArray("value").let { array ->
                        (0 until array.length()).map { mapText(array.getString(it)) }.toSet()
                    }

                    else -> return null
                }
            }
            settings
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
