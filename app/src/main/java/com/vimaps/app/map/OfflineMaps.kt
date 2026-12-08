package com.vimaps.app.map

import android.content.Context
import com.vimaps.app.data.Bengaluru
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition

enum class OfflinePhase { UNKNOWN, NONE, DOWNLOADING, READY, ERROR }

data class OfflineStatus(
    val phase: OfflinePhase = OfflinePhase.UNKNOWN,
    val progress: Float = 0f,
    val bytes: Long = 0,
    val message: String? = null,
)

/**
 * Downloads the Bengaluru street map (vector tiles, fonts and icons, zoom 10–14; closer zooms
 * are drawn from zoom 14 data) so the map works without internet. Satellite imagery, search
 * and routing still need a connection.
 */
class OfflineMaps(context: Context, private val onStatus: (OfflineStatus) -> Unit) {
    private val app = context.applicationContext
    private val manager by lazy { MapLibre.getInstance(app); OfflineManager.getInstance(app) }
    private var region: OfflineRegion? = null

    /** Looks for an earlier download and reports its state. */
    fun refresh() {
        manager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                region = offlineRegions?.firstOrNull { String(it.metadata) == NAME }
                val r = region ?: return onStatus(OfflineStatus(OfflinePhase.NONE))
                r.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                    override fun onStatus(status: OfflineRegionStatus?) {
                        if (status == null) return onStatus(OfflineStatus(OfflinePhase.NONE))
                        onStatus(
                            if (status.isComplete) OfflineStatus(OfflinePhase.READY, 1f, status.completedResourceSize)
                            else OfflineStatus(OfflinePhase.NONE, progress(status), status.completedResourceSize, "Download paused. Tap Download to resume."),
                        )
                    }
                    override fun onError(error: String?) = onStatus(OfflineStatus(OfflinePhase.ERROR, message = error))
                })
            }
            override fun onError(error: String) = onStatus(OfflineStatus(OfflinePhase.ERROR, message = error))
        })
    }

    fun download() {
        region?.let { return resume(it) }
        val bounds = LatLngBounds.Builder()
            .include(LatLng(Bengaluru.SOUTH + 0.08, Bengaluru.WEST + 0.12))
            .include(LatLng(Bengaluru.NORTH - 0.08, Bengaluru.EAST - 0.12))
            .build()
        val def = OfflineTilePyramidRegionDefinition(
            StyleFactory.BASE_STYLE_URL, bounds, 10.0, 14.0, app.resources.displayMetrics.density,
        )
        onStatus(OfflineStatus(OfflinePhase.DOWNLOADING, 0f))
        manager.setOfflineMapboxTileCountLimit(20_000)
        manager.createOfflineRegion(def, NAME.toByteArray(), object : OfflineManager.CreateOfflineRegionCallback {
            override fun onCreate(offlineRegion: OfflineRegion) { region = offlineRegion; resume(offlineRegion) }
            override fun onError(error: String) = onStatus(OfflineStatus(OfflinePhase.ERROR, message = error))
        })
    }

    private fun resume(r: OfflineRegion) {
        r.setObserver(object : OfflineRegion.OfflineRegionObserver {
            override fun onStatusChanged(status: OfflineRegionStatus) {
                if (status.isComplete) {
                    r.setDownloadState(OfflineRegion.STATE_INACTIVE)
                    onStatus(OfflineStatus(OfflinePhase.READY, 1f, status.completedResourceSize))
                } else {
                    onStatus(OfflineStatus(OfflinePhase.DOWNLOADING, progress(status), status.completedResourceSize))
                }
            }
            override fun onError(error: OfflineRegionError) {
                // Connection hiccups are retried by MapLibre itself; only report the reason.
                onStatus(OfflineStatus(OfflinePhase.DOWNLOADING, message = "Retrying: ${error.message}"))
            }
            override fun mapboxTileCountLimitExceeded(limit: Long) {
                r.setDownloadState(OfflineRegion.STATE_INACTIVE)
                onStatus(OfflineStatus(OfflinePhase.ERROR, message = "Too many tiles ($limit)"))
            }
        })
        r.setDownloadState(OfflineRegion.STATE_ACTIVE)
        onStatus(OfflineStatus(OfflinePhase.DOWNLOADING))
    }

    fun pause() {
        region?.setDownloadState(OfflineRegion.STATE_INACTIVE)
        refresh()
    }

    fun delete() {
        val r = region ?: return onStatus(OfflineStatus(OfflinePhase.NONE))
        r.setDownloadState(OfflineRegion.STATE_INACTIVE)
        r.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() { region = null; onStatus(OfflineStatus(OfflinePhase.NONE)) }
            override fun onError(error: String) = onStatus(OfflineStatus(OfflinePhase.ERROR, message = error))
        })
    }

    private fun progress(s: OfflineRegionStatus) =
        if (s.requiredResourceCount > 0) (s.completedResourceCount.toFloat() / s.requiredResourceCount).coerceIn(0f, 1f) else 0f

    companion object { private const val NAME = "bengaluru-v1" }
}
