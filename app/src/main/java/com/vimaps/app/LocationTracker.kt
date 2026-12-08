package com.vimaps.app

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale

/** GPS + network location via the platform LocationManager (no Google Play Services needed). */
class LocationTracker(context: Context) {
    private val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var listener: LocationListener? = null

    @SuppressLint("MissingPermission")
    fun start(onLocation: (Location) -> Unit) {
        stop()
        val l = LocationListener { onLocation(it) }
        listener = l
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
            .forEach { provider ->
                runCatching { lm.getLastKnownLocation(provider) }.getOrNull()?.let(onLocation)
                lm.requestLocationUpdates(provider, 1000L, 1f, l, Looper.getMainLooper())
            }
    }

    fun stop() {
        listener?.let { lm.removeUpdates(it) }
        listener = null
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
