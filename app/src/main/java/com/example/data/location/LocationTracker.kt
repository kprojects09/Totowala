package com.example.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DeviceGpsState(
    val permissionGranted: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Double = 0.0,
    val lastUpdatedMs: Long = 0L,
    val trackingActive: Boolean = false,
    val errorMessage: String? = null
)

class LocationTracker(context: Context) {
    private val appContext = context.applicationContext
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)

    private val _gpsState = MutableStateFlow(
        DeviceGpsState(permissionGranted = hasLocationPermission())
    )
    val gpsState: StateFlow<DeviceGpsState> = _gpsState.asStateFlow()

    private var activeCallback: LocationCallback? = null

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun refreshPermissionState() {
        val granted = hasLocationPermission()
        _gpsState.value = _gpsState.value.copy(
            permissionGranted = granted,
            errorMessage = if (granted) null else _gpsState.value.errorMessage
        )
    }

    @SuppressLint("MissingPermission")
    fun requestSingleFix(onLocationReceived: ((Double, Double, Double) -> Unit)? = null) {
        if (!hasLocationPermission()) {
            _gpsState.value = _gpsState.value.copy(
                permissionGranted = false,
                errorMessage = "GPS permission denied"
            )
            return
        }
        _gpsState.value = _gpsState.value.copy(permissionGranted = true, errorMessage = null)
        fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { location ->
                if (location != null) {
                    val acc = location.accuracy.toDouble()
                    _gpsState.value = _gpsState.value.copy(
                        permissionGranted = true,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        accuracyMeters = acc,
                        lastUpdatedMs = System.currentTimeMillis(),
                        errorMessage = null
                    )
                    onLocationReceived?.invoke(location.latitude, location.longitude, acc)
                } else {
                    fusedClient.lastLocation.addOnSuccessListener { last ->
                        if (last != null) {
                            val acc = last.accuracy.toDouble()
                            _gpsState.value = _gpsState.value.copy(
                                permissionGranted = true,
                                latitude = last.latitude,
                                longitude = last.longitude,
                                accuracyMeters = acc,
                                lastUpdatedMs = System.currentTimeMillis(),
                                errorMessage = null
                            )
                            onLocationReceived?.invoke(last.latitude, last.longitude, acc)
                        } else {
                            _gpsState.value = _gpsState.value.copy(
                                errorMessage = "GPS fix unavailable right now"
                            )
                        }
                    }
                }
            }
            .addOnFailureListener { err ->
                _gpsState.value = _gpsState.value.copy(
                    errorMessage = err.localizedMessage ?: "Location unavailable"
                )
            }
    }

    @SuppressLint("MissingPermission")
    fun startLiveUpdates(
        intervalMs: Long = 8_000L,
        onUpdate: (Double, Double, Double) -> Unit
    ) {
        if (!hasLocationPermission()) {
            _gpsState.value = _gpsState.value.copy(
                permissionGranted = false,
                trackingActive = false,
                errorMessage = "GPS permission required to go online"
            )
            return
        }
        stopLiveUpdates()
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(4_000L)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val acc = loc.accuracy.toDouble()
                _gpsState.value = _gpsState.value.copy(
                    permissionGranted = true,
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    accuracyMeters = acc,
                    lastUpdatedMs = System.currentTimeMillis(),
                    trackingActive = true,
                    errorMessage = null
                )
                onUpdate(loc.latitude, loc.longitude, acc)
            }
        }
        activeCallback = callback
        _gpsState.value = _gpsState.value.copy(permissionGranted = true, trackingActive = true, errorMessage = null)
        fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        requestSingleFix(onUpdate)
    }

    fun stopLiveUpdates() {
        activeCallback?.let { fusedClient.removeLocationUpdates(it) }
        activeCallback = null
        _gpsState.value = _gpsState.value.copy(trackingActive = false)
    }
}
