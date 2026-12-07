package io.arraylabs.caltrainwidget.schedule

import java.time.Duration
import java.time.Instant

data class LiveCall(
    val stopId: String,
    val tripId: String,
    val routeName: String,
    val directionId: Int,
    val arrival: Instant?,
    val departure: Instant?,
)

fun parseLiveCalls(json: String): List<LiveCall> {
    val root = Json.parse(json) as? Map<*, *> ?: return emptyList()
    val stops = root["data"] as? List<*> ?: return emptyList()
    val calls = mutableListOf<LiveCall>()
    for (stop in stops) {
        val predictions = (stop as? Map<*, *>)?.get("predictions") as? List<*> ?: continue
        for (prediction in predictions) {
            val update = (prediction as? Map<*, *>)?.get("TripUpdate") as? Map<*, *> ?: continue
            val trip = update["Trip"] as? Map<*, *> ?: continue
            val stopTime = (update["StopTimeUpdate"] as? List<*>)?.firstOrNull() as? Map<*, *> ?: continue
            val direction = (trip["DirectionId"] as? Number)?.toInt() ?: continue
            calls += LiveCall(
                stopId = stopTime["StopId"]?.toString().orEmpty(),
                tripId = trip["TripId"]?.toString().orEmpty(),
                routeName = trip["RouteId"]?.toString().orEmpty(),
                directionId = direction,
                arrival = epoch(stopTime["Arrival"]),
                departure = epoch(stopTime["Departure"]),
            )
        }
    }
    return calls.filter { it.stopId.isNotEmpty() && it.tripId.isNotEmpty() }
}

fun liveBoard(index: ScheduleIndex, calls: List<LiveCall>, now: Instant): Board {
    return Board(
        south = liveOrScheduled(index, calls, Stops.SF_SOUTH, Stops.RWC_SOUTH, Direction.SOUTH, now),
        north = liveOrScheduled(index, calls, Stops.RWC_NORTH, Stops.SF_NORTH, Direction.NORTH, now),
        now = now,
        zone = index.zone,
    )
}

private fun liveOrScheduled(
    index: ScheduleIndex,
    calls: List<LiveCall>,
    origin: String,
    destination: String,
    directionId: Int,
    now: Instant,
): Train? {
    val live = nextLive(index, calls, origin, destination, directionId, now)
    if (live != null) return live
    return NextTrain.next(index, origin, destination, directionId, now)
}

private fun nextLive(
    index: ScheduleIndex,
    calls: List<LiveCall>,
    origin: String,
    destination: String,
    directionId: Int,
    now: Instant,
): Train? {
    val atDestination = calls.filter { it.stopId == destination }.associateBy { it.tripId }
    var best: Train? = null
    for (call in calls) {
        if (call.stopId != origin || call.directionId != directionId) continue
        val depart = call.departure ?: call.arrival ?: continue
        if (depart.isBefore(now.minusSeconds(30))) continue
        val scheduled = scheduledTimes(index, call.tripId, origin, destination, directionId, depart)
        val destinationCall = atDestination[call.tripId]
        val arrive = destinationCall?.arrival
            ?: destinationCall?.departure
            ?: scheduled?.let { depart.plus(Duration.between(it.depart, it.arrive)) }
        if (arrive == null || arrive.isBefore(depart)) continue
        val candidate = Train(
            number = call.tripId,
            service = scheduled?.service ?: serviceLabel(call.routeName),
            headsign = scheduled?.headsign ?: "",
            depart = depart,
            arrive = arrive,
            live = true,
        )
        if (best == null || candidate.depart < best.depart) best = candidate
    }
    return best
}

private data class ScheduledPass(
    val service: String,
    val headsign: String,
    val depart: Instant,
    val arrive: Instant,
)

