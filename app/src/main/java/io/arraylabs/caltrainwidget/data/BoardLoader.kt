package io.arraylabs.caltrainwidget.data

import android.content.Context
import io.arraylabs.caltrainwidget.schedule.Board
import io.arraylabs.caltrainwidget.schedule.liveBoard
import java.time.Instant

object BoardLoader {
    fun load(context: Context, now: Instant = Instant.now()): Board {
        val index = GtfsStore.index(context)
        return liveBoard(index, LiveFeed.calls(now), now)
    }
}
