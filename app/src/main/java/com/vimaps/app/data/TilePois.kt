package com.vimaps.app.data

import com.vimaps.app.routing.Geo
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

/**
 * Nearby places read straight from the map's own vector tiles (OpenFreeMap, OpenMapTiles
 * schema): the "poi" layer at zoom 14 holds every named restaurant, petrol pump, hospital…
 * Tiles are small, served from a fast CDN and cached on the phone, so results arrive in well
 * under a second, unlike the free search servers, which can take half a minute when busy.
 * Tiles carry only name and type; cuisine, hours and phone are filled in later from Overpass.
 */
class TilePois(
    private val http: OkHttpClient = com.vimaps.app.routing.OsrmClient.defaultHttp.newBuilder().callTimeout(15, java.util.concurrent.TimeUnit.SECONDS).build(),
    private val tileJsonUrl: String = "https://tiles.openfreemap.org/planet",
) {
    @Volatile private var template: String? = null

    fun find(centre: LatLon, radius: Int, category: NearbyCategory): List<Eatery> {
        val wanted = category.photonGroups.flatten().toSet()
        val tiles = tilesAround(centre, radius.toDouble())
        val tpl = template ?: fetchTemplate().also { template = it }
        val pool = Executors.newFixedThreadPool(minOf(tiles.size, 6))
        val bodies = try {
            tiles.map { (x, y) -> pool.submit<ByteArray> { fetch(tpl.replace("{z}", "$Z").replace("{x}", "$x").replace("{y}", "$y")) } }
                .map { it.get() }
        } finally { pool.shutdown() }
        val els = JSONArray()
        tiles.zip(bodies).forEach { (t, bytes) -> poiElements(bytes, t.first, t.second, wanted, els) }
        return EatsClient.tidy(EatsClient.parse(JSONObject().put("elements", els).toString(), centre)).filter { it.distance <= radius * 1.05 }
    }

    private fun fetchTemplate(): String {
        val body = http.newCall(Request.Builder().url(tileJsonUrl).header("User-Agent", com.vimaps.app.routing.OsrmClient.USER_AGENT).build())
            .execute().use { r -> if (!r.isSuccessful) throw IOException("TileJSON HTTP ${r.code}"); r.body?.string() }
            ?: throw IOException("Empty TileJSON")
        return JSONObject(body).getJSONArray("tiles").getString(0)
    }

    private fun fetch(url: String): ByteArray =
        http.newCall(Request.Builder().url(url).header("User-Agent", com.vimaps.app.routing.OsrmClient.USER_AGENT).build()).execute().use { r ->
            if (r.code == 204 || r.code == 404) return ByteArray(0) // empty tile
            if (!r.isSuccessful) throw IOException("Tile HTTP ${r.code}")
            val b = r.body?.bytes() ?: ByteArray(0)
            if (b.size > 2 && b[0] == 0x1f.toByte() && b[1] == 0x8b.toByte()) GZIPInputStream(ByteArrayInputStream(b)).readBytes() else b
        }

    companion object {
        const val Z = 14

        /** Tile URLs are versioned and cacheable for years: keep them on disk so repeat searches are instant. */
        fun withDiskCache(dir: java.io.File) = TilePois(
            com.vimaps.app.routing.OsrmClient.defaultHttp.newBuilder()
                .cache(okhttp3.Cache(java.io.File(dir, "poi-tiles"), 60L * 1024 * 1024))
                .callTimeout(15, java.util.concurrent.TimeUnit.SECONDS).build(),
        )

        /** The zoom-14 tiles that cover a circle of [radius] metres around [c]. */
        fun tilesAround(c: LatLon, radius: Double): List<Pair<Int, Int>> {
            val dLat = Math.toDegrees(radius / 6_371_000.0)
            val dLon = dLat / cos(Math.toRadians(c.lat))
            val (x0, y0) = tileOf(c.lat + dLat, c.lon - dLon)
            val (x1, y1) = tileOf(c.lat - dLat, c.lon + dLon)
            return (x0..x1).flatMap { x -> (y0..y1).map { y -> x to y } }
        }

        fun tileOf(lat: Double, lon: Double): Pair<Int, Int> {
            val n = 1 shl Z
            val x = floor((lon + 180) / 360 * n).toInt()
            val r = Math.toRadians(lat)
            val y = floor((1 - ln(tan(r) + 1 / cos(r)) / PI) / 2 * n).toInt()
            return x to y
        }

        private val SHOP = setOf("bakery", "confectionery", "pastry", "beverages", "chemist")

        /**
         * Adds the tile's POIs whose OSM tag (as "key:value") is in [wanted] to [out], shaped
         * like Overpass elements so [EatsClient.parse] reads them.
         */
        fun poiElements(tile: ByteArray, tx: Int, ty: Int, wanted: Set<String>, out: JSONArray) {
            val r = Pb(tile)
            while (r.more()) {
                val (field, wire) = r.tag()
                if (field == 3 && wire == 2) {
                    val layer = Pb(r.bytes())
                    readLayer(layer, tx, ty, wanted, out)
                } else r.skip(wire)
            }
        }

        private fun readLayer(r: Pb, tx: Int, ty: Int, wanted: Set<String>, out: JSONArray) {
            var name = ""
            val keys = ArrayList<String>()
            val values = ArrayList<Any?>()
            val features = ArrayList<ByteArray>()
            var extent = 4096
            while (r.more()) {
                val (field, wire) = r.tag()
                when {
                    field == 1 && wire == 2 -> { name = String(r.bytes()); if (name != "poi") return }
                    field == 2 && wire == 2 -> features += r.bytes()
                    field == 3 && wire == 2 -> keys += String(r.bytes())
                    field == 4 && wire == 2 -> values += value(Pb(r.bytes()))
                    field == 5 && wire == 0 -> extent = r.varint().toInt()
                    else -> r.skip(wire)
                }
            }
            if (name != "poi") return
            val n = (1 shl Z).toDouble()
            for (fb in features) {
                val f = Pb(fb)
                var id = 0L
                var tags = IntArray(0)
                var geom = IntArray(0)
                while (f.more()) {
                    val (field, wire) = f.tag()
                    when {
                        field == 1 && wire == 0 -> id = f.varint()
                        field == 2 && wire == 2 -> tags = f.packed()
                        field == 4 && wire == 2 -> geom = f.packed()
                        else -> f.skip(wire)
                    }
                }
                if (geom.size < 3 || (geom[0] and 7) != 1) continue
                val props = HashMap<String, Any?>()
                var i = 0
                while (i + 1 < tags.size) { props[keys[tags[i]]] = values.getOrNull(tags[i + 1]); i += 2 }
                val sub = props["subclass"] as? String ?: continue
                val key = if (sub in SHOP) "shop" else "amenity"
                if ("$key:$sub" !in wanted && !(sub == "hospital" && "healthcare:hospital" in wanted)) continue
                val px = zig(geom[1]); val py = zig(geom[2])
                val lon = (tx + px.toDouble() / extent) / n * 360 - 180
                val lat = Math.toDegrees(atan(sinh(PI * (1 - 2 * (ty + py.toDouble() / extent) / n))))
                val t = JSONObject().put(key, sub)
                ((props["name:en"] ?: props["name"] ?: props["name:latin"]) as? String)?.takeIf { it.isNotBlank() }?.let { t.put("name", it) }
                // Planetiler ids are the OSM id × 10 plus 1 (node), 2 (way) or 3 (relation).
                val type = when (id % 10) { 2L -> "way"; 3L -> "relation"; else -> "node" }
                out.put(JSONObject().put("type", type).put("id", id / 10).put("lat", lat).put("lon", lon).put("tags", t))
            }
        }

        private fun value(r: Pb): Any? {
            var v: Any? = null
            while (r.more()) {
                val (field, wire) = r.tag()
                v = when {
                    field == 1 && wire == 2 -> String(r.bytes())
                    field == 2 && wire == 5 -> java.lang.Float.intBitsToFloat(r.fixed32())
                    field == 3 && wire == 1 -> java.lang.Double.longBitsToDouble(r.fixed64())
                    (field == 4 || field == 5) && wire == 0 -> r.varint()
                    field == 6 && wire == 0 -> r.varint().let { (it ushr 1) xor -(it and 1) }
                    field == 7 && wire == 0 -> r.varint() != 0L
                    else -> { r.skip(wire); v }
                }
            }
            return v
        }

        private fun zig(n: Int) = (n ushr 1) xor -(n and 1)
    }

    /** Just enough protobuf reading for Mapbox Vector Tiles. */
    private class Pb(val b: ByteArray) {
        var p = 0
        fun more() = p < b.size
        fun varint(): Long {
            var shift = 0; var result = 0L
            while (true) {
                val x = b[p++].toInt() and 0xff
                result = result or ((x and 0x7f).toLong() shl shift)
                if (x < 0x80) return result
                shift += 7
            }
        }
        fun tag(): Pair<Int, Int> { val t = varint().toInt(); return (t ushr 3) to (t and 7) }
        fun bytes(): ByteArray { val n = varint().toInt(); val out = b.copyOfRange(p, p + n); p += n; return out }
        fun packed(): IntArray {
            val n = varint().toInt(); val end = p + n
            val out = ArrayList<Int>()
            while (p < end) out += varint().toInt()
            return out.toIntArray()
        }
        fun fixed32(): Int { var v = 0; for (i in 0 until 4) v = v or ((b[p + i].toInt() and 0xff) shl (8 * i)); p += 4; return v }
        fun fixed64(): Long { var v = 0L; for (i in 0 until 8) v = v or ((b[p + i].toLong() and 0xff) shl (8 * i)); p += 8; return v }
        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> p += 8
                2 -> { val n = varint().toInt(); p += n }
                5 -> p += 4
                else -> throw IOException("Bad protobuf wire type $wire")
            }
        }
    }
}
