package com.vimaps.app.routing

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Learns how your real drives compare with ViMaps' traffic estimate, by hour of day. After each
 * completed drive, the ratio of actual time to estimated time for that hour is blended in
 * (newer drives count more). Used only once an hour has at least two drives, and kept between
 * 0.7× and 1.6× so one odd trip can't wreck the estimate.
 */
class TrafficCalibration(private val file: File?) {
    private val ratio = DoubleArray(24) { 1.0 }
    private val count = IntArray(24)

    init { load() }

    /** Multiplier for a drive starting at [hour] (0–23), from that hour and its neighbours. */
    fun factor(hour: Int): Double {
        var w = 0.0; var sum = 0.0
        for ((dh, weight) in listOf(0 to 1.0, -1 to 0.4, 1 to 0.4)) {
            val h = (hour + dh + 24) % 24
            if (count[h] >= 2) { w += weight; sum += weight * ratio[h] }
        }
        return if (w == 0.0) 1.0 else (sum / w).coerceIn(0.7, 1.6)
    }

    /** Drives used for [hour]'s factor (shown on the route sheet). */
    fun drives(hour: Int) = count[hour]

    /**
     * A finished drive: [estimatedSec] is what the typical-traffic estimate (without this
     * calibration) predicted for the distance actually driven; [actualSec] how long it took.
     */
    fun record(hour: Int, estimatedSec: Double, actualSec: Double) {
        if (estimatedSec < 120 || actualSec < 60) return
        val r = (actualSec / estimatedSec).coerceIn(0.5, 2.5)
        ratio[hour] = if (count[hour] == 0) r else ratio[hour] + (r - ratio[hour]) * 0.35
        count[hour]++
        save()
    }

    fun clear() {
        ratio.fill(1.0); count.fill(0)
        file?.delete()
    }

    private fun load() {
        val f = file?.takeIf { it.exists() } ?: return
        runCatching {
            val o = JSONObject(f.readText())
            val r = o.getJSONArray("ratio"); val c = o.getJSONArray("count")
            for (h in 0 until 24) { ratio[h] = r.getDouble(h); count[h] = c.getInt(h) }
        }
    }

    private fun save() {
        val f = file ?: return
        runCatching {
            f.writeText(JSONObject().put("ratio", JSONArray(ratio.toList())).put("count", JSONArray(count.toList())).toString())
        }
    }
}
