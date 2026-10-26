package com.dicoding.gunungkerinci.util

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicBoolean

/** Meminta pengukuran GPS baru; tidak mengambil koordinat lama dari cache sistem. */
internal object ReportLocationProvider {
    @SuppressLint("MissingPermission")
    suspend fun find(context: Context): Location? = suspendCancellableCoroutine { continuation ->
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val handler = Handler(Looper.getMainLooper())
        val startedAt = SystemClock.elapsedRealtimeNanos()
        val done = AtomicBoolean(false)
        lateinit var listener: LocationListener
        lateinit var timeout: Runnable
        fun cleanup() {
            handler.removeCallbacks(timeout)
            runCatching { manager.removeUpdates(listener) }
        }
        fun finish(location: Location?) {
            if (done.compareAndSet(false, true)) {
                cleanup()
                if (continuation.isActive) continuation.resumeWith(Result.success(location))
            }
        }
        listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (location.elapsedRealtimeNanos >= startedAt &&
                    location.latitude.isFinite() && location.latitude in -90.0..90.0 &&
                    location.longitude.isFinite() && location.longitude in -180.0..180.0) finish(location)
            }
            override fun onProviderDisabled(provider: String) { finish(null) }
            override fun onProviderEnabled(provider: String) = Unit
            @Deprecated("Deprecated in Android")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        timeout = Runnable { finish(null) }
        continuation.invokeOnCancellation {
            done.set(true)
            cleanup()
        }
        try {
            if (!continuation.isActive) return@suspendCancellableCoroutine
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, listener, Looper.getMainLooper())
            handler.postDelayed(timeout, 30_000L)
        } catch (_: SecurityException) {
            finish(null)
        } catch (_: IllegalArgumentException) {
            finish(null)
        }
    }
}
