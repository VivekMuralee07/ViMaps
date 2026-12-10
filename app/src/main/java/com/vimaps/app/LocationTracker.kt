package com.vimaps.app

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * GPS + network location via the platform LocationManager (no Google Play Services needed).
 *
 * Battery: while navigating and moving, a fix every second; stopped (at a signal, in a jam)
 * for 20 seconds, every 4 seconds until you move again. Browsing the map, every 3 seconds.
 */
class LocationTracker(context: Context) {
    private val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var listener: LocationListener? = null
    private var onLocation: ((Location) -> Unit)? = null
    private var still = false
    private var slowSince = 0L
    private var stillAt: Location? = null

    /** Navigating wants frequent fixes; set by the screen / navigation service. */
    var navigating: Boolean = true
        set(v) { if (field != v) { field = v; restart() } }

    @SuppressLint("MissingPermission")
    fun start(onLocation: (Location) -> Unit) {
        stop()
        this.onLocation = onLocation
        val l = LocationListener { loc -> onLocation(loc); adapt(loc) }
        listener = l
        providers().forEach { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()?.let(onLocation)
        }
        request(l)
    }

    private fun providers() = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

    @SuppressLint("MissingPermission")
    private fun request(l: LocationListener) {
        val (ms, metres) = when {
            !navigating -> 3000L to 5f
            still -> 4000L to 8f
            else -> 1000L to 1f
        }
        providers().forEach { runCatching { lm.requestLocationUpdates(it, ms, metres, l, Looper.getMainLooper()) } }
    }

    private fun restart() {
        val l = listener ?: return
        lm.removeUpdates(l)
        request(l)
    }

    private fun adapt(loc: Location) {
        if (!navigating) return
        val now = System.currentTimeMillis()
        val speed = if (loc.hasSpeed()) loc.speed else null
        if (!still) {
            if (speed != null && speed < 0.8f) {
                if (slowSince == 0L) slowSince = now
                if (now - slowSince > 20_000) { still = true; stillAt = loc; restart() }
            } else slowSince = 0L
        } else {
            val moved = stillAt?.let { loc.distanceTo(it) } ?: 0f
            if ((speed != null && speed > 1.5f) || moved > 15f) { still = false; slowSince = 0L; restart() }
        }
    }

    fun stop() {
        listener?.let { lm.removeUpdates(it) }
        listener = null
        still = false; slowSince = 0L
    }
}

/** Offline, free voice guidance through Android's built-in text-to-speech (Indian English if available). */
class Voice(context: Context) {
    private var ready = false
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            val indian = Locale("en", "IN")
            if (tts.isLanguageAvailable(indian) >= TextToSpeech.LANG_AVAILABLE) tts.language = indian
            tts.setSpeechRate(0.98f)
        }
    }
    var enabled = true

    fun say(text: String) {
        if (ready && enabled) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, text.hashCode().toString())
    }

    fun shutdown() { tts.stop(); tts.shutdown() }
}
