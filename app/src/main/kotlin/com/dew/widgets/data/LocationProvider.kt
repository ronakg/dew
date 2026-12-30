package com.dew.widgets.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs

data class Coordinates(
    val latitude: Double,
    val longitude: Double
)

interface LocationSource {
    fun hasCoarseLocationPermission(): Boolean
    fun hasBackgroundLocationPermission(): Boolean
    suspend fun getBestAvailableLocation(): Coordinates?
    suspend fun reverseGeocodeLabel(latitude: Double, longitude: Double): String
}

class LocationProvider(private val context: Context) : LocationSource {

    override fun hasCoarseLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun hasBackgroundLocationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return hasCoarseLocationPermission()
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    override suspend fun getBestAvailableLocation(): Coordinates? {
        if (!hasCoarseLocationPermission()) return null

        val fusedClient = LocationServices.getFusedLocationProviderClient(context)

        // 1. Try cached lastLocation first (fast, zero-battery, reliable in background).
        val lastKnown: Location? = try {
            withTimeoutOrNull(3_000L) { fusedClient.lastLocation.await() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

        if (lastKnown != null) {
            return Coordinates(lastKnown.latitude, lastKnown.longitude)
        }

        // 2. Fallback to a single balanced-accuracy current location fix with strict timeout.
        val cts = CancellationTokenSource()
        return try {
            val fresh: Location? = try {
                withTimeoutOrNull(8_000L) {
                    fusedClient.getCurrentLocation(
                        Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                        cts.token
                    ).await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            fresh?.let { Coordinates(it.latitude, it.longitude) }
        } finally {
            cts.cancel()
        }
    }

    override suspend fun reverseGeocodeLabel(latitude: Double, longitude: Double): String =
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) {
                return@withContext formatCoordinatesFallback(latitude, longitude)
            }
            val geocoder = Geocoder(context, Locale.US)
            val address: Address? = try {
                withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        suspendCancellableCoroutine<Address?> { cont ->
                            geocoder.getFromLocation(
                                latitude,
                                longitude,
                                1,
                                object : Geocoder.GeocodeListener {
                                    override fun onGeocode(addresses: MutableList<Address>) {
                                        if (cont.isActive) cont.resume(addresses.firstOrNull())
                                    }

                                    override fun onError(errorMessage: String?) {
                                        if (cont.isActive) cont.resume(null)
                                    }
                                }
                            )
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }

            if (address != null) {
                val city = address.locality
                    ?: address.subAdminArea
                    ?: address.featureName
                    ?: address.adminArea
                formatLocationLabel(city, address.adminArea, address.countryCode)
                    ?: formatCoordinatesFallback(latitude, longitude)
            } else {
                formatCoordinatesFallback(latitude, longitude)
            }
        }

    private fun formatCoordinatesFallback(lat: Double, lon: Double): String {
        val ns = if (lat >= 0) "N" else "S"
        val ew = if (lon >= 0) "E" else "W"
        return String.format(Locale.US, "%.2f°%s, %.2f°%s", abs(lat), ns, abs(lon), ew)
    }

    companion object {
        private const val GEOCODE_TIMEOUT_MS = 4_000L
    }
}
