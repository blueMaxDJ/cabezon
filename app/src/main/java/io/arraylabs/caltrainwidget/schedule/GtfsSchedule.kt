package io.arraylabs.caltrainwidget.schedule

import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object Stops {
    const val SF_NORTH = "70011"
    const val SF_SOUTH = "70012"
    const val RWC_NORTH = "70141"
    const val RWC_SOUTH = "70142"

    val kept = setOf(SF_NORTH, SF_SOUTH, RWC_NORTH, RWC_SOUTH)
}

object Direction {
    const val NORTH = 0
    const val SOUTH = 1
}

enum class Place(
    val title: String,
    val toward: String,
    val origin: String,
    val destination: String,
    val direction: Int,
    val latitude: Double,
    val longitude: Double,
) {
    SAN_FRANCISCO(
        "San Francisco",
        "Redwood City",
        Stops.SF_SOUTH,
        Stops.RWC_SOUTH,
        Direction.SOUTH,
        37.776439,
        -122.394323,
    ),
    REDWOOD_CITY(
        "Redwood City",
        "San Francisco",
        Stops.RWC_NORTH,
        Stops.SF_NORTH,
        Direction.NORTH,
        37.485958,
        -122.231934,
    ),
}

fun nearerPlace(latitude: Double, longitude: Double): Place =
    Place.entries.minBy { haversineMeters(latitude, longitude, it.latitude, it.longitude) }

private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val earth = 6_371_000.0
    val latDelta = Math.toRadians(lat2 - lat1)
    val lonDelta = Math.toRadians(lon2 - lon1)
    val a = sin(latDelta / 2) * sin(latDelta / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(lonDelta / 2) * sin(lonDelta / 2)
    return 2 * earth * atan2(sqrt(a), sqrt(1 - a))
}

data class Train(
    val number: String,
    val service: String,
    val headsign: String,
    val depart: Instant,
    val arrive: Instant,
    val live: Boolean = false,
)

data class Board(
    val place: Place?,
    val trains: List<Train>,
    val now: Instant,
    val zone: ZoneId,
    val liveFailed: Boolean = false,
)

data class ScheduleIndex(
    val trips: List<Trip>,
    val calendar: List<CalendarService>,
    val exceptions: List<ServiceException>,
    val zone: ZoneId,
) {
    fun servicesOn(date: LocalDate): Set<String> {
        val active = calendar
            .filter { date >= it.start && date <= it.end && it.runsOn(date.dayOfWeek) }
            .map { it.serviceId }
            .toMutableSet()
        val ymd = date.format(BASIC)
        for (exception in exceptions) {
            if (exception.date != ymd) continue
            if (exception.added) active.add(exception.serviceId) else active.remove(exception.serviceId)
        }
        return active
    }

    companion object {
        private val BASIC: DateTimeFormatter = DateTimeFormatter.BASIC_ISO_DATE
    }
}

data class Trip(
    val number: String,
    val service: String,
    val headsign: String,
    val directionId: Int,
    val serviceId: String,
    val stops: List<StopVisit>,
)

data class StopVisit(
    val stopId: String,
    val sequence: Int,
    val arrival: String,
    val departure: String,
)

data class CalendarService(
    val serviceId: String,
    val days: BooleanArray,
    val start: LocalDate,
    val end: LocalDate,
) {
    fun runsOn(day: DayOfWeek): Boolean = days[day.value - 1]
}

data class ServiceException(
    val serviceId: String,
    val date: String,
    val added: Boolean,
)

object Gtfs {
    val files = listOf(
        "agency.txt",
        "calendar.txt",
        "calendar_dates.txt",
        "routes.txt",
        "trips.txt",
        "stop_times.txt",
    )

    fun parse(directory: File): ScheduleIndex {
        val texts = files.associateWith { name ->
            val file = File(directory, name)
            if (file.exists()) file.readText() else ""
        }
        return parse(texts)
    }

