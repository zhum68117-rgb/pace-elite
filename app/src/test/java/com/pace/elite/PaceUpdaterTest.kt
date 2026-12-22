package com.pace.elite

import org.junit.Assert.*
import org.junit.Test

class PaceUpdaterTest {
    @Test fun newerVersionsCompareByNumericTriplet() {
        assertTrue(PaceUpdater.isNewerVersion("3.15.0", "3.14.0"))
        assertTrue(PaceUpdater.isNewerVersion("v3.15.1", "3.15.0"))
        assertFalse(PaceUpdater.isNewerVersion("3.14.0", "3.14.0"))
        assertFalse(PaceUpdater.isNewerVersion("3.9.9", "3.14.0"))
        assertTrue(PaceUpdater.isNewerVersion("3.14.10", "3.14.9"))
    }

    @Test fun parsesStableReleaseApkAsset() {
        val json = """
            {
              "tag_name": "v3.15.0",
              "name": "Pace Elite 3.15.0",
              "html_url": "https://github.com/zhum68117-rgb/pace-elite/releases/tag/v3.15.0",
              "assets": [
                {"name": "PaceElite-v3.15.0-preview.apk", "browser_download_url": "https://example.com/preview.apk"},
                {"name": "PaceElite-v3.15.0.apk", "browser_download_url": "https://example.com/PaceElite-v3.15.0.apk"}
              ]
            }
        """.trimIndent()
        val release = PaceUpdater.parseRelease(json)
        assertNotNull(release)
        assertEquals("3.15.0", release!!.version)
        assertEquals("https://example.com/PaceElite-v3.15.0.apk", release.apkUrl)
        assertEquals("https://github.com/zhum68117-rgb/pace-elite/releases/tag/v3.15.0", release.releaseUrl)
    }

    @Test fun fallsBackToReleasePageWhenNoApkAsset() {
        val json = """
            {"tag_name":"v3.15.0","html_url":"https://github.com/zhum68117-rgb/pace-elite/releases/tag/v3.15.0","assets":[]}
        """.trimIndent()
        val release = PaceUpdater.parseRelease(json)!!
        assertNull(release.apkUrl)
        assertEquals("https://github.com/zhum68117-rgb/pace-elite/releases/tag/v3.15.0", release.releaseUrl)
    }
}
