package com.vimaps.app.learn

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.vimaps.app.MainActivity
import com.vimaps.app.R
import com.vimaps.app.data.LatLon
import com.vimaps.app.nav.NavSession
import com.vimaps.app.routing.DriveDetector
import com.vimaps.app.routing.DriveFix
import com.vimaps.app.routing.DriveLearner
import com.vimaps.app.routing.RoadSpeeds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException

/** What the app and the learning service share (one copy of the learnt road speeds per app). */
object LearningStore {
    @Volatile private var speeds: RoadSpeeds? = null

    fun roadSpeeds(ctx: Context): RoadSpeeds = speeds ?: synchronized(this) {
        speeds ?: RoadSpeeds(File(ctx.applicationContext.filesDir, "road-speeds.json")).also { speeds = it }
    }

    /** Metro station positions, so metro rides aren't learnt as drives (set once the metro map loads). */
    @Volatile var metroStations: List<LatLon> = emptyList()

    /** "Stop" tapped in the learning notification. */
    val stopped = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    fun pendingDir(ctx: Context) = File(ctx.applicationContext.filesDir, "pending-drives").apply { mkdirs() }
}

/**
 * "Learn from all my drives": notices when you're driving, even without directions, and learns
 * how fast each road really goes for you. Runs as a foreground service with a quiet notification
 * (Android requires one). Idle, it only takes occasional low-power fixes; while you drive, GPS
 * every second. Drives are kept on the phone, and matched to roads when there's internet.
 * While ViMaps is navigating, navigation does the learning instead.
 */
class DriveLearningService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val detector = DriveDetector()
    private var lm: LocationManager? = null
    private var listener: LocationListener? = null
    private var gpsMode = false
    private val processing = Mutex()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            getSharedPreferences("vimaps", MODE_PRIVATE).edit().putBoolean("learnAllDrives", false).apply()
            LearningStore.stopped.tryEmit(Unit)
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        // Android only lets a location service start while ViMaps is on screen; if the system restarts
        // it later in the background this fails, and it waits until you next open ViMaps.
        runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, build(), type) }
            .onFailure { stopSelf(); return START_NOT_STICKY }
        if (lm == null) {
            lm = getSystemService(LOCATION_SERVICE) as LocationManager
            listen()
            scope.launch {
                while (isActive) {
                    delay(60_000)
                    detector.timeout(System.currentTimeMillis())?.let { saveAndProcess(it) }
                }
            }
            processPending()
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun listen() {
        val m = lm ?: return
        listener?.let { m.removeUpdates(it) }
        val l = LocationListener { onFix(it) }
        listener = l
        gpsMode = detector.wantsGps
        fun on(p: String) = runCatching { m.isProviderEnabled(p) }.getOrDefault(false)
        runCatching {
            if (gpsMode) {
                if (on(LocationManager.GPS_PROVIDER)) m.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 5f, l, Looper.getMainLooper())
            } else {
                // Idle: fixes other apps ask for (free), plus a cheap network fix every 30 s.
                m.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 5_000L, 20f, l, Looper.getMainLooper())
                if (on(LocationManager.NETWORK_PROVIDER)) m.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 30_000L, 50f, l, Looper.getMainLooper())
                else if (on(LocationManager.GPS_PROVIDER)) m.requestLocationUpdates(LocationManager.GPS_PROVIDER, 60_000L, 100f, l, Looper.getMainLooper())
            }
        }
    }

    private fun onFix(loc: Location) {
        // Navigating: the drive is learnt from the route instead.
        if (NavSession.active.value) { if (detector.state != DriveDetector.State.IDLE) { detector.reset(); listen() }; return }
        val f = DriveFix(LatLon(loc.latitude, loc.longitude), loc.time, if (loc.hasSpeed()) loc.speed.toDouble() else null,
            if (loc.hasAccuracy()) loc.accuracy.toDouble() else null)
        val trip = detector.add(f)
        if (detector.wantsGps != gpsMode) listen()
        trip?.let { saveAndProcess(it) }
    }

    private fun saveAndProcess(trip: List<DriveFix>) {
        if (detector.wantsGps != gpsMode) listen()
        val dir = LearningStore.pendingDir(this)
        runCatching { File(dir, "drive-${trip.first().timeMs}.json").writeText(DriveFix.encode(trip)) }
        processPending()
    }

    /** Matches saved drives to roads; any that fail for lack of internet wait for next time. */
    private fun processPending() {
        val ctx = applicationContext
        scope.launch(Dispatchers.IO) {
            processing.withLock { processAll(ctx) }
        }
    }

    override fun onDestroy() {
        listener?.let { lm?.removeUpdates(it) }
        listener = null; lm = null
        scope.cancel()
        super.onDestroy()
    }

    private fun build(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 2, Intent(this, DriveLearningService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav)
            .setContentTitle("Learning your roads")
            .setContentText("ViMaps notes road speeds on your drives. Stays on this phone.")
            .setColor(0xFF2EE6C5.toInt())
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Learning your roads", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Shown while ViMaps learns road speeds from your drives"
            })
        }
    }

    companion object {
        private const val CHANNEL = "learning"
        private const val NOTIFICATION_ID = 43
        private const val ACTION_STOP = "com.vimaps.app.learn.STOP"
        private const val MAX_PENDING = 30
        private const val MAX_AGE_MS = 14L * 24 * 3600_000

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, DriveLearningService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DriveLearningService::class.java))
        }

        /** Processes saved drives, oldest first; keeps the ones that need internet for later. */
        fun processAll(ctx: Context): Int {
            val dir = LearningStore.pendingDir(ctx)
            val files = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }
            // Too many waiting, or too old: drop the oldest.
            files.dropLast(MAX_PENDING).forEach { it.delete() }
            val learner = DriveLearner(LearningStore.roadSpeeds(ctx))
            var learnt = 0
            for (f in files.takeLast(MAX_PENDING)) {
                if (System.currentTimeMillis() - f.lastModified() > MAX_AGE_MS) { f.delete(); continue }
                try {
                    val trip = DriveFix.decode(f.readText())
                    learnt += learner.process(trip, LearningStore.metroStations)
                    f.delete()
                } catch (e: IOException) {
                    break // offline: try again later
                } catch (e: Exception) {
                    f.delete() // unreadable
                }
            }
            return learnt
        }
    }
}
