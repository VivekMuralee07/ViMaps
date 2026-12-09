package com.vimaps.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.vimaps.app.data.LatLon
import java.net.URLEncoder
import java.util.Locale

enum class RideApp(val label: String, val packageName: String) {
    UBER("Uber", "com.ubercab"),
    RAPIDO("Rapido", "com.rapido.passenger"),
}

/** One end of a ride: null [at] for pickup means "where I am now". */
data class RideEnd(val name: String, val address: String, val at: LatLon?)

/**
 * Hands a trip over to a ride-hailing app.
 *
 * Uber has a documented deep link that opens the app with the drop (and pickup) filled in.
 * Rapido publishes no such link, so ViMaps opens Rapido and copies the drop location to the
 * clipboard, ready to paste into its "Drop" field.
 */
object RideHail {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun num(d: Double) = String.format(Locale.US, "%.6f", d)

    /** Uber's setPickup link. [scheme] is "uber://?" for the app or "https://m.uber.com/ul/?" for the web. */
    fun uberLink(pickup: RideEnd?, drop: RideEnd, scheme: String = "https://m.uber.com/ul/?"): String = buildString {
        append(scheme).append("action=setPickup")
        val p = pickup?.at
        if (pickup == null || p == null) append("&pickup=my_location")
        else {
            append("&pickup[latitude]=").append(num(p.lat)).append("&pickup[longitude]=").append(num(p.lon))
            append("&pickup[nickname]=").append(enc(pickup.name))
            if (pickup.address.isNotBlank()) append("&pickup[formatted_address]=").append(enc(pickup.address))
        }
        val d = drop.at!!
        append("&dropoff[latitude]=").append(num(d.lat)).append("&dropoff[longitude]=").append(num(d.lon))
        // Uber only shows the drop in its app when a nickname or address is given.
        append("&dropoff[nickname]=").append(enc(drop.name))
        if (drop.address.isNotBlank()) append("&dropoff[formatted_address]=").append(enc(drop.address))
    }

    /** What's copied for Rapido: the name and area, which its search box finds best. */
    fun rapidoText(drop: RideEnd): String =
        if (drop.address.isBlank() || drop.address.equals(drop.name, ignoreCase = true)) drop.name else "${drop.name}, ${drop.address}"

    fun book(ctx: Context, app: RideApp, pickup: RideEnd?, drop: RideEnd) {
        val installed = ctx.packageManager.getLaunchIntentForPackage(app.packageName) != null
        when (app) {
            RideApp.UBER -> {
                val intent = if (installed) Intent(Intent.ACTION_VIEW, Uri.parse(uberLink(pickup, drop, "uber://?"))).setPackage(app.packageName)
                else Intent(Intent.ACTION_VIEW, Uri.parse(uberLink(pickup, drop)))
                start(ctx, intent) || start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(uberLink(pickup, drop))))
            }
            RideApp.RAPIDO -> {
                val clip = ctx.getSystemService(ClipboardManager::class.java)
                clip?.setPrimaryClip(ClipData.newPlainText("Drop location", rapidoText(drop)))
                if (installed) {
                    Toast.makeText(ctx, "Drop location copied. Paste it in Rapido's \"Drop\" box.", Toast.LENGTH_LONG).show()
                    start(ctx, ctx.packageManager.getLaunchIntentForPackage(app.packageName)!!)
                } else {
                    Toast.makeText(ctx, "Rapido isn't installed. Opening the Play Store.", Toast.LENGTH_SHORT).show()
                    start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${app.packageName}"))) ||
                        start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${app.packageName}")))
                }
            }
        }
    }

    private fun start(ctx: Context, i: Intent): Boolean =
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
}
