package io.arraylabs.caltrainwidget.data

import android.content.Context
import android.util.Log
import io.arraylabs.caltrainwidget.schedule.Board
import io.arraylabs.caltrainwidget.schedule.CommuteSide
import io.arraylabs.caltrainwidget.schedule.Leg
import io.arraylabs.caltrainwidget.schedule.commutePlan
import io.arraylabs.caltrainwidget.schedule.liveBoard
import io.arraylabs.caltrainwidget.schedule.tripPlace
import java.time.Instant

object BoardLoader {
    fun load(context: Context, now: Instant = Instant.now(), freshLocation: Boolean = false): Board {
        val index = GtfsStore.index(context)
        val pair = StationChoice.load(context)
        if (pair == null) {
            Log.i("CaltrainWidget", "No home and work yet")
            return Board(place = null, trains = emptyList(), now = now, zone = index.zone)
        }
        val (home, work) = pair
        val boarding = Here.boarding(context, freshLocation, home)
        val plan = commutePlan(home, work, boarding)
        val destinations = when (plan.side) {
            CommuteSide.BETWEEN -> listOf(home, work)
            CommuteSide.HOME_SIDE -> listOf(work)
            CommuteSide.WORK_SIDE -> listOf(home)
        }
        val live = LiveFeed.calls(now, listOf(plan.boarding.id) + destinations.map { it.id })
        val legs = if (plan.side == CommuteSide.BETWEEN) {
            destinations.map { destination ->
                val trains = liveBoard(index, live.calls, now, tripPlace(plan.boarding, destination)).trains
                Leg(destination, trains.firstOrNull())
            }
        } else {
            val destination = destinations.first()
            val trains = liveBoard(index, live.calls, now, tripPlace(plan.boarding, destination)).trains
            listOf(Leg(destination, trains.getOrNull(0)), Leg(destination, trains.getOrNull(1)))
        }
        val trains = legs.mapNotNull { it.train }
        val summary = trains.joinToString { "${it.number}:${if (it.live) "live" else "sched"}" }
        Log.i("CaltrainWidget", "${plan.boarding.short} ${plan.side} $summary")
        return Board(
            place = tripPlace(plan.boarding, destinations.first()),
            trains = trains,
            now = now,
            zone = index.zone,
            liveFailed = live.failed,
            boarding = plan.boarding,
            bothWays = plan.side == CommuteSide.BETWEEN,
            legs = legs,
        )
    }
}
