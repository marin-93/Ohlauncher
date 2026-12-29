package app.olauncher.helper

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

private const val RECENT_MS = 30 * 60_000L
private const val SEARCH_TIMEOUT_MS = 10_000L

fun Context.hasLocationPermission(): Boolean =
    checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/**
 * Approximate latitude and longitude, about 1 km precise. Null if the phone doesn't know where it is.
 * With [fresh], a location that another app has just asked for isn't good enough.
 */
@SuppressLint("MissingPermission")
suspend fun getApproximateLocation(context: Context, fresh: Boolean = false): Pair<String, String>? {
    if (!context.hasLocationPermission()) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    // Networks are precise enough for the weather and need far less power than GPS
    val providers = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
    }.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }

    val known = (providers + LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
    // Another app has often just asked for it
    if (!fresh && known != null && System.currentTimeMillis() - known.time < RECENT_MS) return known.rounded()

    val current = providers.firstOrNull()?.let { requestLocation(context, manager, it) }
    // An old one may be from before the journey, but versions before Android 11 have nothing better
    return (current ?: known.takeIf { Build.VERSION.SDK_INT < Build.VERSION_CODES.R })?.rounded()
}

@SuppressLint("MissingPermission")
private suspend fun requestLocation(context: Context, manager: LocationManager, provider: String): Location? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    return withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            try {
                manager.getCurrentLocation(provider, signal, context.mainExecutor) { location ->
                    if (continuation.isActive) continuation.resume(location)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }
}

private fun Location.rounded(): Pair<String, String> = roundCoordinates(latitude, longitude)

fun roundCoordinates(latitude: Double, longitude: Double): Pair<String, String> =
    String.format(Locale.ROOT, "%.2f", latitude) to String.format(Locale.ROOT, "%.2f", longitude)
