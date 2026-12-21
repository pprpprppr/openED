package org.opened.app.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseUpdateCheckerTest {

    @Test
    fun isNewerVersionComparesSemverCorrectly() {
        assertTrue(ReleaseUpdateChecker.isNewerVersion("v1.19.0", "1.18.0"))
        assertTrue(ReleaseUpdateChecker.isNewerVersion("1.18.1", "1.18.0"))
        assertTrue(ReleaseUpdateChecker.isNewerVersion("v2.0.0", "1.99.99"))
        assertFalse(ReleaseUpdateChecker.isNewerVersion("v1.18.0", "1.18.0"))
        assertFalse(ReleaseUpdateChecker.isNewerVersion("v1.17.9", "1.18.0"))
        assertFalse(ReleaseUpdateChecker.isNewerVersion("1.18.0-beta1", "1.18.0"))
    }

    @Test
    fun evaluateReleaseJsonSelectsPlatformSpecificInstaller() {
        val raw = """
            {
              "tag_name": "v1.20.0",
              "name": "openED v1.20.0",
              "html_url": "https://github.com/pprpprppr/openED/releases/tag/v1.20.0",
              "assets": [
                {"name": "app-release.apk", "browser_download_url": "https://example.com/app-release.apk"},
                {"name": "openED-1.20.0-linux-amd64.deb", "browser_download_url": "https://example.com/linux.deb"},
                {"name": "openED-1.20.0-windows-x64.exe", "browser_download_url": "https://example.com/win.exe"}
              ]
            }
        """.trimIndent()

        val android = ReleaseUpdateChecker.evaluateReleaseJson(raw, currentVersion = "1.19.0", platform = UpdatePlatform.ANDROID)
        assertTrue(android.hasUpdate)
        assertEquals("https://example.com/app-release.apk", android.downloadUrl)

        val linux = ReleaseUpdateChecker.evaluateReleaseJson(raw, currentVersion = "1.19.0", platform = UpdatePlatform.LINUX)
        assertEquals("https://example.com/linux.deb", linux.downloadUrl)

        val windows = ReleaseUpdateChecker.evaluateReleaseJson(raw, currentVersion = "1.19.0", platform = UpdatePlatform.WINDOWS)
        assertEquals("https://example.com/win.exe", windows.downloadUrl)

        val current = ReleaseUpdateChecker.evaluateReleaseJson(raw, currentVersion = "1.20.0", platform = UpdatePlatform.ANDROID)
        assertFalse(current.hasUpdate)
    }
}
