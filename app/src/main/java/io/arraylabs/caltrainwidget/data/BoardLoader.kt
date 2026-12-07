package io.arraylabs.caltrainwidget.data

import android.content.Context
import android.util.Log
import io.arraylabs.caltrainwidget.schedule.Board
import io.arraylabs.caltrainwidget.schedule.liveBoard
import java.time.Instant

object BoardLoader {
    fun load(context: Context, now: Instant = Instant.now(), freshLocation: Boolean = false): Board {
        val index = GtfsStore.index(context)
        val place = Here.place(context, freshLocation)
        if (place == null) {
            Log.i("CaltrainWidget", "No station yet")
            return Board(place = null, trains = emptyList(), now = now, zone = index.zone)
        }
        val live = LiveFeed.calls(now)
        val board = liveBoard(index, live.calls, now, place).copy(liveFailed = live.failed)
        val summary = board.trains.joinToString { "${it.number}:${if (it.live) "live" else "sched"}" }
        Log.i("CaltrainWidget", "${place.name} $summary")
        return board
    }
}
