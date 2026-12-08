package com.vimaps.app.data

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One service alert, e.g. a delay or a closed station. */
data class MetroAlert(
    val id: String,
    val header: String,
    val description: String,
    /** GTFS route ids it mentions (PURPLE, GREEN, …); empty = the whole network or unknown. */
    val routes: List<String>,
    val stops: List<String>,
    val start: Long?,
    val end: Long?,
) {
    fun activeAt(millis: Long): Boolean {
        val s = millis / 1000
        return (start == null || s >= start) && (end == null || end == 0L || s <= end)
    }

    /** True if it's about [lineName] ("Purple Line") or doesn't say which line. */
    fun concerns(lineName: String): Boolean =
        routes.isEmpty() || routes.any { lineName.startsWith(it, ignoreCase = true) || lineName.contains(it, ignoreCase = true) }
}

/**
 * Namma Metro service alerts in GTFS-Realtime format from a community feed
 * (metro.reclaim.city), built from BMRCL's posts on X. Unofficial: BMRCL publishes no live feed.
 */
class MetroAlertsClient(
    private val url: String = URL,
    private val http: OkHttpClient = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build(),
) {
    fun fetch(): List<MetroAlert> {
        val bytes = http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Alerts HTTP ${r.code}")
            r.body?.bytes() ?: ByteArray(0)
        }
        return parse(bytes)
    }

    companion object {
        const val URL = "https://metro.reclaim.city/rt/bengaluru/service_alerts.pb"

        /** Decodes a GTFS-Realtime FeedMessage, keeping only alerts. */
        fun parse(bytes: ByteArray): List<MetroAlert> {
            val out = ArrayList<MetroAlert>()
            Proto(bytes).fields { f, r ->
                if (f == 2) { // entity
                    var id = ""; var alert: MetroAlert? = null; var deleted = false
                    r.message().fields { ef, er ->
                        when (ef) {
                            1 -> id = er.string()
                            2 -> deleted = er.varint() != 0L
                            5 -> alert = parseAlert(er.message())
                            else -> er.skip()
                        }
                    }
                    if (!deleted) alert?.let { out += it.copy(id = id) }
                } else r.skip()
            }
            return out.filter { it.header.isNotBlank() || it.description.isNotBlank() }
        }

        private fun parseAlert(p: Proto): MetroAlert {
            var start: Long? = null; var end: Long? = null
            val routes = ArrayList<String>(); val stops = ArrayList<String>()
            var header = ""; var desc = ""
            p.fields { f, r ->
                when (f) {
                    1 -> r.message().fields { tf, tr -> when (tf) { 1 -> start = tr.varint(); 2 -> end = tr.varint(); else -> tr.skip() } }
                    5 -> r.message().fields { sf, sr -> when (sf) { 2 -> routes += sr.string(); 5 -> stops += sr.string(); else -> sr.skip() } }
                    10 -> header = translated(r.message())
                    11 -> desc = translated(r.message())
                    else -> r.skip()
                }
            }
            return MetroAlert("", header.trim(), desc.trim(), routes.distinct(), stops.distinct(), start, end)
        }

        /** English text if present, else the first translation. */
        private fun translated(p: Proto): String {
            val all = ArrayList<Pair<String, String>>()
            p.fields { f, r ->
                if (f == 1) {
                    var text = ""; var lang = ""
                    r.message().fields { tf, tr -> when (tf) { 1 -> text = tr.string(); 2 -> lang = tr.string(); else -> tr.skip() } }
                    all += lang to text
                } else r.skip()
            }
            return (all.firstOrNull { it.first.startsWith("en") } ?: all.firstOrNull())?.second.orEmpty()
        }
    }
}

/** Just enough protobuf wire-format reading for GTFS-Realtime. */
class Proto(private val b: ByteArray, private var pos: Int = 0, private val end: Int = b.size) {
    private var wire = 0

    /** Calls [block] for each field; the block must consume the value (or call skip). */
    fun fields(block: (field: Int, r: Proto) -> Unit) {
        while (pos < end) {
            val tag = varint().toInt()
            wire = tag and 7
            val before = pos
            block(tag ushr 3, this)
            if (pos == before && wire != 0) skip() // safety: unread value
        }
    }

    fun varint(): Long {
        var shift = 0; var result = 0L
        while (true) {
            if (pos >= end) throw IOException("Truncated protobuf")
            val x = b[pos++].toInt()
            result = result or ((x and 0x7F).toLong() shl shift)
            if (x and 0x80 == 0) return result
            shift += 7
            if (shift > 63) throw IOException("Bad varint")
        }
    }

    private fun length(): Int = varint().toInt().also { if (it < 0 || pos + it > end) throw IOException("Bad length") }

    fun string(): String { val n = length(); return String(b, pos, n, Charsets.UTF_8).also { pos += n } }

    fun message(): Proto { val n = length(); return Proto(b, pos, pos + n).also { pos += n } }

    fun skip() {
        when (wire) {
            0 -> varint()
            1 -> pos += 8
            2 -> { val n = length(); pos += n }
            5 -> pos += 4
            else -> throw IOException("Unsupported wire type $wire")
        }
    }
}
