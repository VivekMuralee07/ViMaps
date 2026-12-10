package com.vimaps.app.data

import com.vimaps.app.routing.Geo
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Namma Metro timetable from the community GTFS feed (github.com/Vonter/bmrcl-gtfs, ODbL),
 * which is transcribed from the timetables BMRCL publishes. It is a schedule: trains that run
 * late are not reflected, and times at intermediate stations are estimated by the feed.
 */
class MetroTimetable private constructor(
    val stations: List<Station>,
    private val routes: Map<String, Route>,
    private val patterns: List<Pattern>,
    private val calendar: Map<String, ServiceDays>,
    private val added: Map<String, Set<String>>,
    private val removed: Map<String, Set<String>>,
    val version: String,
    val validUntil: String?,
) {
    data class Station(val code: String, val name: String, val location: LatLon)
    data class Route(val id: String, val name: String, val colour: String)

    /** Trains that call at the same stations with the same running times; [runs] are start times (s). */
    private class Pattern(val route: String, val direction: Int, val headsign: String, val service: String,
                          val stations: IntArray, val offsets: IntArray, val runs: IntArray)

    private class ServiceDays(val days: BooleanArray, val start: String, val end: String)

    data class Departure(val routeId: String, val line: String, val colour: String, val headsign: String, val sec: Int)

    /** Departures from a station, grouped by line and direction. */
    data class BoardGroup(val line: String, val colour: String, val towards: String, val next: List<Departure>, val first: Int?, val last: Int?)

    data class Ride(val line: String, val colour: String, val headsign: String, val departSec: Int, val arriveSec: Int, val laterTrain: Boolean)

    private val byStation: Map<Int, List<Pair<Int, Int>>> = buildMap<Int, MutableList<Pair<Int, Int>>> {
        patterns.forEachIndexed { pi, p -> p.stations.forEachIndexed { pos, s -> getOrPut(s) { ArrayList() } += pi to pos } }
    }

    fun nearestStation(p: LatLon, maxMeters: Double = 400.0): Int? =
        stations.indices.minByOrNull { Geo.distance(p, stations[it].location) }?.takeIf { Geo.distance(p, stations[it].location) <= maxMeters }

    /** Service ids running on [date]. */
    fun services(date: LocalDate): Set<String> {
        val key = date.format(YMD)
        val dow = date.dayOfWeek.value - 1
        val base = calendar.filter { (_, c) -> c.days[dow] && key >= c.start && key <= c.end }.keys
        return (base - removed[key].orEmpty()) + added[key].orEmpty()
    }

    /**
     * (pattern, position, day shift) for patterns serving [station] on [date]; services from the
     * day before count too, with times after midnight shifted back by a day.
     */
    private fun active(station: Int, date: LocalDate): List<Triple<Pattern, Int, Int>> {
        val today = services(date); val yesterday = services(date.minusDays(1))
        val out = ArrayList<Triple<Pattern, Int, Int>>()
        byStation[station].orEmpty().forEach { (pi, pos) ->
            val p = patterns[pi]
            if (p.service in today) out += Triple(p, pos, 0)
            if (p.service in yesterday) out += Triple(p, pos, -DAY)
        }
        return out
    }

    /** Next trains from [station] after [afterSec] on [date], up to [perGroup] per line and direction. */
    fun board(station: Int, date: LocalDate, afterSec: Int, perGroup: Int = 3): List<BoardGroup> {
        data class Key(val route: String, val dir: Int)
        val deps = HashMap<Key, MutableList<Departure>>()
        val span = HashMap<Key, IntArray>()
        for ((p, pos, shift) in active(station, date)) {
            if (pos == p.stations.size - 1) continue // trains end here
            val r = routes[p.route] ?: Route(p.route, p.route, "#7A5CFF")
            val k = Key(p.route, p.direction)
            for (run in p.runs) {
                val t = run + p.offsets[pos] + shift
                if (t < 0) continue
                if (shift == 0 || t < DAY) span.getOrPut(k) { intArrayOf(Int.MAX_VALUE, Int.MIN_VALUE) }.let { s -> s[0] = minOf(s[0], t); s[1] = maxOf(s[1], t) }
                if (t >= afterSec) deps.getOrPut(k) { ArrayList() } += Departure(r.id, r.name, r.colour, p.headsign, t)
            }
        }
        val keys = (deps.keys + span.keys).distinct()
        return keys.map { k ->
            val list = deps[k].orEmpty().sortedBy { it.sec }.distinctBy { it.sec }
            val r = routes[k.route] ?: Route(k.route, k.route, "#7A5CFF")
            val towards = list.take(8).groupingBy { it.headsign }.eachCount().maxByOrNull { it.value }?.key
                ?: patterns.firstOrNull { it.route == k.route && it.direction == k.dir }?.headsign.orEmpty()
            val s = span[k]
            BoardGroup(r.name, r.colour, towards, list.take(perGroup), s?.get(0), s?.get(1))
        }.sortedWith(compareBy({ it.line }, { it.towards }))
    }

    /** Earliest arrival at [to] leaving [from] at or after [afterSec], or null if no train today. */
    fun nextRide(from: Int, to: Int, date: LocalDate, afterSec: Int): Ride? {
        var best: Ride? = null
        val departures = ArrayList<Int>()
        val toPos = byStation[to].orEmpty()
        for ((p, pos, shift) in active(from, date)) {
            val target = toPos.firstOrNull { (pi, tp) -> patterns[pi] === p && tp > pos }?.second ?: continue
            val need = afterSec - shift - p.offsets[pos]
            val i = p.runs.binarySearch(need).let { if (it < 0) -it - 1 else it }
            if (i >= p.runs.size) continue
            for (j in i until minOf(i + 2, p.runs.size)) departures += p.runs[j] + p.offsets[pos] + shift
            val dep = p.runs[i] + p.offsets[pos] + shift
            val arr = p.runs[i] + p.offsets[target] + shift
            if (best == null || arr < best.arriveSec) {
                val r = routes[p.route] ?: Route(p.route, p.route, "#7A5CFF")
                best = Ride(r.name, r.colour, p.headsign, dep, arr, false)
            }
        }
        return best?.let { b -> b.copy(laterTrain = departures.any { it > b.departSec }) }
    }

    /** The last departure today from [from] that reaches [to] (seconds after midnight), or null. */
    fun lastDeparture(from: Int, to: Int, date: LocalDate): Int? {
        val toPos = byStation[to].orEmpty()
        var last: Int? = null
        for ((p, pos, shift) in active(from, date)) {
            if (toPos.none { (pi, tp) -> patterns[pi] === p && tp > pos }) continue
            val dep = (p.runs.lastOrNull() ?: continue) + p.offsets[pos] + shift
            if (last == null || dep > last) last = dep
        }
        return last
    }

    companion object {
        const val DAY = 86_400
        val IST: ZoneId = ZoneId.of("Asia/Kolkata")
        private val YMD: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
        const val FEED_URL = "https://raw.githubusercontent.com/Vonter/bmrcl-gtfs/main/gtfs/bmrcl-frequencies.zip"
        private val NEEDED = setOf("stops.txt", "routes.txt", "trips.txt", "stop_times.txt", "frequencies.txt", "calendar.txt", "calendar_dates.txt", "feed_info.txt")

        fun parseTime(s: String): Int {
            val p = s.trim().split(':')
            return p[0].toInt() * 3600 + p[1].toInt() * 60 + (p.getOrNull(2)?.toInt() ?: 0)
        }

        /** Reads the GTFS zip (only the files it needs). */
        fun parse(zip: InputStream): MetroTimetable {
            val files = HashMap<String, String>()
            ZipInputStream(zip).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val name = e.name.substringAfterLast('/')
                    if (name in NEEDED) files[name] = z.readBytes().toString(Charsets.UTF_8)
                }
            }
            return parse(files)
        }

        fun parse(files: Map<String, String>): MetroTimetable {
            fun table(n: String) = Csv.read(files[n] ?: throw IOException("GTFS feed has no $n"))

            // Stations: platforms fold into their parent station.
            val stopRows = table("stops.txt")
            val parentOf = HashMap<String, String>()
            val stations = ArrayList<Station>()
            val stationIdx = HashMap<String, Int>()
            stopRows.forEach { r ->
                val id = r["stop_id"].orEmpty()
                val parent = r["parent_station"].orEmpty()
                if (r["location_type"] == "1" || (parent.isEmpty() && r["location_type"].isNullOrEmpty())) {
                    stationIdx[id] = stations.size
                    stations += Station(id, r["stop_name"].orEmpty(), LatLon(r["stop_lat"]!!.toDouble(), r["stop_lon"]!!.toDouble()))
                }
                if (parent.isNotEmpty()) parentOf[id] = parent
            }
            val routes = table("routes.txt").associate { r ->
                val id = r["route_id"].orEmpty()
                val colour = r["route_color"]?.takeIf { it.length == 6 }?.let { "#$it" } ?: "#7A5CFF"
                val short = r["route_short_name"].orEmpty().ifEmpty { id }
                id to Route(id, if (short.contains("Line", true)) short else "$short Line", colour)
            }
            data class TripInfo(val route: String, val service: String, val headsign: String, val dir: Int)
            val trips = table("trips.txt").associate { r ->
                r["trip_id"].orEmpty() to TripInfo(r["route_id"].orEmpty(), r["service_id"].orEmpty(), r["trip_headsign"].orEmpty(), r["direction_id"]?.toIntOrNull() ?: 0)
            }
            // Stop sequence per trip.
            data class Call(val seq: Int, val station: Int, val dep: Int)
            val calls = HashMap<String, MutableList<Call>>()
            table("stop_times.txt").forEach { r ->
                val stop = r["stop_id"].orEmpty()
                val st = stationIdx[parentOf[stop] ?: stop] ?: return@forEach
                val t = (r["departure_time"]?.takeIf { it.isNotBlank() } ?: r["arrival_time"])?.takeIf { it.isNotBlank() } ?: return@forEach
                calls.getOrPut(r["trip_id"].orEmpty()) { ArrayList() } += Call(r["stop_sequence"]?.toIntOrNull() ?: 0, st, parseTime(t))
            }
            val freq = HashMap<String, MutableList<IntArray>>()
            files["frequencies.txt"]?.let { Csv.read(it) }?.forEach { r ->
                freq.getOrPut(r["trip_id"].orEmpty()) { ArrayList() } += intArrayOf(parseTime(r["start_time"]!!), parseTime(r["end_time"]!!), r["headway_secs"]!!.toInt())
            }
            // Group trips with identical calling pattern into one Pattern with many start times.
            data class Key(val route: String, val dir: Int, val headsign: String, val service: String, val stations: List<Int>, val offsets: List<Int>)
            val runs = LinkedHashMap<Key, MutableList<Int>>()
            calls.forEach { (tripId, cs) ->
                val info = trips[tripId] ?: return@forEach
                val sorted = cs.sortedBy { it.seq }
                if (sorted.size < 2) return@forEach
                val start = sorted.first().dep
                val key = Key(info.route, info.dir, info.headsign.ifEmpty { stations[sorted.last().station].name }, info.service,
                    sorted.map { it.station }, sorted.map { it.dep - start })
                val list = runs.getOrPut(key) { ArrayList() }
                val f = freq[tripId]
                if (f.isNullOrEmpty()) list += start
                else f.forEach { (a, b, h) -> var t = a; while (t < b) { list += t; t += h } }
            }
            val patterns = runs.map { (k, v) ->
                Pattern(k.route, k.dir, k.headsign, k.service, k.stations.toIntArray(), k.offsets.toIntArray(), v.distinct().sorted().toIntArray())
            }
            val calendar = files["calendar.txt"]?.let { Csv.read(it) }.orEmpty().associate { r ->
                val days = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday").map { r[it] == "1" }.toBooleanArray()
                r["service_id"].orEmpty() to ServiceDays(days, r["start_date"].orEmpty(), r["end_date"].orEmpty())
            }
            val added = HashMap<String, MutableSet<String>>(); val removed = HashMap<String, MutableSet<String>>()
            files["calendar_dates.txt"]?.let { Csv.read(it) }?.forEach { r ->
                val m = if (r["exception_type"] == "1") added else removed
                m.getOrPut(r["date"].orEmpty()) { HashSet() } += r["service_id"].orEmpty()
            }
            val info = files["feed_info.txt"]?.let { Csv.read(it) }?.firstOrNull()
            return MetroTimetable(stations, routes, patterns, calendar, added, removed,
                info?.get("feed_version").orEmpty(), info?.get("feed_end_date"))
        }
    }
}

