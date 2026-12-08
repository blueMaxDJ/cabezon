package io.arraylabs.caltrainwidget.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate

class LiveBoardTest {
    private val index = Gtfs.parse(File("src/main/assets/gtfs"))

    @Test
    fun parsesTripDepartureAndArrival() {
        val calls = parseLiveCalls(
            """
            {"data":[{"predictions":[
              {"TripUpdate":{"Trip":{"TripId":"124","RouteId":"Local Weekday","DirectionId":1},
                "StopTimeUpdate":[{"StopId":"70012","Departure":{"Time":1796669700}}]}},
              {"TripUpdate":{"Trip":{"TripId":"124","RouteId":"Local Weekday","DirectionId":1},
                "StopTimeUpdate":[{"StopId":"70142","Arrival":{"Time":1796672160},"Departure":{"Time":1796672220}}]}}
            ]}]}
            """.trimIndent(),
        )
        assertEquals(2, calls.size)
        assertEquals("124", calls[0].tripId)
        assertEquals(Instant.ofEpochSecond(1796669700), calls[0].departure)
        assertEquals(Instant.ofEpochSecond(1796672160), calls[1].arrival)
    }

    @Test
    fun liveTimesReplaceTheMatchingScheduledTrain() {
        val day = LocalDate.of(2026, 12, 7)
        val trip = index.trips.first {
            it.number == "124" && it.directionId == Direction.SOUTH && it.serviceId in index.servicesOn(day)
        }
        val depart = gtfsInstant(day, trip.stops.first { it.stopId == Stops.SF_SOUTH }.departure, index.zone)
        val arrive = gtfsInstant(day, trip.stops.first { it.stopId == Stops.RWC_SOUTH }.arrival, index.zone)
        val delayedDepart = depart.plusSeconds(4 * 60)
        val delayedArrive = arrive.plusSeconds(3 * 60)
        val calls = listOf(
            LiveCall(Stops.SF_SOUTH, "124", "Local Weekday", Direction.SOUTH, null, delayedDepart),
            LiveCall(Stops.RWC_SOUTH, "124", "Local Weekday", Direction.SOUTH, delayedArrive, delayedArrive.plusSeconds(60)),
        )
        val board = liveBoard(index, calls, depart.minusSeconds(10 * 60), tripPlace(Stations.sanFrancisco, Stations.redwoodCity))
        assertEquals("124", board.trains[0].number)
        assertTrue(board.trains[0].live)
        assertEquals(delayedDepart, board.trains[0].depart)
        assertEquals(delayedArrive, board.trains[0].arrive)
        assertEquals("Local", board.trains[0].service)
        assertEquals(2, board.trains.size)
        assertFalse(board.trains[1].live)
    }

    @Test
    fun missingDestinationPredictionKeepsTheScheduledRunningTime() {
        val day = LocalDate.of(2026, 12, 7)
        val trip = index.trips.first {
            it.number == "123" && it.directionId == Direction.NORTH && it.serviceId in index.servicesOn(day)
        }
        val depart = gtfsInstant(day, trip.stops.first { it.stopId == Stops.RWC_NORTH }.departure, index.zone)
        val arrive = gtfsInstant(day, trip.stops.first { it.stopId == Stops.SF_NORTH }.arrival, index.zone)
        val delayedDepart = depart.plusSeconds(90)
        val calls = listOf(
            LiveCall(Stops.RWC_NORTH, "123", "Local Weekday", Direction.NORTH, delayedDepart.minusSeconds(60), delayedDepart),
        )
        val board = liveBoard(index, calls, depart.minusSeconds(5 * 60), tripPlace(Stations.redwoodCity, Stations.sanFrancisco))
        assertEquals(delayedDepart, board.trains[0].depart)
        assertEquals(arrive.plusSeconds(90), board.trains[0].arrive)
        assertTrue(board.trains[0].live)
    }

    @Test
    fun emptyLiveFeedUsesTheTimetable() {
        val now = Instant.parse("2026-12-07T15:30:00Z")
        val board = liveBoard(index, emptyList(), now, tripPlace(Stations.sanFrancisco, Stations.redwoodCity))
        val scheduled = NextTrain.next(index, Stops.SF_SOUTH, Stops.RWC_SOUTH, Direction.SOUTH, now)
        assertEquals(scheduled, board.trains[0])
        assertEquals(2, board.trains.size)
        assertFalse(board.trains[0].live)
        assertFalse(board.trains[1].live)
    }
}
