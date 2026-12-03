package com.specialoccasion.reminder.location

import android.annotation.SuppressLint
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.specialoccasion.reminder.data.local.SessionManager
import com.specialoccasion.reminder.data.repository.OccasionRepository
import com.specialoccasion.reminder.ui.locations.LocationsActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.inject.Inject
import kotlin.coroutines.resume

@AndroidEntryPoint
class LocationTrackingService : Service() {

    @Inject lateinit var repository: OccasionRepository
    @Inject lateinit var sessionManager: SessionManager

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            if (location.hasAccuracy() && location.accuracy > MAX_ACCURACY_METERS) {
                Log.d("LocationTracking", "Skipping low-accuracy fix: ${location.accuracy}m")
                return
            }
            pushLocation(location.latitude, location.longitude)
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking()
            return START_NOT_STICKY
        }

        if (!sessionManager.isLoggedIn() || !sessionManager.isTrackingEnabled()) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, buildNotification())
        }
        startLocationUpdates()
        return START_STICKY
    }

    private fun startLocationUpdates() {
        val hasFine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            stopSelf()
            return
        }

        val intervalMs = sessionManager.getTrackingIntervalMinutes() * 60_000L
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(intervalMs)
            .setGranularity(Granularity.GRANULARITY_FINE)
            .setWaitForAccurateLocation(true)
            .setMaxUpdateAgeMillis(15_000L)
            .build()

        // Run a short high-accuracy burst to lock onto the most precise GPS/Wi-Fi fix (ignoring 500m+ cell-tower guesses)
        captureBestInitialLocation()

        fusedLocationClient.removeLocationUpdates(locationCallback)
        fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
    }

    private fun captureBestInitialLocation() {
        val burstRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_500L)
            .setMinUpdateIntervalMillis(1_000L)
            .setGranularity(Granularity.GRANULARITY_FINE)
            .setWaitForAccurateLocation(false)
            .setMaxUpdateAgeMillis(0L)
            .setMaxUpdates(5)
            .setDurationMillis(8_000L)
            .build()

        var bestFix: Location? = null
        var pushed = false

        val burstCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                val acc = if (loc.hasAccuracy()) loc.accuracy else Float.MAX_VALUE
                Log.d("LocationTracking", "Burst fix: ${loc.latitude}, ${loc.longitude} (accuracy=${acc}m)")

                if (bestFix == null || acc < (bestFix?.accuracy ?: Float.MAX_VALUE)) {
                    bestFix = loc
                }
                if (!pushed && acc <= TARGET_ACCURACY_METERS) {
                    pushed = true
                    fusedLocationClient.removeLocationUpdates(this)
                    pushLocation(loc.latitude, loc.longitude)
                }
            }
        }

        fusedLocationClient.requestLocationUpdates(burstRequest, burstCallback, Looper.getMainLooper())

        // After 8.5s, push the best fix we got (rejecting >150m coarse cell-tower guesses)
        android.os.Handler(Looper.getMainLooper()).postDelayed({
            fusedLocationClient.removeLocationUpdates(burstCallback)
            val chosen = bestFix
            if (!pushed && chosen != null && (!chosen.hasAccuracy() || chosen.accuracy <= INITIAL_MAX_ACCURACY_METERS)) {
                pushed = true
                pushLocation(chosen.latitude, chosen.longitude)
            }
        }, 8_500L)
    }

    private fun pushLocation(latitude: Double, longitude: Double) {
        serviceScope.launch {
            val placeName = resolvePlaceName(latitude, longitude)
            val result = repository.recordLocationIfMoved(latitude, longitude, placeName)
            Log.d("LocationTracking", "pushLocation($latitude, $longitude -> $placeName): $result")
        }
    }

    private suspend fun resolvePlaceName(latitude: Double, longitude: Double): String {
        val fallback = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)

        // 1. Prefer Google Geocoder's exact formatted address (strip any leading Plus Code)
        resolveGoogleAddressLine(latitude, longitude)?.let { return it }

        // 2. Fallback to OpenStreetMap Nominatim if Google Geocoder is unavailable
        val nominatimParts = resolveViaNominatimParts(latitude, longitude)
            .map { it.trim() }
            .filter { it.isNotBlank() && !isPlusCode(it) }
            .distinctBy { it.lowercase(Locale.getDefault()) }

        return if (nominatimParts.isNotEmpty()) {
            nominatimParts.take(4).joinToString(", ")
        } else {
            fallback
        }
    }

    private suspend fun resolveGoogleAddressLine(latitude: Double, longitude: Double): String? {
        val geocoder = Geocoder(this, Locale.getDefault())
        if (!Geocoder.isPresent()) return null

        return try {
            val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(latitude, longitude, 1) { list ->
                        if (cont.isActive) cont.resume(list)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1).orEmpty()
            }
            val addr = addresses.firstOrNull() ?: return null
            val rawLine = addr.getAddressLine(0)
                ?.replace(PLUS_CODE_PREFIX_REGEX, "")
                ?.trim()
                ?.removeSuffix(", India")
                ?.trim()
            if (!rawLine.isNullOrBlank()) return rawLine

            val parts = listOfNotNull(
                addr.premises?.takeIf { it.isNotBlank() && !isPlusCode(it) },
                addr.featureName?.takeIf {
                    it.isNotBlank() &&
                        !isPlusCode(it) &&
                        it != addr.subThoroughfare &&
                        it != addr.thoroughfare
                },
                addr.thoroughfare?.takeIf { it.isNotBlank() && !isPlusCode(it) },
                addr.subLocality?.takeIf { it.isNotBlank() && !isPlusCode(it) },
                addr.locality?.takeIf { it.isNotBlank() },
                addr.postalCode?.takeIf { it.isNotBlank() }
            ).distinct()
            if (parts.isNotEmpty()) parts.joinToString(", ") else null
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveViaNominatimParts(latitude: Double, longitude: Double): List<String> {
        return try {
            val url = URL(
                String.format(
                    Locale.US,
                    "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=%.6f&lon=%.6f&zoom=18&addressdetails=1",
                    latitude,
                    longitude
                )
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", "SpecialOccasionReminder/1.0")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val addressObj = json.optJSONObject("address") ?: return emptyList()

            listOfNotNull(
                json.optString("name").takeIf { it.isNotBlank() && !isPlusCode(it) },
                addressObj.optString("building").takeIf { it.isNotBlank() },
                addressObj.optString("amenity").takeIf { it.isNotBlank() },
                addressObj.optString("office").takeIf { it.isNotBlank() },
                addressObj.optString("residential").takeIf { it.isNotBlank() },
                addressObj.optString("road").takeIf { it.isNotBlank() },
                addressObj.optString("neighbourhood").takeIf { it.isNotBlank() },
                addressObj.optString("suburb").takeIf { it.isNotBlank() },
                (addressObj.optString("city").takeIf { it.isNotBlank() }
                    ?: addressObj.optString("town").takeIf { it.isNotBlank() }
                    ?: addressObj.optString("village").takeIf { it.isNotBlank() }),
                addressObj.optString("postcode").takeIf { it.isNotBlank() }
            )
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun isPlusCode(text: String): Boolean = PLUS_CODE_REGEX.matches(text.trim())

    private fun stopTracking() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Location Tracking",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Tracks visited places when you move"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }

        val openIntent = Intent(this, LocationsActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val intervalMin = sessionManager.getTrackingIntervalMinutes()
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Location Tracking Active")
            .setContentText("Recording visited places every $intervalMin min when you move")
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "location_tracking_channel"
        private const val NOTIFICATION_ID = 3001
        private const val TARGET_ACCURACY_METERS = 10f
        private const val MAX_ACCURACY_METERS = 10f
        private const val INITIAL_MAX_ACCURACY_METERS = 10f
        private val PLUS_CODE_REGEX = Regex("^[23456789CFGHJMPQRVWX]{4,8}\\+[23456789CFGHJMPQRVWX]{2,4}$", RegexOption.IGNORE_CASE)
        private val PLUS_CODE_PREFIX_REGEX = Regex("^[23456789CFGHJMPQRVWX]{4,8}\\+[23456789CFGHJMPQRVWX]{2,4}[,\\s]*", RegexOption.IGNORE_CASE)
        const val ACTION_START = "com.specialoccasion.reminder.action.START_TRACKING"
        const val ACTION_STOP = "com.specialoccasion.reminder.action.STOP_TRACKING"

        fun start(context: Context) {
            val intent = Intent(context, LocationTrackingService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, LocationTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
