package io.arraylabs.caltrainwidget.data

import android.content.Context
import io.arraylabs.caltrainwidget.schedule.Gtfs
import io.arraylabs.caltrainwidget.schedule.ScheduleIndex
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

object GtfsStore {
    private const val FEED_URL = "https://data.trilliumtransit.com/gtfs/caltrain-ca-us/caltrain-ca-us.zip"

    @Volatile
    private var cached: ScheduleIndex? = null

    @Volatile
    private var stamp: Long = Long.MIN_VALUE

    fun index(context: Context): ScheduleIndex {
        val downloaded = File(context.filesDir, "gtfs/trips.txt")
        val stampNow = if (downloaded.exists()) downloaded.lastModified() else 0L
        val hit = cached
        if (hit != null && stamp == stampNow) return hit
        synchronized(this) {
            val again = cached
            if (again != null && stamp == stampNow) return again
            val parsed = if (downloaded.exists()) {
                Gtfs.parse(downloaded.parentFile!!)
            } else {
                Gtfs.parse(readAssets(context))
            }
            cached = parsed
            stamp = stampNow
            return parsed
        }
    }

    fun refresh(context: Context) {
        val connection = URL(FEED_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "CaltrainWidget/1.0")
        connection.instanceFollowRedirects = true
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                error("Schedule download failed (${connection.responseCode})")
            }
            val staging = File(context.cacheDir, "gtfs-staging").apply {
                deleteRecursively()
                mkdirs()
            }
            connection.inputStream.use { input ->
                ZipInputStream(input).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val name = File(entry.name).name
                        if (name !in Gtfs.files) continue
                        File(staging, name).outputStream().use { output -> zip.copyTo(output) }
                    }
                }
            }
            check(File(staging, "trips.txt").exists()) { "Downloaded schedule was incomplete" }
            check(File(staging, "stop_times.txt").exists()) { "Downloaded schedule was incomplete" }
            val temp = File(context.filesDir, "gtfs-tmp").apply { deleteRecursively() }
            staging.copyRecursively(temp)
            val dest = File(context.filesDir, "gtfs")
            dest.deleteRecursively()
            check(temp.renameTo(dest)) { "Couldn't save the schedule" }
            staging.deleteRecursively()
            synchronized(this) {
                cached = null
                stamp = Long.MIN_VALUE
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun readAssets(context: Context): Map<String, String> {
        return Gtfs.files.associateWith { name ->
            context.assets.open("gtfs/$name").bufferedReader().use { it.readText() }
        }
    }
}
