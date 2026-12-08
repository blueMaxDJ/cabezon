package io.arraylabs.caltrainwidget.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class NextTrainTest {
    private val index = Gtfs.parse(File("src/main/assets/gtfs")).also {
        check(it.trips.isNotEmpty()) { "GTFS assets were not found in ${File("src/main/assets/gtfs").absolutePath}" }
    }
    private val zone: ZoneId = index.zone

    @Test
    fun sundayEveningPicksTheNextTrainEachWay() {
        val now = zoned(2026, 12, 6, 20, 44)
        val south = next(Stops.SF_SOUTH, Stops.RWC_SOUTH, Direction.SOUTH, now)
        val north = next(Stops.RWC_NORTH, Stops.SF_NORTH, Direction.NORTH, now)

        assertEquals("654", south.number)
        assertEquals("Local", south.service)
        assertEquals("Tamien", south.headsign)
        assertEquals(zoned(2026, 12, 6, 20, 55), south.depart)
        assertEquals(zoned(2026, 12, 6, 21, 38), south.arrive)

        assertEquals("655", north.number)
        assertEquals("Local", north.service)
        assertEquals(zoned(2026, 12, 6, 21, 2), north.depart)
        assertEquals(zoned(2026, 12, 6, 21, 46), north.arrive)
    }

    @Test
    fun sundayEveningListsTheNextTwoFromEachStation() {
        val now = zoned(2026, 12, 6, 20, 44)
        val fromSanFrancisco = NextTrain.upcoming(
            index,
            Stops.SF_SOUTH,
            Stops.RWC_SOUTH,
            Direction.SOUTH,
            now,
            limit = 2,
        )
        assertEquals(listOf("654", "656"), fromSanFrancisco.map { it.number })
        assertEquals(zoned(2026, 12, 6, 21, 25), fromSanFrancisco[1].depart)

        val fromRedwoodCity = NextTrain.upcoming(
            index,
            Stops.RWC_NORTH,
            Stops.SF_NORTH,
            Direction.NORTH,
            now,
            limit = 2,
        )
        assertEquals("655", fromRedwoodCity[0].number)
        assertEquals(2, fromRedwoodCity.size)
        assertTrue(fromRedwoodCity[1].depart.isAfter(fromRedwoodCity[0].depart))
    }

    @Test
    fun nearerStationIsSanFranciscoOrRedwoodCity() {
        assertEquals("san_francisco", nearerStation(37.776404, -122.394911, Stations.sanFrancisco, Stations.redwoodCity).id)
        assertEquals("redwood_city", nearerStation(37.485865, -122.2315, Stations.sanFrancisco, Stations.redwoodCity).id)
        assertEquals("san_francisco", nearerStation(37.79, -122.40, Stations.sanFrancisco, Stations.redwoodCity).id)
        assertEquals("redwood_city", nearerStation(37.48, -122.23, Stations.sanFrancisco, Stations.redwoodCity).id)
    }

    @Test
    fun belmontBetweenHomeAndWorkShowsBothDirections() {
        val between = commutePlan(Stations.sanFrancisco, Stations.redwoodCity, Stations.byId.getValue("belmont"))
        assertEquals(CommuteSide.BETWEEN, between.side)
        assertEquals("belmont", between.boarding.id)

        val atHome = commutePlan(Stations.sanFrancisco, Stations.redwoodCity, Stations.sanFrancisco)
        assertEquals(CommuteSide.HOME_SIDE, atHome.side)

        val atWork = commutePlan(Stations.sanFrancisco, Stations.redwoodCity, Stations.redwoodCity)
        assertEquals(CommuteSide.WORK_SIDE, atWork.side)

        val southOfWork = commutePlan(Stations.sanFrancisco, Stations.redwoodCity, Stations.paloAlto)
        assertEquals(CommuteSide.WORK_SIDE, southOfWork.side)
    }

    @Test
    fun chosenStationsUseThePlatformTowardTheOtherOne() {
        val south = tripPlace(Stations.sanFrancisco, Stations.paloAlto)
        assertEquals(Stops.SF_SOUTH, south.origin)
        assertEquals("70172", south.destination)
        assertEquals(Direction.SOUTH, south.direction)
        assertEquals("SF", south.station.short)
        assertEquals("Palo Alto", south.toward.short)

        val north = tripPlace(Stations.paloAlto, Stations.sanFrancisco)
        assertEquals("70171", north.origin)
        assertEquals(Stops.SF_NORTH, north.destination)
        assertEquals(Direction.NORTH, north.direction)
    }

    @Test
    fun trainThatJustLeftIsReplaced() {
        val now = ZonedDateTime.of(2026, 12, 6, 20, 55, 30, 0, zone).toInstant()
        val south = next(Stops.SF_SOUTH, Stops.RWC_SOUTH, Direction.SOUTH, now)
        assertEquals("656", south.number)
        assertEquals(zoned(2026, 12, 6, 21, 25), south.depart)
    }

    @Test
    fun weekdayMorningKeepsLimitedAndLocal() {
        val now = zoned(2026, 12, 7, 7, 30)
        val south = next(Stops.SF_SOUTH, Stops.RWC_SOUTH, Direction.SOUTH, now)
        val north = next(Stops.RWC_NORTH, Stops.SF_NORTH, Direction.NORTH, now)
        assertEquals("408", south.number)
        assertEquals("Limited", south.service)
        assertEquals(zoned(2026, 12, 7, 7, 48), south.depart)
        assertEquals("109", north.number)
        assertEquals("Local", north.service)
        assertEquals(zoned(2026, 12, 7, 7, 33), north.depart)
    }

    @Test
    fun lateSundayUsesTheAfterMidnightTrip() {
        val now = zoned(2026, 12, 6, 23, 50)
        val south = next(Stops.SF_SOUTH, Stops.RWC_SOUTH, Direction.SOUTH, now)
        val north = next(Stops.RWC_NORTH, Stops.SF_NORTH, Direction.NORTH, now)
        assertEquals("668", south.number)
        assertEquals(zoned(2026, 12, 7, 0, 5), south.depart)
        assertEquals("665", north.number)
        assertEquals(zoned(2026, 12, 7, 0, 6), north.depart)
        assertEquals("12:05 AM tomorrow", departLabel(now, south.depart, zone))
        assertEquals("in 15 min", relativeLabel(now, south.depart, zone))
    }

    @Test
    fun christmasUsesTheWeekendSchedule() {
        val now = zoned(2026, 12, 25, 10, 0)
        val south = next(Stops.SF_SOUTH, Stops.RWC_SOUTH, Direction.SOUTH, now)
        val north = next(Stops.RWC_NORTH, Stops.SF_NORTH, Direction.NORTH, now)
        assertEquals("612", south.number)
        assertEquals("Local", south.service)
        assertEquals(zoned(2026, 12, 25, 10, 25), south.depart)
        assertEquals("611", north.number)
        assertEquals(zoned(2026, 12, 25, 10, 2), north.depart)
    }

    @Test
    fun christmasEveUsesTheHolidaySchedule() {
        val now = zoned(2026, 12, 24, 15, 0)
        val south = next(Stops.SF_SOUTH, Stops.RWC_SOUTH, Direction.SOUTH, now)
        val north = next(Stops.RWC_NORTH, Stops.SF_NORTH, Direction.NORTH, now)
        assertEquals("M142", south.number)
        assertEquals("Local", south.service)
        assertEquals(zoned(2026, 12, 24, 15, 25), south.depart)
        assertEquals("M139", north.number)
        assertEquals(zoned(2026, 12, 24, 15, 3), north.depart)
    }

    private fun next(origin: String, destination: String, direction: Int, now: Instant): Train {
        val train = NextTrain.next(index, origin, destination, direction, now)
        assertNotNull(train)
        return train!!
    }

    private fun zoned(year: Int, month: Int, day: Int, hour: Int, minute: Int): Instant {
        return ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant()
    }
}
