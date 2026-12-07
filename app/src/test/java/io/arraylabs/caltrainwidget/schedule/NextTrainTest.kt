package io.arraylabs.caltrainwidget.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
