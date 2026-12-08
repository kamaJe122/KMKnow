package com.kamaje122.kmknow

import com.kamaje122.kmknow.update.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun parsesGithubReleaseAndDetectsNewerVersion() {
        val releaseJson = """
            {
              "tag_name": "v1.0.3-b3",
              "name": "KM Know v1.0.3",
              "body": "新增浮窗字級設定 [build:3]",
              "html_url": "https://github.com/kamaJe122/KMKnow/releases/tag/v1.0.3-b3",
              "assets": [
                {
                  "name": "KM-Know-v1.0.3.apk",
                  "size": 8421000,
                  "browser_download_url": "https://github.com/kamaJe122/KMKnow/releases/download/v1.0.3-b3/KM-Know-v1.0.3.apk"
                }
              ]
            }
        """.trimIndent()

        val newer = AppUpdater.parseReleaseJson(releaseJson, localVersionCode = 1, localVersionName = "1.0.1")
        assertTrue(newer.hasNewerUpdate)
        assertEquals("1.0.3", newer.cleanVersion)
        assertEquals(3, newer.remoteVersionCode)

        val same = AppUpdater.parseReleaseJson(releaseJson, localVersionCode = 3, localVersionName = "1.0.3")
        assertFalse(same.hasNewerUpdate)
    }

    @Test
    fun parsesV1DotPatchTagFormat() {
        assertEquals(5, AppUpdater.parseRemoteVersionCode("v1.0.5", ""))
        assertEquals(8, AppUpdater.parseRemoteVersionCode("v1.2.0-b8", ""))
    }
}