/** Downloads the timetable feed weekly; falls back to the copy shipped in the app. */
class MetroTimetableRepository(
    private val dir: File,
    private val bundled: () -> InputStream?,
    private val http: OkHttpClient = OkHttpClient.Builder().callTimeout(60, TimeUnit.SECONDS).build(),
) {
    private val file get() = File(dir, "bmrcl-gtfs.zip")

    fun load(): MetroTimetable? {
        val local = runCatching { if (file.exists()) file.inputStream().use { MetroTimetable.parse(it) } else null }.getOrNull()
        val shipped = runCatching { bundled()?.use { MetroTimetable.parse(it) } }.getOrNull()
        return listOfNotNull(local, shipped).maxByOrNull { it.version }
    }

    fun isStale(): Boolean = !file.exists() || System.currentTimeMillis() - file.lastModified() > 7L * 24 * 3600 * 1000

    fun refresh(): MetroTimetable {
        val bytes = http.newCall(Request.Builder().url(MetroTimetable.FEED_URL).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Timetable HTTP ${r.code}")
            r.body?.bytes() ?: throw IOException("Empty timetable")
        }
        val tt = MetroTimetable.parse(bytes.inputStream()) // check it parses before keeping it
        File(dir, "bmrcl-gtfs.tmp").apply { writeBytes(bytes); renameTo(file) }
        return tt
    }

    companion object {
        fun today(millis: Long = System.currentTimeMillis()): Pair<LocalDate, Int> {
            val z = java.time.Instant.ofEpochMilli(millis).atZone(MetroTimetable.IST)
            return z.toLocalDate() to z.toLocalTime().toSecondOfDay()
        }
    }
}

/** Minimal CSV reader (RFC 4180 quotes), returning rows keyed by header. */
object Csv {
    fun read(text: String): List<Map<String, String>> {
        val rows = parseRows(text.removePrefix("﻿"))
        if (rows.isEmpty()) return emptyList()
        val header = rows.first().map { it.trim() }
        return rows.drop(1).filter { it.size > 1 || it.firstOrNull()?.isNotEmpty() == true }.map { r ->
            HashMap<String, String>(header.size * 2).apply { header.forEachIndexed { i, h -> put(h, r.getOrElse(i) { "" }) } }
        }
    }

    private fun parseRows(s: String): List<List<String>> {
        val out = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (quoted) {
                if (c == '"') { if (i + 1 < s.length && s[i + 1] == '"') { cell.append('"'); i++ } else quoted = false } else cell.append(c)
            } else when (c) {
                '"' -> quoted = true
                ',' -> { row += cell.toString(); cell.setLength(0) }
                '\r' -> Unit
                '\n' -> { row += cell.toString(); cell.setLength(0); out += row; row = ArrayList() }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row += cell.toString(); out += row }
        return out
    }
}