    fun parse(files: Map<String, String>): ScheduleIndex {
        val zone = zoneOf(files["agency.txt"].orEmpty())
        val routes = parseCsv(files["routes.txt"].orEmpty()).associate { row ->
            row.getValue("route_id") to serviceLabel(row.getValue("route_short_name"))
        }
        val calendar = parseCsv(files["calendar.txt"].orEmpty()).map { row ->
            CalendarService(
                serviceId = row.getValue("service_id"),
                days = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
                    .map { row.getValue(it) == "1" }
                    .toBooleanArray(),
                start = LocalDate.parse(row.getValue("start_date"), DateTimeFormatter.BASIC_ISO_DATE),
                end = LocalDate.parse(row.getValue("end_date"), DateTimeFormatter.BASIC_ISO_DATE),
            )
        }
        val exceptions = parseCsv(files["calendar_dates.txt"].orEmpty()).mapNotNull { row ->
            val type = row["exception_type"] ?: return@mapNotNull null
            if (type != "1" && type != "2") return@mapNotNull null
            ServiceException(
                serviceId = row.getValue("service_id"),
                date = row.getValue("date"),
                added = type == "1",
            )
        }
        val trips = parseCsv(files["trips.txt"].orEmpty()).associate { row ->
            row.getValue("trip_id") to Trip(
                number = row.getValue("trip_short_name"),
                service = routes[row.getValue("route_id")] ?: "Train",
                headsign = row.getValue("trip_headsign"),
                directionId = row.getValue("direction_id").toInt(),
                serviceId = row.getValue("service_id"),
                stops = emptyList(),
            )
        }.toMutableMap()
        val visits = mutableMapOf<String, MutableList<StopVisit>>()
        for (row in parseCsv(files["stop_times.txt"].orEmpty())) {
            val stopId = row.getValue("stop_id")
            if (stopId !in Stops.kept) continue
            val tripId = row.getValue("trip_id")
            if (tripId !in trips) continue
            visits.getOrPut(tripId) { mutableListOf() }.add(
                StopVisit(
                    stopId = stopId,
                    sequence = row.getValue("stop_sequence").toInt(),
                    arrival = row["arrival_time"].orEmpty().ifBlank { row["departure_time"].orEmpty() },
                    departure = row["departure_time"].orEmpty().ifBlank { row["arrival_time"].orEmpty() },
                )
            )
        }
        val withStops = trips.map { (id, trip) ->
            trip.copy(stops = visits[id].orEmpty().sortedBy { it.sequence })
        }
        return ScheduleIndex(withStops, calendar, exceptions, zone)
    }
}

object NextTrain {
    /**
     * Next scheduled trip at or after [now] that stops at [origin] and then [destination].
     * Service dates start yesterday so a trip published as 24:xx still shows after midnight.
     */
    fun next(
        index: ScheduleIndex,
        origin: String,
        destination: String,
        directionId: Int,
        now: Instant,
    ): Train? = upcoming(index, origin, destination, directionId, now, limit = 1).firstOrNull()

    fun upcoming(
        index: ScheduleIndex,
        origin: String,
        destination: String,
        directionId: Int,
        now: Instant,
        limit: Int,
    ): List<Train> {
        val found = mutableListOf<Train>()
        val localDate = now.atZone(index.zone).toLocalDate()
        for (offset in -1L..2L) {
            val serviceDate = localDate.plusDays(offset)
            val active = index.servicesOn(serviceDate)
            for (trip in index.trips) {
                if (trip.directionId != directionId || trip.serviceId !in active) continue
                val from = trip.stops.find { it.stopId == origin } ?: continue
                val to = trip.stops.find { it.stopId == destination } ?: continue
                if (from.sequence >= to.sequence) continue
                if (from.departure.isBlank() || to.arrival.isBlank()) continue
                val depart = gtfsInstant(serviceDate, from.departure, index.zone)
                if (depart.isBefore(now)) continue
                val arrive = gtfsInstant(serviceDate, to.arrival, index.zone)
                found += Train(trip.number, trip.service, trip.headsign, depart, arrive)
            }
        }
        return found.sortedBy { it.depart }.distinctBy { it.number }.take(limit)
    }
}

fun serviceLabel(routeShortName: String): String =
    if (routeShortName.startsWith("Local")) "Local" else routeShortName

