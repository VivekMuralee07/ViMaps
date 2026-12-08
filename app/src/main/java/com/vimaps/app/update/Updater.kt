package com.vimaps.app.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.vimaps.app.routing.OsrmClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** A newer ViMaps build published as a GitHub release. */
data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val size: Long,
    /** Hex SHA-256 from GitHub's asset digest, when GitHub provides one. */
    val sha256: String?,
    val pageUrl: String,
)

/**
 * In-app updates for a sideloaded app: new versions are published as GitHub releases of
 * the ViMaps repository with the APKs attached. The app downloads the APK that matches the
 * phone's CPU, checks its SHA-256, and hands it to Android's PackageInstaller.
 *
 * Android only installs an update signed with the same key as the installed app,
 * so a tampered or foreign APK can't replace ViMaps.
 */
class Updater(private val context: Context) {
    private val http: OkHttpClient = OsrmClient.defaultHttp.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    /** Returns the latest release if it's newer than [currentVersion], else null. Throws on network errors. */
    fun check(currentVersion: String): UpdateInfo? {
        val req = Request.Builder().url(LATEST_RELEASE_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", OsrmClient.USER_AGENT)
            .build()
        val body = http.newCall(req).execute().use { r ->
            if (r.code == 404) return null // no releases published yet
            if (!r.isSuccessful) throw IOException("Update server returned HTTP ${r.code}")
            r.body?.string() ?: throw IOException("Empty update response")
        }
        return parseRelease(body, currentVersion, Build.SUPPORTED_ABIS.toList())
    }

    /** Downloads the APK into the app's cache, reporting progress 0..1, and verifies its checksum. */
    fun download(info: UpdateInfo, onProgress: (Float) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() } // only ever keep the newest download
        val out = File(dir, info.apkName)
        val req = Request.Builder().url(info.apkUrl).header("User-Agent", OsrmClient.USER_AGENT).build()
        val digest = MessageDigest.getInstance("SHA-256")
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Download failed: HTTP ${r.code}")
            val body = r.body ?: throw IOException("Empty download")
            val total = body.contentLength().takeIf { it > 0 } ?: info.size
            body.byteStream().use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        done += n
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (info.sha256 != null && !info.sha256.equals(actual, ignoreCase = true)) {
            out.delete()
            throw IOException("Downloaded file is corrupted (checksum mismatch). Please try again.")
        }
        return out
    }

    /** Android 8+: the user must allow ViMaps to install apps once. */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Streams the APK into a PackageInstaller session; Android then shows its "Update" prompt. */
    fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("vimaps.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
        }
    }

    companion object {
        const val REPO = "VivekMuralee07/ViMaps"
        const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO/releases/latest"
        const val RELEASES_PAGE = "https://github.com/$REPO/releases"

        /** Messages from the installer (failures), shown in the About sheet. */
        private val _installMessages = MutableStateFlow<String?>(null)
        val installMessages: StateFlow<String?> = _installMessages
        internal fun postInstallMessage(m: String?) { _installMessages.value = m }

        fun parseRelease(json: String, currentVersion: String, abis: List<String>): UpdateInfo? {
            val o = JSONObject(json)
            if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
            val version = o.optString("tag_name").removePrefix("v").removePrefix("V")
            if (version.isBlank() || !isNewer(version, currentVersion)) return null
            val asset = pickAsset(o.optJSONArray("assets") ?: JSONArray(), abis) ?: return null
            return UpdateInfo(
                version = version,
                notes = o.optString("body").trim(),
                apkUrl = asset.getString("browser_download_url"),
                apkName = asset.getString("name"),
                size = asset.optLong("size"),
                sha256 = asset.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
                pageUrl = o.optString("html_url", RELEASES_PAGE),
            )
        }

        /** Prefers the APK built for the phone's main CPU type, then the universal APK. */
        fun pickAsset(assets: JSONArray, abis: List<String>): JSONObject? {
            val apks = (0 until assets.length()).map { assets.getJSONObject(it) }
                .filter { it.optString("name").endsWith(".apk", ignoreCase = true) }
            for (abi in abis) apks.firstOrNull { it.optString("name").contains(abi, ignoreCase = true) }?.let { return it }
            return apks.firstOrNull { it.optString("name").contains("universal", ignoreCase = true) } ?: apks.singleOrNull()
        }

        /** Compares dotted versions numerically: 1.0.10 > 1.0.9. */
        fun isNewer(candidate: String, current: String): Boolean {
            fun parts(v: String) = v.split('.', '-', '+').map { p -> p.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
            val a = parts(candidate)
            val b = parts(current)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }
}

/** Receives PackageInstaller results: shows Android's confirmation screen, or reports a failure. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.postInstallMessage(null)
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                Updater.postInstallMessage(
                    when (status) {
                        PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                            "This update is signed with a different key than the installed app. Uninstall ViMaps once, then install the new version."
                        PackageInstaller.STATUS_FAILURE_ABORTED -> "Update cancelled."
                        PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough storage space for the update."
                        else -> "Update failed. $msg".trim()
                    },
                )
            }
        }
    }
}
