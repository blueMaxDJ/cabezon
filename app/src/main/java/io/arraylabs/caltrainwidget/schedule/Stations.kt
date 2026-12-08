package io.arraylabs.caltrainwidget.schedule

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Station(
    val id: String,
    val name: String,
    val short: String,
    val northStop: String,
    val southStop: String,
    val latitude: Double,
    val longitude: Double,
)

data class Place(
    val station: Station,
    val toward: Station,
    val origin: String,
    val destination: String,
    val direction: Int,
)

object Stations {
    val all: List<Station> = listOf(
        station("san_francisco", "San Francisco", "SF", "70011", "70012", 37.776404, -122.394911),
        station("22nd_street", "22nd Street", "22nd", "70021", "70022", 37.756972, -122.392492),
        station("bayshore", "Bayshore", "Bayshore", "70031", "70032", 37.70766, -122.401665),
        station("south_sf", "South San Francisco", "SSF", "70041", "70042", 37.655941, -122.404979),
        station("san_bruno", "San Bruno", "San Bruno", "70051", "70052", 37.63046, -122.411709),
        station("place_MLBR", "Millbrae", "Millbrae", "70061", "70062", 37.5999, -122.38675),
        station("broadway", "Broadway", "Broadway", "70071", "70072", 37.58726, -122.362),
        station("burlingame", "Burlingame", "Burlingame", "70081", "70082", 37.57985, -122.34418),
        station("san_mateo", "San Mateo", "San Mateo", "70091", "70092", 37.56824, -122.3239),
        station("hayward_park", "Hayward Park", "Hayward", "70101", "70102", 37.553161, -122.309494),
        station("hillsdale", "Hillsdale", "Hillsdale", "70111", "70112", 37.542393, -122.301612),
        station("belmont", "Belmont", "Belmont", "70121", "70122", 37.52133, -122.2763),
        station("san_carlos", "San Carlos", "San Carlos", "70131", "70132", 37.508033, -122.2602),
        station("redwood_city", "Redwood City", "RWC", "70141", "70142", 37.485865, -122.2315),
        station("menlo_park", "Menlo Park", "Menlo", "70161", "70162", 37.4548, -122.18245),
        station("palo_alto", "Palo Alto", "Palo Alto", "70171", "70172", 37.44322, -122.16429),
        station("california_ave", "California Ave", "Cal Ave", "70191", "70192", 37.428834, -122.14113),
        station("san_antonio", "San Antonio", "San Antonio", "70201", "70202", 37.407239, -122.107116),
        station("mountain_view", "Mountain View", "Mtn View", "70211", "70212", 37.395067, -122.07722),
        station("sunnyvale", "Sunnyvale", "Sunnyvale", "70221", "70222", 37.378934, -122.0315),
        station("lawrence", "Lawrence", "Lawrence", "70231", "70232", 37.3707, -121.9969),
        station("santa_clara", "Santa Clara", "Santa Clara", "70241", "70242", 37.353384, -121.936465),
        station("college_park", "College Park", "College Pk", "70251", "70252", 37.34289, -121.91565),
        station("sj_diridon", "San Jose", "San Jose", "70261", "70262", 37.329694, -121.903208),
        station("tamien", "Tamien", "Tamien", "70271", "70272", 37.31269, -121.8847),
        station("capitol", "Capitol", "Capitol", "70281", "70282", 37.284016, -121.841899),
        station("blossom_hill", "Blossom Hill", "Blossom", "70291", "70292", 37.252606, -121.797907),
        station("morgan_hill", "Morgan Hill", "Morgan Hill", "70301", "70302", 37.129644, -121.650558),
        station("san_martin", "San Martin", "San Martin", "70311", "70312", 37.085984, -121.61048),
        station("gilroy", "Gilroy", "Gilroy", "70321", "70322", 37.004466, -121.566727),
    )

    val byId: Map<String, Station> = all.associateBy { it.id }
    val stopIds: Set<String> = all.flatMap { listOf(it.northStop, it.southStop) }.toSet()
    val sanFrancisco: Station = byId.getValue("san_francisco")
    val redwoodCity: Station = byId.getValue("redwood_city")
    val paloAlto: Station = byId.getValue("palo_alto")

    private fun station(
        id: String,
        name: String,
        short: String,
        northStop: String,
        southStop: String,
        latitude: Double,
        longitude: Double,
    ) = Station(id, name, short, northStop, southStop, latitude, longitude)
}

fun tripPlace(from: Station, to: Station): Place {
    val goingSouth = from.latitude > to.latitude
    return if (goingSouth) {
        Place(from, to, from.southStop, to.southStop, Direction.SOUTH)
    } else {
        Place(from, to, from.northStop, to.northStop, Direction.NORTH)
    }
}

fun nearerStation(latitude: Double, longitude: Double, first: Station, second: Station): Station {
    val fromFirst = haversineMeters(latitude, longitude, first.latitude, first.longitude)
    val fromSecond = haversineMeters(latitude, longitude, second.latitude, second.longitude)
    return if (fromFirst <= fromSecond) first else second
}

fun nearestStation(latitude: Double, longitude: Double): Station =
    Stations.all.minBy { haversineMeters(latitude, longitude, it.latitude, it.longitude) }

enum class CommuteSide { BETWEEN, HOME_SIDE, WORK_SIDE }

data class CommutePlan(
    val boarding: Station,
    val side: CommuteSide,
)

fun commutePlan(home: Station, work: Station, here: Station): CommutePlan {
    val homeIndex = Stations.all.indexOfFirst { it.id == home.id }
    val workIndex = Stations.all.indexOfFirst { it.id == work.id }
    val hereIndex = Stations.all.indexOfFirst { it.id == here.id }
    val north = minOf(homeIndex, workIndex)
    val south = maxOf(homeIndex, workIndex)
    val side = when {
        hereIndex in (north + 1) until south -> CommuteSide.BETWEEN
        if (homeIndex <= workIndex) hereIndex <= homeIndex else hereIndex >= homeIndex -> CommuteSide.HOME_SIDE
        else -> CommuteSide.WORK_SIDE
    }
    return CommutePlan(here, side)
}

private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val earth = 6_371_000.0
    val latDelta = Math.toRadians(lat2 - lat1)
    val lonDelta = Math.toRadians(lon2 - lon1)
    val a = sin(latDelta / 2) * sin(latDelta / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(lonDelta / 2) * sin(lonDelta / 2)
    return 2 * earth * atan2(sqrt(a), sqrt(1 - a))
}
