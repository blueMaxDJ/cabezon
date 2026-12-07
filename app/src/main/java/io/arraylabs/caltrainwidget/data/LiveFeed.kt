package io.arraylabs.caltrainwidget.data

import io.arraylabs.caltrainwidget.schedule.LiveCall
import io.arraylabs.caltrainwidget.schedule.parseLiveCalls
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant

object LiveFeed {
    private const val SAN_FRANCISCO = "https://www.caltrain.com/gtfs/stops/san_francisco/predictions"
    private const val REDWOOD_CITY = "https://www.caltrain.com/gtfs/stops/redwood_city/predictions"

    @Volatile
    private var cached: List<LiveCall>? = null

    @Volatile
    private var fetchedAt: Instant = Instant.EPOCH

    fun calls(now: Instant = Instant.now()): List<LiveCall> {
        val hit = cached
        if (hit != null && Duration.between(fetchedAt, now) < Duration.ofSeconds(45)) return hit
        return try {
            val fresh = parseLiveCalls(http(SAN_FRANCISCO)) + parseLiveCalls(http(REDWOOD_CITY))
            cached = fresh
            fetchedAt = now
            fresh
        } catch (error: Exception) {
            if (hit != null && Duration.between(fetchedAt, now) < Duration.ofMinutes(5)) hit else emptyList()
        }
    }

    private fun http(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        connection.setRequestProperty("User-Agent", "CaltrainWidget/1.0")
        connection.instanceFollowRedirects = true
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) error("Live predictions failed (${connection.responseCode})")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
