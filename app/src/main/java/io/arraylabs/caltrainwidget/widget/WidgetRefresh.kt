package io.arraylabs.caltrainwidget.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.arraylabs.caltrainwidget.data.BoardLoader
import io.arraylabs.caltrainwidget.data.GtfsStore
import io.arraylabs.caltrainwidget.schedule.Board
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

object WidgetRefresh {
    private const val ACTION = "io.arraylabs.caltrainwidget.REFRESH"

    suspend fun refresh(context: Context) {
        val widget = CaltrainWidget()
        val ids = GlanceAppWidgetManager(context).getGlanceIds(CaltrainWidget::class.java)
        for (id in ids) {
            widget.update(context, id)
        }
        schedule(context)
    }

    fun schedule(context: Context) {
        val board = runCatching { BoardLoader.load(context) }.getOrNull()
        val trigger = nextTrigger(board, Instant.now())
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context)
        val whenMs = trigger.toEpochMilli()
        val exact = Build.VERSION.SDK_INT < 31 || alarm.canScheduleExactAlarms()
        if (exact) {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pending)
        } else {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMs, pending)
        }
    }

    fun ensureFeedRefresh(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val once = OneTimeWorkRequestBuilder<GtfsRefreshWorker>()
            .setConstraints(constraints)
            .build()
        val daily = PeriodicWorkRequestBuilder<GtfsRefreshWorker>(1, TimeUnit.DAYS)
            .setConstraints(constraints)
            .build()
        val work = WorkManager.getInstance(context)
        work.enqueueUniqueWork("gtfs-refresh-now", ExistingWorkPolicy.KEEP, once)
        work.enqueueUniquePeriodicWork("gtfs-refresh", ExistingPeriodicWorkPolicy.KEEP, daily)
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, RefreshReceiver::class.java).setAction(ACTION)
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

fun nextTrigger(board: Board?, now: Instant): Instant {
    val departures = listOfNotNull(board?.south?.depart, board?.north?.depart).filter { it.isAfter(now) }
    val nearest = departures.minOrNull()
    val until = nearest?.let { Duration.between(now, it) }
    val live = board?.south?.live == true || board?.north?.live == true
    val wait = when {
        until == null -> Duration.ofMinutes(15)
        live && until < Duration.ofHours(3) -> Duration.ofMinutes(1)
        until < Duration.ofMinutes(45) -> Duration.ofMinutes(1)
        until < Duration.ofHours(3) -> Duration.ofMinutes(5)
        else -> Duration.ofMinutes(15)
    }
    val periodic = now.plus(wait)
    val rollover = nearest?.plusSeconds(15)
    val chosen = if (rollover != null && rollover.isBefore(periodic)) rollover else periodic
    val earliest = now.plusSeconds(15)
    return if (chosen.isBefore(earliest)) earliest else chosen
}

class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WidgetRefresh.refresh(context.applicationContext)
            } catch (error: Exception) {
                Log.w("CaltrainWidget", "Refresh failed", error)
            } finally {
                pending.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WidgetRefresh.refresh(appContext)
                WidgetRefresh.ensureFeedRefresh(appContext)
            } catch (error: Exception) {
                Log.w("CaltrainWidget", "Boot refresh failed", error)
            } finally {
                pending.finish()
            }
        }
    }
}

class GtfsRefreshWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            GtfsStore.refresh(applicationContext)
            WidgetRefresh.refresh(applicationContext)
            Result.success()
        } catch (error: Exception) {
            Log.w("CaltrainWidget", "Schedule download failed", error)
            if (runAttemptCount >= 3) Result.failure() else Result.retry()
        }
    }
}
