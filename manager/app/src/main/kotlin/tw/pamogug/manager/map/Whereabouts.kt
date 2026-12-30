package tw.pamogug.manager.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import tw.pamogug.manager.report.Fix
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Where the phone is, only between [start] and [stop]. Nothing of it is kept or sent. */
class Whereabouts(private val context: Context) {
    private val manager = context.getSystemService(LocationManager::class.java)
    var fix by mutableStateOf<Fix?>(null)
        private set
    private val listener = LocationListener { fix = Fix(it.latitude, it.longitude, it.accuracy.roundToInt()) }

    val allowed get() = PERMISSIONS.any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    val on get() = manager.isLocationEnabled

    @SuppressLint("MissingPermission") // asked by [allowed]
    fun start() {
        stop()
        if (!allowed) return
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).firstOrNull { it in manager.allProviders } ?: return
        val request = LocationRequest.Builder(1000).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()
        try {
            manager.requestLocationUpdates(provider, request, context.mainExecutor, listener)
        } catch (_: SecurityException) {
            // Only the rough position was allowed, and this provider does not give that.
        }
    }

    fun stop() = manager.removeUpdates(listener)

    companion object {
        val PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    }
}

private const val EARTH = 6_371_000.0

fun metres(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    fun half(degrees: Double) = sin(degrees * PI / 360).pow(2)
    return 2 * EARTH * asin(sqrt(half(lat2 - lat1) + cos(lat1 * PI / 180) * cos(lat2 * PI / 180) * half(lng2 - lng1)))
}

/** Which of the eight winds, north first and then with the clock. */
fun wind(degrees: Int) = Math.floorMod((degrees / 45.0).roundToInt(), 8)
