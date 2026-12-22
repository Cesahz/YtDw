package com.mediavault.core.v100

import com.mediavault.core.update.GitHubReleaseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V100CoreTest {

    private val dualFlavorReleaseJson = """
        {
          "tag_name": "v1.0.0",
          "name": "YtDw v1.0.0",
          "body": "Bilingual UI and FOSS flavor release.",
          "html_url": "https://github.com/Cesahz/YtDw/releases/tag/v1.0.0",
          "prerelease": false,
          "assets": [
            {
              "name": "YtDw-v1.0.0-arm64-v8a.apk",
              "browser_download_url": "https://github.com/Cesahz/YtDw/releases/download/v1.0.0/YtDw-v1.0.0-arm64-v8a.apk",
              "size": 42000000
            },
            {
              "name": "YtDw-v1.0.0-foss-arm64-v8a.apk",
              "browser_download_url": "https://github.com/Cesahz/YtDw/releases/download/v1.0.0/YtDw-v1.0.0-foss-arm64-v8a.apk",
              "size": 39500000
            },
            {
              "name": "YtDw-delta-from-v0.5.4-to-v1.0.0.ydelta",
              "browser_download_url": "https://github.com/Cesahz/YtDw/releases/download/v1.0.0/YtDw-delta-from-v0.5.4-to-v1.0.0.ydelta",
              "size": 1200000
            },
            {
              "name": "YtDw-foss-delta-from-v0.5.4-to-v1.0.0.ydelta",
              "browser_download_url": "https://github.com/Cesahz/YtDw/releases/download/v1.0.0/YtDw-foss-delta-from-v0.5.4-to-v1.0.0.ydelta",
              "size": 1150000
            },
            {
              "name": "SHA256SUMS.txt",
              "browser_download_url": "https://github.com/Cesahz/YtDw/releases/download/v1.0.0/SHA256SUMS.txt",
              "size": 512
            }
          ]
        }
    """.trimIndent()

    private val legacySingleFlavorJson = """
        {
          "tag_name": "v0.5.4",
          "name": "YtDw v0.5.4",
          "body": "Legacy single-flavor release.",
          "html_url": "https://github.com/Cesahz/YtDw/releases/tag/v0.5.4",
          "prerelease": false,
          "assets": [
            {
              "name": "YtDw-v0.5.4-arm64-v8a.apk",
              "browser_download_url": "https://github.com/Cesahz/YtDw/releases/download/v0.5.4/YtDw-v0.5.4-arm64-v8a.apk",
              "size": 41000000
            }
          ]
        }
    """.trimIndent()

    private val atomFeedXml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom">
          <entry>
            <id>tag:github.com,2008:Repository/1/v1.0.0</id>
            <title>YtDw v1.0.0</title>
            <link rel="alternate" type="text/html" href="https://github.com/Cesahz/YtDw/releases/tag/v1.0.0"/>
            <content type="html">&lt;p&gt;Release notes&lt;/p&gt;</content>
          </entry>
        </feed>
    """.trimIndent()

    @Test
    fun parseSingleReleaseSelectsFlavorSpecificApkAndDeltaPatch() {
        val fullRelease = GitHubReleaseParser.parseSingleRelease(dualFlavorReleaseJson, preferFoss = false)
        assertNotNull(fullRelease)
        val full = requireNotNull(fullRelease)
        assertEquals("YtDw-v1.0.0-arm64-v8a.apk", full.apkFileName)
        assertEquals(1, full.deltaPatches.size)
        assertEquals("YtDw-delta-from-v0.5.4-to-v1.0.0.ydelta", full.deltaPatches.single().fileName)
        assertEquals("v0.5.4", full.deltaPatches.single().fromTag)

        val fossRelease = GitHubReleaseParser.parseSingleRelease(dualFlavorReleaseJson, preferFoss = true)
        assertNotNull(fossRelease)
        val foss = requireNotNull(fossRelease)
        assertEquals("YtDw-v1.0.0-foss-arm64-v8a.apk", foss.apkFileName)
        assertEquals(1, foss.deltaPatches.size)
        assertEquals("YtDw-foss-delta-from-v0.5.4-to-v1.0.0.ydelta", foss.deltaPatches.single().fileName)
        assertEquals("v0.5.4", foss.deltaPatches.single().fromTag)
    }

    @Test
    fun parseSingleReleaseNeverSelectsGmsApkForFossInstallOnLegacyRelease() {
        val fullRelease = GitHubReleaseParser.parseSingleRelease(legacySingleFlavorJson, preferFoss = false)
        assertNotNull(fullRelease)
        assertEquals("YtDw-v0.5.4-arm64-v8a.apk", requireNotNull(fullRelease).apkFileName)

        val fossRelease = GitHubReleaseParser.parseSingleRelease(legacySingleFlavorJson, preferFoss = true)
        assertNull(fossRelease)
    }

    @Test
    fun parseAtomFeedBuildsFlavorSpecificDownloadUrls() {
        val fullRelease = GitHubReleaseParser.parseAtomFeed(
            xml = atomFeedXml,
            repoSlug = "Cesahz/YtDw",
            includePrereleases = false,
            preferFoss = false
        )
        assertNotNull(fullRelease)
        assertEquals("YtDw-v1.0.0-arm64-v8a.apk", requireNotNull(fullRelease).apkFileName)
        assertTrue(fullRelease.apkDownloadUrl.endsWith("/v1.0.0/YtDw-v1.0.0-arm64-v8a.apk"))

        val fossRelease = GitHubReleaseParser.parseAtomFeed(
            xml = atomFeedXml,
            repoSlug = "Cesahz/YtDw",
            includePrereleases = false,
            preferFoss = true
        )
        assertNotNull(fossRelease)
        assertEquals("YtDw-v1.0.0-foss-arm64-v8a.apk", requireNotNull(fossRelease).apkFileName)
        assertTrue(fossRelease.apkDownloadUrl.endsWith("/v1.0.0/YtDw-v1.0.0-foss-arm64-v8a.apk"))
    }
}
