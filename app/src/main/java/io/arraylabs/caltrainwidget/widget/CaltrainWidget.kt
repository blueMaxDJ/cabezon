package io.arraylabs.caltrainwidget.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceComposable
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.DynamicThemeColorProviders
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.arraylabs.caltrainwidget.MainActivity
import io.arraylabs.caltrainwidget.data.BoardLoader
import io.arraylabs.caltrainwidget.schedule.Board
import io.arraylabs.caltrainwidget.schedule.Train
import io.arraylabs.caltrainwidget.schedule.Place
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

private val CaltrainRed = ColorProvider(Color(0xFFCE202F))

class CaltrainWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val board = runCatching { BoardLoader.load(context) }
        provideContent {
            GlanceTheme(colors = DynamicThemeColorProviders) {
                if (board.isSuccess) {
                    WidgetBody(board.getOrThrow())
                } else {
                    MessageBody("Schedule unavailable")
                }
            }
        }
    }
}

class CaltrainWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CaltrainWidget()

    override fun onUpdate(
        context: Context,
        appWidgetManager: android.appwidget.AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        scheduleSoon(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleSoon(context)
    }

    private fun scheduleSoon(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { WidgetRefresh.schedule(appContext) }
        }
    }
}

@GlanceComposable
@androidx.compose.runtime.Composable
private fun WidgetBody(board: Board) {
    WidgetFrame {
        val place = board.place
        if (place == null) {
            Text(
                text = "Caltrain",
                style = TextStyle(color = CaltrainRed, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(2.dp))
            Text(
                text = "Allow location",
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
                maxLines = 1,
            )
        } else {
            RouteHeader(place, board.trains.any { it.live })
            Spacer(GlanceModifier.height(6.dp))
            TrainRow(board.trains.getOrNull(0), board)
            Spacer(GlanceModifier.height(3.dp))
            TrainRow(board.trains.getOrNull(1), board)
        }
    }
}

@GlanceComposable
@androidx.compose.runtime.Composable
private fun RouteHeader(place: Place, live: Boolean) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = routeLabel(place),
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
        Spacer(GlanceModifier.defaultWeight())
        Text(
            text = if (live) "Live" else "Sched",
            style = TextStyle(
                color = if (live) CaltrainRed else GlanceTheme.colors.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

@GlanceComposable
@androidx.compose.runtime.Composable
private fun TrainRow(train: Train?, board: Board) {
    if (train == null) {
        Text(
            text = "No train",
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
            maxLines = 1,
        )
        return
    }
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${compactClock(train.depart, board.zone)}–${compactClock(train.arrive, board.zone)}",
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = shortWait(board.now, train.depart),
            style = TextStyle(color = CaltrainRed, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        Spacer(GlanceModifier.defaultWeight())
        Text(
            text = shortMeta(train),
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
            maxLines = 1,
        )
    }
}

@GlanceComposable
@androidx.compose.runtime.Composable
private fun MessageBody(message: String) {
    WidgetFrame {
        Text(
            text = "Caltrain",
            style = TextStyle(color = CaltrainRed, fontSize = 13.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(2.dp))
        Text(
            text = message,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
            maxLines = 2,
        )
    }
}

@GlanceComposable
@androidx.compose.runtime.Composable
private fun WidgetFrame(content: @androidx.compose.runtime.Composable () -> Unit) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Spacer(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(3.dp)
                .background(CaltrainRed),
        )
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .padding(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content()
        }
    }
}

private fun routeLabel(place: Place): String = "${shortPlace(place)} → ${shortToward(place)}"

private fun shortPlace(place: Place): String = when (place) {
    Place.SAN_FRANCISCO -> "SF"
    Place.REDWOOD_CITY -> "RWC"
}

private fun shortToward(place: Place): String = when (place) {
    Place.SAN_FRANCISCO -> "RWC"
    Place.REDWOOD_CITY -> "SF"
}

private fun compactClock(instant: Instant, zone: ZoneId): String {
    val zoned = instant.plusSeconds(30).atZone(zone)
    val hour = when (val value = zoned.hour % 12) {
        0 -> 12
        else -> value
    }
    val minute = zoned.minute.toString().padStart(2, '0')
    val suffix = if (zoned.hour < 12) "a" else "p"
    return "$hour:$minute$suffix"
}

private fun shortWait(now: Instant, depart: Instant): String {
    val minutes = Duration.between(now, depart).toMinutes().coerceAtLeast(0)
    if (minutes < 1) return "now"
    if (minutes < 60) return "${minutes}m"
    val hours = minutes / 60
    val remainder = minutes % 60
    return if (remainder == 0L) "${hours}h" else "${hours}h ${remainder}m"
}

private fun shortMeta(train: Train): String {
    val scheduled = if (train.live) "" else " · Sch"
    return "#${train.number} ${train.service}$scheduled"
}
