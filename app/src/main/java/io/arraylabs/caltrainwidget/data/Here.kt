package io.arraylabs.caltrainwidget.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import io.arraylabs.caltrainwidget.schedule.Station
import io.arraylabs.caltrainwidget.schedule.Stations
import io.arraylabs.caltrainwidget.schedule.nearestStation
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

object Here {
    private const val PREFS = "station"
    private const val DEPART = "depart"
    private const val FIX_TIME = "fix_time"

    fun canLocate(context: Context): Boolean =
        granted(context, Manifest.permission.ACCESS_COARSE_LOCATION) ||
            granted(context, Manifest.permission.ACCESS_FINE_LOCATION)

    fun allowsBackground(context: Context): Boolean =
        granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    fun boarding(context: Context, fresh: Boolean, fallback: Station): Station {
        val saved = Stations.byId[prefs(context).getString(DEPART, null)] ?: fallback
        val savedTime = prefs(context).getLong(FIX_TIME, Long.MIN_VALUE)
        if (!canLocate(context)) return saved
        val location = runCatching { if (fresh) currentLocation(context) else lastKnown(context) }.getOrNull()
        if (location != null && location.time >= savedTime) {
            val nearest = nearestStation(location.latitude, location.longitude)
            prefs(context).edit()
                .putString(DEPART, nearest.id)
                .putLong(FIX_TIME, location.time)
                .commit()
            return nearest
        }
        return saved
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun currentLocation(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
            ?: return lastKnown(context)
        val signal = CancellationSignal()
        val latch = CountDownLatch(1)
        val holder = AtomicReference<Location?>()
        manager.getCurrentLocation(provider, signal, context.mainExecutor) { location ->
            holder.set(location)
            latch.countDown()
        }
        if (!latch.await(8, TimeUnit.SECONDS)) signal.cancel()
        return holder.get() ?: lastKnown(context)
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        return listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
        ).mapNotNull { provider ->
            runCatching {
                if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
            }.getOrNull()
        }.maxByOrNull { it.time }
    }
}
