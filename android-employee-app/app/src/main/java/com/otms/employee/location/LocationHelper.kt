package com.otms.employee.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.*

data class GpsReading(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double
)

object LocationHelper {

    @SuppressLint("MissingPermission")
    suspend fun getCurrentGps(context: Context): GpsReading? {
        val fused = runCatching { fetchFusedLocation(context) }.getOrNull()
        if (fused != null) return fused
        return fetchBestLastKnown(context)
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFusedLocation(context: Context): GpsReading? =
        suspendCancellableCoroutine { cont ->
            val client = LocationServices.getFusedLocationProviderClient(context)
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        cont.resume(GpsReading(loc.latitude, loc.longitude, loc.accuracy.toDouble()))
                    } else {
                        client.lastLocation.addOnSuccessListener { last ->
                            if (last != null) {
                                cont.resume(GpsReading(last.latitude, last.longitude, last.accuracy.toDouble()))
                            } else {
                                cont.resume(null)
                            }
                        }.addOnFailureListener { cont.resume(null) }
                    }
                }
                .addOnFailureListener { cont.resume(null) }
        }

    @SuppressLint("MissingPermission")
    private fun fetchBestLastKnown(context: Context): GpsReading? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        var best: Location? = null
        for (provider in lm.getProviders(true)) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            if (best == null || loc.accuracy < best.accuracy) {
                best = loc
            }
        }
        return best?.let { GpsReading(it.latitude, it.longitude, it.accuracy.toDouble()) }
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2.0) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2.0)
        return r * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
    }
}
