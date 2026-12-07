package io.arraylabs.caltrainwidget.data

import android.util.Log
import io.arraylabs.caltrainwidget.schedule.LiveCall
import io.arraylabs.caltrainwidget.schedule.parseLiveCalls
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

data class LiveSnapshot(
    val calls: List<LiveCall>,
    val failed: Boolean,
)

object LiveFeed {
    private const val SAN_FRANCISCO = "https://www.caltrain.com/gtfs/stops/san_francisco/predictions"
    private const val REDWOOD_CITY = "https://www.caltrain.com/gtfs/stops/redwood_city/predictions"
    private const val THREAD = "caltrain-live"

    private val fetcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, THREAD).apply { isDaemon = true }
    }

    @Volatile
    private var cached: List<LiveCall>? = null

    @Volatile
    private var fetchedAt: Instant = Instant.EPOCH

    @Volatile
    private var inFlight: Future<LiveSnapshot>? = null

    fun calls(now: Instant = Instant.now()): LiveSnapshot {
        val recent = freshEnough(now)
        if (recent != null && Duration.between(fetchedAt, now) < Duration.ofSeconds(45)) {
            return LiveSnapshot(recent, failed = false)
        }
        val flight = synchronized(this) {
            inFlight ?: fetcher.submit<LiveSnapshot> { load(now) }.also { inFlight = it }
        }
        return try {
            flight.get(20, TimeUnit.SECONDS)
        } catch (error: Exception) {
            Log.w("CaltrainWidget", "Live predictions failed: ${error.javaClass.simpleName}: ${error.message}")
            freshEnough(now)?.let { LiveSnapshot(it, failed = false) } ?: LiveSnapshot(emptyList(), failed = true)
        } finally {
            synchronized(this) {
                if (inFlight == flight) inFlight = null
            }
        }
    }

    private fun load(now: Instant): LiveSnapshot {
        val recent = freshEnough(now)
        if (recent != null && Duration.between(fetchedAt, now) < Duration.ofSeconds(45)) {
            return LiveSnapshot(recent, failed = false)
        }
        var last = "unknown"
        repeat(8) { attempt ->
            try {
                val fresh = parseLiveCalls(http(SAN_FRANCISCO)) + parseLiveCalls(http(REDWOOD_CITY))
                cached = fresh
                fetchedAt = now
                Log.i("CaltrainWidget", "Live predictions ${fresh.size}")
                return LiveSnapshot(fresh, failed = false)
            } catch (error: Exception) {
                last = "${error.javaClass.simpleName}: ${error.message}"
                Log.w("CaltrainWidget", "Live predictions failed: $last")
                if (attempt < 7) Thread.sleep(1_000)
            }
        }
        val fallback = freshEnough(now)
        return if (fallback != null) LiveSnapshot(fallback, failed = false) else LiveSnapshot(emptyList(), failed = true).also {
            Log.w("CaltrainWidget", "Live predictions unavailable: $last")
        }
    }

    private fun freshEnough(now: Instant): List<LiveCall>? {
        val hit = cached ?: return null
        return hit.takeIf { Duration.between(fetchedAt, now) < Duration.ofMinutes(5) }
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