private fun scheduledTimes(
    index: ScheduleIndex,
    tripNumber: String,
    origin: String,
    destination: String,
    directionId: Int,
    near: Instant,
): ScheduledPass? {
    val localDate = near.atZone(index.zone).toLocalDate()
    var best: ScheduledPass? = null
    var bestGap = Long.MAX_VALUE
    for (offset in -1L..1L) {
        val serviceDate = localDate.plusDays(offset)
        val active = index.servicesOn(serviceDate)
        for (trip in index.trips) {
            if (trip.number != tripNumber || trip.directionId != directionId || trip.serviceId !in active) continue
            val from = trip.stops.find { it.stopId == origin } ?: continue
            val to = trip.stops.find { it.stopId == destination } ?: continue
            if (from.sequence >= to.sequence || from.departure.isBlank() || to.arrival.isBlank()) continue
            val depart = gtfsInstant(serviceDate, from.departure, index.zone)
            val arrive = gtfsInstant(serviceDate, to.arrival, index.zone)
            val gap = kotlin.math.abs(Duration.between(depart, near).seconds)
            if (gap < bestGap) {
                bestGap = gap
                best = ScheduledPass(trip.service, trip.headsign, depart, arrive)
            }
        }
    }
    return best?.takeIf { bestGap < 6 * 60 * 60 }
}

private fun epoch(node: Any?): Instant? {
    val time = (node as? Map<*, *>)?.get("Time") as? Number ?: return null
    return Instant.ofEpochSecond(time.toLong())
}

private object Json {
    fun parse(text: String): Any? = Reader(text).parse()

    private class Reader(private val text: String) {
        private var index = 0

        fun parse(): Any? {
            skip()
            return value()
        }

        private fun value(): Any? {
            skip()
            if (index >= text.length) error("Unexpected end of live predictions")
            return when (val char = text[index]) {
                '{' -> obj()
                '[' -> array()
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (char == '-' || char.isDigit()) number() else error("Bad live predictions at $index")
            }
        }

        private fun obj(): Map<String, Any?> {
            index++
            val map = linkedMapOf<String, Any?>()
            skip()
            if (peek('}')) return map
            while (true) {
                val key = string()
                skip()
                expect(':')
                map[key] = value()
                skip()
                if (peek('}')) return map
                expect(',')
            }
        }

        private fun array(): List<Any?> {
            index++
            val list = mutableListOf<Any?>()
            skip()
            if (peek(']')) return list
            while (true) {
                list += value()
                skip()
                if (peek(']')) return list
                expect(',')
            }
        }

        private fun string(): String {
            expect('"')
            val out = StringBuilder()
            while (index < text.length) {
                val char = text[index++]
                when (char) {
                    '"' -> return out.toString()
                    '\\' -> {
                        val escaped = text[index++]
                        out.append(
                            when (escaped) {
                                '"', '\\', '/' -> escaped
                                'b' -> '\b'
                                'f' -> '\u000c'
                                'n' -> '\n'
                                'r' -> '\r'
                                't' -> '\t'
                                'u' -> text.substring(index, index + 4).toInt(16).toChar().also { index += 4 }
                                else -> escaped
                            },
                        )
                    }
                    else -> out.append(char)
                }
            }
            error("Unclosed string in live predictions")
        }

        private fun number(): Long {
            val start = index
            if (text[index] == '-') index++
            while (index < text.length && text[index].isDigit()) index++
            if (index < text.length && text[index] == '.') {
                index++
                while (index < text.length && text[index].isDigit()) index++
            }
            return text.substring(start, index).substringBefore('.').toLong()
        }

        private fun literal(token: String, value: Any?): Any? {
            expectWord(token)
            return value
        }

        private fun expectWord(token: String) {
            if (!text.startsWith(token, index)) error("Expected $token")
            index += token.length
        }

        private fun expect(char: Char) {
            skip()
            if (index >= text.length || text[index] != char) error("Expected $char")
            index++
        }

        private fun peek(char: Char): Boolean {
            if (index < text.length && text[index] == char) {
                index++
                return true
            }
            return false
        }

        private fun skip() {
            while (index < text.length && text[index].isWhitespace()) index++
        }
    }
}
