package com.heksas.skonis.cloud

import android.content.Context
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

internal class ExplorePreferences(context: Context) {
    private val preferences = context.getSharedPreferences("explore_city", Context.MODE_PRIVATE)
    val city: String? get() = preferences.getString("city", null)
    val automatic: Boolean get() = preferences.getBoolean("automatic", true)
    fun select(city: String, automatic: Boolean) {
        preferences.edit().putString("city", city).putBoolean("automatic", automatic).apply()
    }
}

/** Find the city without storing or publishing the coordinates. */
@Suppress("DEPRECATION")
internal suspend fun cityForCoordinates(context: Context, latitude: Double, longitude: Double): String? =
    withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        Geocoder(context.applicationContext, Locale.ENGLISH).getFromLocation(latitude, longitude, 1)
            ?.firstOrNull()?.locality?.trim()?.takeIf { it.isNotEmpty() }
    }
