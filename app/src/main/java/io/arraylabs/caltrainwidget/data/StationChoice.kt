package io.arraylabs.caltrainwidget.data

import android.content.Context
import io.arraylabs.caltrainwidget.schedule.Station
import io.arraylabs.caltrainwidget.schedule.Stations

object StationChoice {
    private const val PREFS = "station"
    private const val FIRST = "station_a"
    private const val SECOND = "station_b"

    fun load(context: Context): Pair<Station, Station>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val first = Stations.byId[prefs.getString(FIRST, null)] ?: return null
        val second = Stations.byId[prefs.getString(SECOND, null)] ?: return null
        if (first.id == second.id) return null
        return first to second
    }

    fun save(context: Context, first: Station, second: Station) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(FIRST, first.id)
            .putString(SECOND, second.id)
            .commit()
    }
}
