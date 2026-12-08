package com.vimaps.app

import com.vimaps.app.update.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    private val release = """{
      "tag_name": "v1.0.5", "draft": false, "prerelease": false, "body": "Faster search",
      "html_url": "https://github.com/VivekMuralee07/ViMaps/releases/tag/v1.0.5",
      "assets": [
        {"name": "ViMaps-1.0.5-armeabi-v7a.apk", "size": 11, "browser_download_url": "https://x/v7a.apk", "digest": "sha256:aa"},
        {"name": "ViMaps-1.0.5-arm64-v8a.apk", "size": 15, "browser_download_url": "https://x/arm64.apk", "digest": "sha256:bb"},
        {"name": "ViMaps-1.0.5-universal.apk", "size": 50, "browser_download_url": "https://x/universal.apk"}
      ]}"""

    @Test fun comparesVersionsNumerically() {
        assertTrue(Updater.isNewer("1.0.10", "1.0.9"))
        assertTrue(Updater.isNewer("1.1", "1.0.9"))
        assertFalse(Updater.isNewer("1.0.4", "1.0.4"))
        assertFalse(Updater.isNewer("1.0.3", "1.0.4"))
    }

    @Test fun picksTheApkForThePhonesCpu() {
        val info = Updater.parseRelease(release, "1.0.4", listOf("arm64-v8a", "armeabi-v7a"))!!
        assertEquals("1.0.5", info.version)
        assertEquals("https://x/arm64.apk", info.apkUrl)
        assertEquals("bb", info.sha256)
        assertEquals("Faster search", info.notes)
    }

    @Test fun fallsBackToUniversalApk() {
        val info = Updater.parseRelease(release, "1.0.4", listOf("x86"))!!
        assertEquals("https://x/universal.apk", info.apkUrl)
        assertNull(info.sha256)
    }

    @Test fun noUpdateWhenAlreadyCurrent() {
        assertNull(Updater.parseRelease(release, "1.0.5", listOf("arm64-v8a")))
    }
}
