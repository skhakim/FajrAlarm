package com.fajralarm.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat

/** Coarse location with the platform LocationManager only: no Google Play Services needed. */
object LocationHelper {
    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Calls [onResult] on the main thread with a fresh fix, else the freshest last-known one, else null. */
    @SuppressLint("MissingPermission")
    fun refresh(ctx: Context, onResult: (Place?) -> Unit) {
        if (!hasPermission(ctx)) return onResult(null)
        val lm = ctx.getSystemService(LocationManager::class.java)
        val last: Location? = runCatching {
            lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
        }.getOrNull()
        val provider = when {
            runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) -> LocationManager.NETWORK_PROVIDER
            runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) -> LocationManager.GPS_PROVIDER
            else -> null
        } ?: return onResult(last?.toPlace())
        try {
            val noCancel: android.os.CancellationSignal? = null // typed null picks the platform overload
            LocationManagerCompat.getCurrentLocation(
                lm, provider, noCancel, ContextCompat.getMainExecutor(ctx),
                androidx.core.util.Consumer<Location?> { loc -> onResult((loc ?: last)?.toPlace()) },
            )
        } catch (_: SecurityException) { // e.g. GPS provider with only coarse permission
            onResult(last?.toPlace())
        }
    }

    private fun Location.toPlace() = Place(latitude, longitude)
}
