package dev.procam.media

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock

/** Keeps a recent position while location tagging is on (only while the camera is in front). */
class LocationTracker(private val ctx: Context, private val onFix: (Location?) -> Unit) {
    private val lm: LocationManager? = ctx.getSystemService(LocationManager::class.java)
    private var running = false
    private var best: Location? = null

    private val listener = LocationListener { l -> offer(l) }

    fun hasPermission(): Boolean =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun start() {
        val m = lm ?: return
        if (running || !hasPermission()) return
        running = true
        val providers = buildList {
            if (m.allProviders.contains(LocationManager.FUSED_PROVIDER)) add(LocationManager.FUSED_PROVIDER)
            else {
                if (m.allProviders.contains(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
                if (m.allProviders.contains(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
            }
        }
        for (p in providers) {
            try { m.getLastKnownLocation(p)?.let { offer(it) } } catch (_: Throwable) {}
            try { m.requestLocationUpdates(p, 5_000L, 5f, listener, Looper.getMainLooper()) } catch (_: Throwable) {}
        }
    }

    fun stop() {
        if (!running) return
        running = false
        try { lm?.removeUpdates(listener) } catch (_: Throwable) {}
        best = null
        onFix(null)
    }

    private fun offer(l: Location) {
        if (!LocationMath.fresh(l.elapsedRealtimeNanos, SystemClock.elapsedRealtimeNanos())) return
        val b = best
        if (b == null || LocationMath.better(l.elapsedRealtimeNanos, l.accuracy, b.elapsedRealtimeNanos, b.accuracy)) {
            best = l
            onFix(l)
        }
    }
}

/** Choice between fixes (unit tested). */
object LocationMath {
    /** Fixes older than 10 minutes are not written into photos. */
    fun fresh(fixNs: Long, nowNs: Long): Boolean = nowNs - fixNs < 10 * 60 * 1_000_000_000L

    /** A newer fix wins once it is 15 s newer, or right away when it is at least as accurate. */
    fun better(newNs: Long, newAcc: Float, oldNs: Long, oldAcc: Float): Boolean =
        newNs - oldNs > 15_000_000_000L || (newNs >= oldNs && newAcc <= oldAcc)
}
