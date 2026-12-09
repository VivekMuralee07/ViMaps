package com.vimaps.app.data

import com.vimaps.app.routing.OsrmClient
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * One gateway for every OpenStreetMap (Overpass) lookup in the app.
 *
 * Public Overpass servers allow only ~2 queries at a time per phone and answer 429 "Too many
 * requests" beyond that. Opening directions fires several lookups at once (flyovers for each
 * route option, things along the route, buses), so a lookup made right after, such as food
 * near the destination, used to be refused. Here each server gets at most 2 queries at a time,
 * a busy or failing server is rested briefly, and the query moves on to the next public
 * instance of the same OpenStreetMap data.
 */
object Overpass {
    val SERVERS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
    )
    private const val PER_SERVER = 2
    private val slots = SERVERS.associateWith { Semaphore(PER_SERVER, true) }
    private val restUntil = ConcurrentHashMap<String, Long>()
    private val baseHttp: OkHttpClient = OsrmClient.defaultHttp

    /** Runs [query] (Overpass QL) and returns the JSON text. [timeoutSec] bounds one server's answer. */
    fun query(query: String, timeoutSec: Long = 60, rounds: Int = 3): String {
        val http = baseHttp.newBuilder().readTimeout(timeoutSec, TimeUnit.SECONDS).callTimeout(timeoutSec + 10, TimeUnit.SECONDS).build()
        var last: Exception? = null
        for (round in 0 until rounds) {
            for (server in SERVERS) {
                if ((restUntil[server] ?: 0L) > System.currentTimeMillis() && round < 2) continue
                val slot = slots.getValue(server)
                // First pass: only servers with a free slot. Later passes wait a little for one.
                if (!slot.tryAcquire(if (round == 0) 0L else 6L, TimeUnit.SECONDS)) continue
                try {
                    val req = Request.Builder().url(server).header("User-Agent", OsrmClient.USER_AGENT)
                        .post(FormBody.Builder().add("data", query).build()).build()
                    http.newCall(req).execute().use { r ->
                        val body = r.body?.string()
                        when {
                            r.isSuccessful && body != null && !isRuntimeError(body) -> return body
                            r.code == 429 || r.code in 502..504 || (body != null && isRuntimeError(body)) -> {
                                restUntil[server] = System.currentTimeMillis() + 20_000
                                last = IOException("Overpass busy (HTTP ${r.code})")
                            }
                            else -> last = IOException("Overpass HTTP ${r.code}")
                        }
                    }
                } catch (e: IOException) {
                    restUntil[server] = System.currentTimeMillis() + 15_000
                    last = e
                } finally {
                    slot.release()
                }
            }
            if (round < rounds - 1) Thread.sleep(1_500L * (round + 1))
        }
        throw last ?: IOException("All OpenStreetMap servers are busy. Try again in a minute.")
    }

    /** Overpass reports timeouts and memory limits inside an HTTP 200 answer. */
    fun isRuntimeError(body: String): Boolean {
        val head = body.take(600)
        return head.contains("\"remark\"") && (head.contains("runtime error") || head.contains("Query timed out") || head.contains("out of memory"))
    }
}
