package com.vimaps.app.map

import android.content.Context
import com.vimaps.app.routing.OsrmClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/** Downloads the free OpenFreeMap base style once and keeps a copy for offline starts. */
class StyleRepository(private val context: Context) {
    private val cache = File(context.filesDir, "base-style.json")
    private val built = HashMap<Pair<MapMode, Boolean>, String>()

    suspend fun style(mode: MapMode, kannada: Boolean = false): String = withContext(Dispatchers.IO) {
        built[mode to kannada]?.let { return@withContext it }
        val base = try {
            OsrmClient.defaultHttp.newCall(
                Request.Builder().url(StyleFactory.BASE_STYLE_URL).header("User-Agent", OsrmClient.USER_AGENT).build(),
            ).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
                ?.also { cache.writeText(it) }
        } catch (e: Exception) { null } ?: cache.takeIf { it.exists() }?.readText()
            ?: throw IllegalStateException("Map style unavailable: check your internet connection")
        StyleFactory.build(base, mode, kannada).also { built[mode to kannada] = it }
    }
}
