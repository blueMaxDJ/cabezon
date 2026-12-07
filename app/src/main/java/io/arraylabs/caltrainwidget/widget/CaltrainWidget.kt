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
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.arraylabs.caltrainwidget.MainActivity
import io.arraylabs.caltrainwidget.data.BoardLoader
import io.arraylabs.caltrainwidget.schedule.Board
import io.arraylabs.caltrainwidget.schedule.Train
import io.arraylabs.caltrainwidget.schedule.arriveLabel
import io.arraylabs.caltrainwidget.schedule.clockLabel
import io.arraylabs.caltrainwidget.schedule.departLabel
import io.arraylabs.caltrainwidget.schedule.relativeLabel
import io.arraylabs.caltrainwidget.schedule.sourceLabel
import io.arraylabs.caltrainwidget.schedule.trainMeta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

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
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Caltrain",
                style = TextStyle(color = CaltrainRed, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = "${sourceLabel(board)} · ${clockLabel(board.now, board.zone)}",
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                maxLines = 1,
            )
        }
        Spacer(GlanceModifier.height(8.dp))
        DirectionBlock("SF  →  Redwood City", board.south, board)
        Spacer(GlanceModifier.height(10.dp))
        DirectionBlock("Redwood City  →  SF", board.north, board)
    }
}

@GlanceComposable
@androidx.compose.runtime.Composable
private fun DirectionBlock(title: String, train: Train?, board: Board) {
    Text(
        text = title,
        style = TextStyle(
            color = GlanceTheme.colors.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        ),
        maxLines = 1,
    )
    if (train == null) {
        Text(
            text = "No train scheduled",
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 16.sp),
            maxLines = 1,
        )
        return
    }
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = departLabel(board.now, train.depart, board.zone),
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
        Spacer(GlanceModifier.defaultWeight())
        Text(
            text = relativeLabel(board.now, train.depart, board.zone),
            style = TextStyle(color = CaltrainRed, fontSize = 12.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
    }
    Text(
        text = trainMeta(train),
        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
        maxLines = 1,
    )
    Text(
        text = arriveLabel(train, board.zone),
        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
        maxLines = 1,
    )
}

@GlanceComposable
@androidx.compose.runtime.Composable
private fun MessageBody(message: String) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .padding(14.dp),
    ) {
        Text(
            text = "Caltrain",
            style = TextStyle(color = CaltrainRed, fontSize = 13.sp, fontWeight = FontWeight.Bold),
        )
        Spacer(GlanceModifier.height(8.dp))
        Text(
            text = message,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
        )
    }
}
