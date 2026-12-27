package com.gggnet.gweather

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class UpdateHelperTest {
    private fun release() = JSONObject("""{
        "tag_name":"v13.22","body":"GWeather","assets":[
          {"name":"GWeather_V1.7.ipa","id":1,"size":10},
          {"name":"GWeather_V13.22-unsigned.apk","id":2,"size":10},
          {"name":"GWeather_V13.22.apk","id":3,"size":100,"browser_download_url":"https://example.org/other.apk"}
        ]}""")

    @Test fun onlyMatchingGggApkFromOwnRepository() {
        val result = UpdateHelper.parseRelease(release(), "13.9") as UpdateHelper.UpdateCheck.Available
        assertEquals("https://api.github.com/repos/ynkdqe/thoi-tiet-am-lich/releases/assets/3", result.info.apkUrl)
        assertEquals("v13.22", result.info.versionName)
        assertEquals(100L, result.info.sizeBytes)
    }

    @Test fun iosOnlyReleaseUsesTheCarriedApkVersion() {
        val ios = release().put("tag_name", "ios-v2.0.0")
        ios.getJSONArray("assets").getJSONObject(2).put("name", "GWeather_V1.2.10.apk")
        assertTrue(UpdateHelper.parseRelease(ios, "1.2.10") is UpdateHelper.UpdateCheck.UpToDate)
        val update = UpdateHelper.parseRelease(ios, "1.2.9") as UpdateHelper.UpdateCheck.Available
        assertEquals("v1.2.10", update.info.versionName)
        assertFalse(UpdateHelper.isNewer("1.1.0", "1.1"))
    }

    @Test fun redirectsOnlyAllowGithubAssetHosts() {
        assertTrue(UpdateHelper.trustedDownloadLocation("https://release-assets.githubusercontent.com/path?token=example"))
        assertFalse(UpdateHelper.trustedDownloadLocation("https://release-assets.githubusercontent.com.example.org/path"))
        assertFalse(UpdateHelper.trustedDownloadLocation("http://objects.githubusercontent.com/path"))
        assertFalse(UpdateHelper.trustedDownloadLocation("https://example.org@objects.githubusercontent.com/path"))
    }

    @Test fun noPromptForOldOrInvalidReleases() {
        for (installed in listOf("13.22", "13.23", "14.0")) {
            assertTrue(UpdateHelper.parseRelease(release(), installed) is UpdateHelper.UpdateCheck.UpToDate)
        }
        for (invalid in listOf(release().put("draft", true), release().put("prerelease", true),
            release().put("tag_name", "v14"), release().put("tag_name", "v13.23"),
            release().apply { getJSONArray("assets").getJSONObject(2).put("size", 0) })) {
            assertSame(UpdateHelper.UpdateCheck.Failed, UpdateHelper.parseRelease(invalid, "13.21"))
        }
    }
}