fun gtfsInstant(serviceDate: LocalDate, clock: String, zone: ZoneId): Instant {
    val parts = clock.split(":")
    val hours = parts[0].toInt()
    val minutes = parts[1].toInt()
    val seconds = parts.getOrElse(2) { "0" }.toInt()
    val date = serviceDate.plusDays((hours / 24).toLong())
    val time = LocalTime.of(hours % 24, minutes, seconds)
    return ZonedDateTime.of(date, time, zone).toInstant()
}

fun clockLabel(instant: Instant, zone: ZoneId): String {
    val zoned = instant.plusSeconds(30).atZone(zone)
    val hour = when (val value = zoned.hour % 12) {
        0 -> 12
        else -> value
    }
    val minute = zoned.minute.toString().padStart(2, '0')
    val suffix = if (zoned.hour < 12) "AM" else "PM"
    return "$hour:$minute $suffix"
}

fun departLabel(now: Instant, depart: Instant, zone: ZoneId): String {
    val time = clockLabel(depart, zone)
    val today = now.atZone(zone).toLocalDate()
    val day = depart.atZone(zone).toLocalDate()
    return when (day) {
        today -> time
        today.plusDays(1) -> "$time tomorrow"
        else -> "$time ${day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US)}"
    }
}

fun relativeLabel(now: Instant, depart: Instant, zone: ZoneId): String {
    val minutes = Duration.between(now, depart).toMinutes().coerceAtLeast(0)
    if (minutes < 1) return "now"
    if (minutes < 60) return if (minutes == 1L) "in 1 min" else "in $minutes min"
    val today = now.atZone(zone).toLocalDate()
    val day = depart.atZone(zone).toLocalDate()
    if (day == today || minutes < 6 * 60) {
        val hours = minutes / 60
        val remainder = minutes % 60
        return if (remainder == 0L) "in $hours hr" else "in $hours hr $remainder min"
    }
    return when (day) {
        today.plusDays(1) -> "tomorrow"
        else -> day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US)
    }
}

fun trainMeta(train: Train): String {
    val destination = if (train.headsign.equals("San Francisco", ignoreCase = true)) {
        ""
    } else {
        " to ${train.headsign}"
    }
    val scheduled = if (train.live) "" else " · Scheduled"
    return "#${train.number} · ${train.service}$destination$scheduled"
}

fun sourceLabel(board: Board): String = if (board.trains.any { it.live }) "Live" else "Scheduled"

fun arriveLabel(train: Train, zone: ZoneId, station: String = ""): String {
    val where = if (station.isBlank()) "" else "$station "
    return "Arrives $where${clockLabel(train.arrive, zone)}"
}

internal fun parseCsv(text: String): List<Map<String, String>> {
    if (text.isBlank()) return emptyList()
    val rows = mutableListOf<List<String>>()
    val row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    val source = text.trimStart('\uFEFF')
    var index = 0
    fun endCell() {
        row.add(cell.toString())
        cell.setLength(0)
    }
    fun endRow() {
        if (row.isNotEmpty()) rows.add(row.toList())
        row.clear()
    }
    while (index < source.length) {
        val char = source[index]
        if (quoted) {
            if (char == '"') {
                if (index + 1 < source.length && source[index + 1] == '"') {
                    cell.append('"')
                    index++
                } else {
                    quoted = false
                }
            } else {
                cell.append(char)
            }
        } else {
            when (char) {
                '"' -> quoted = true
                ',' -> endCell()
                '\n' -> {
                    endCell()
                    endRow()
                }
                '\r' -> Unit
                else -> cell.append(char)
            }
        }
        index++
    }
    if (cell.isNotEmpty() || row.isNotEmpty()) {
        endCell()
        endRow()
    }
    if (rows.isEmpty()) return emptyList()
    val header = rows.first()
    return rows.drop(1)
        .filter { it.size > 1 || it.firstOrNull()?.isNotEmpty() == true }
        .map { cells -> header.indices.associate { header[it] to cells.getOrElse(it) { "" } } }
}

private fun zoneOf(agencyText: String): ZoneId {
    val zone = parseCsv(agencyText).firstOrNull()?.get("agency_timezone")
    return if (zone.isNullOrBlank()) ZoneId.of("America/Los_Angeles") else ZoneId.of(zone)
}
