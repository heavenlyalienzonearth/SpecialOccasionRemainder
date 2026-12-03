package com.specialoccasion.reminder.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionManager @Inject constructor(
    @ApplicationContext context: Context
) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "special_occasion_secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveSession(token: String, userId: Int, userName: String, userEmail: String) {
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putInt(KEY_USER_ID, userId)
            .putString(KEY_USER_NAME, userName)
            .putString(KEY_USER_EMAIL, userEmail)
            .apply()
    }

    fun getToken(): String? = prefs.getString(KEY_TOKEN, null)

    fun getUserId(): Int = prefs.getInt(KEY_USER_ID, -1)

    fun getUserName(): String = prefs.getString(KEY_USER_NAME, "User") ?: "User"

    fun getUserEmail(): String? = prefs.getString(KEY_USER_EMAIL, null)

    fun isLoggedIn(): Boolean = !getToken().isNullOrBlank()

    fun hideEvent(eventId: Int) {
        val key = hiddenEventsKey()
        val current = prefs.getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
        current.add(eventId.toString())
        prefs.edit().putStringSet(key, current).apply()
    }

    fun getHiddenEventIds(): Set<Int> {
        val raw = prefs.getStringSet(hiddenEventsKey(), emptySet()) ?: emptySet()
        return raw.mapNotNull { it.toIntOrNull() }.toSet()
    }

    private fun hiddenEventsKey(): String = "hidden_events_${getUserId()}"

    fun getTrackingIntervalMinutes(): Int =
        prefs.getInt(KEY_TRACKING_INTERVAL_MIN, DEFAULT_TRACKING_INTERVAL_MINUTES).coerceAtLeast(1)

    fun setTrackingIntervalMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_TRACKING_INTERVAL_MIN, minutes.coerceAtLeast(1)).apply()
    }

    fun isTrackingEnabled(): Boolean = prefs.getBoolean(KEY_TRACKING_ENABLED, true)

    fun setTrackingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TRACKING_ENABLED, enabled).apply()
    }

    fun getLastSentCoordinates(): Pair<Double, Double>? {
        val latStr = prefs.getString("${KEY_LAST_LAT}_${getUserId()}", null)
        val lngStr = prefs.getString("${KEY_LAST_LNG}_${getUserId()}", null)
        val lat = latStr?.toDoubleOrNull() ?: return null
        val lng = lngStr?.toDoubleOrNull() ?: return null
        return lat to lng
    }

    fun saveLastSentCoordinates(latitude: Double, longitude: Double) {
        prefs.edit()
            .putString("${KEY_LAST_LAT}_${getUserId()}", latitude.toString())
            .putString("${KEY_LAST_LNG}_${getUserId()}", longitude.toString())
            .apply()
    }

    fun clearSession() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val KEY_TOKEN = "jwt_token"
        const val KEY_USER_ID = "user_id"
        const val KEY_USER_NAME = "user_name"
        const val KEY_USER_EMAIL = "user_email"
        const val KEY_TRACKING_INTERVAL_MIN = "tracking_interval_min"
        const val KEY_TRACKING_ENABLED = "tracking_enabled"
        const val KEY_LAST_LAT = "last_lat"
        const val KEY_LAST_LNG = "last_lng"
        const val DEFAULT_TRACKING_INTERVAL_MINUTES = 2
    }
}
