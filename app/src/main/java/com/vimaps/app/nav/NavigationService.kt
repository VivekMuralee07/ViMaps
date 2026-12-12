package com.vimaps.app.nav

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.vimaps.app.LocationTracker
import com.vimaps.app.MainActivity
import com.vimaps.app.R
import com.vimaps.app.data.LatLon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Shared between the navigation service and the app's UI. */
object NavSession {
    /** GPS fixes from the foreground service (keeps arriving with the screen off). */
    val locations = MutableSharedFlow<android.location.Location>(extraBufferCapacity = 8)
    /** Next instruction for the notification: title and detail line. */
    val instruction = MutableStateFlow<Pair<String, String>?>(null)
    /** "Stop" tapped in the notification. */
    val stopRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** True while ViMaps is navigating (drive, walk or metro). */
    val active = MutableStateFlow(false)
}

/**
 * Keeps turn-by-turn navigation going when the screen is off or another app is open:
 * a location foreground service with a notification showing the next instruction.
 */
class NavigationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tracker: LocationTracker? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            NavSession.stopRequests.tryEmit(Unit)
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, build(NavSession.instruction.value), type) }
            .onFailure { stopSelf(); return START_NOT_STICKY }
        if (tracker == null) {
            tracker = LocationTracker(this).also { t -> t.start { NavSession.locations.tryEmit(it) } }
            scope.launch {
                NavSession.instruction.collect { i ->
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, build(i))
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        tracker?.stop(); tracker = null
        scope.cancel()
        super.onDestroy()
    }

    private fun build(i: Pair<String, String>?): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, NavigationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav)
            .setContentTitle(i?.first ?: "ViMaps navigation")
            .setContentText(i?.second ?: "Following your route")
            .setStyle(NotificationCompat.BigTextStyle().bigText(i?.second ?: "Following your route"))
            .setColor(0xFF2EE6C5.toInt())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Navigation", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Turn-by-turn directions while ViMaps is in the background"
            })
        }
    }

    companion object {
        private const val CHANNEL = "navigation"
        private const val NOTIFICATION_ID = 42
        private const val ACTION_STOP = "com.vimaps.app.nav.STOP"

        fun start(context: Context) {
            NavSession.active.value = true
            runCatching { ContextCompat.startForegroundService(context, Intent(context, NavigationService::class.java)) }
        }

        fun stop(context: Context) {
            NavSession.active.value = false
            context.stopService(Intent(context, NavigationService::class.java))
            NavSession.instruction.value = null
        }

        fun toLatLon(l: android.location.Location) = LatLon(l.latitude, l.longitude)
    }
}
