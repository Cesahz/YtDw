package com.mediavault.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppReleaseCheckerTest {

    @Test
    fun `semantic version parses standard and prerelease versions`() {
        val v1 = SemanticVersion.parse("v1.2.3")
        assertEquals(SemanticVersion(1, 2, 3, null), v1)

        val alpha = SemanticVersion.parse("0.1.0-alpha.2")
        assertEquals(SemanticVersion(0, 1, 0, "alpha.2"), alpha)

        assertNull(SemanticVersion.parse("invalid-version"))
    }

    @Test
    fun `semantic version precedence follows semver 2`() {
        val alpha1 = SemanticVersion.parse("v1.0.0-alpha.1")!!
        val alpha2 = SemanticVersion.parse("v1.0.0-alpha.2")!!
        val beta1 = SemanticVersion.parse("v1.0.0-beta.1")!!
        val stable = SemanticVersion.parse("v1.0.0")!!
        val patch = SemanticVersion.parse("v1.0.1")!!

        assertTrue(alpha2 > alpha1)
        assertTrue(beta1 > alpha2)
        assertTrue(stable > beta1)
        assertTrue(patch > stable)
    }

    @Test
    fun `parses github single release and picks arm64 apk and checksums`() {
        val json = """
            {
              "tag_name": "v1.1.0",
              "name": "YtDw v1.1.0",
              "body": "## Novedades\n- Mejora de velocidad\n- Corrección de errores",
              "prerelease": false,
              "html_url": "https://github.com/Cesahz/YtDw/releases/tag/v1.1.0",
              "assets": [
                {
                  "name": "YtDw-v1.1.0-universal.apk",
                  "size": 80000000,
                  "browser_download_url": "https://example.com/universal.apk"
                },
                {
                  "name": "YtDw-v1.1.0-arm64-v8a.apk",
                  "size": 72700000,
                  "browser_download_url": "https://example.com/arm64.apk"
                },
                {
                  "name": "SHA256SUMS.txt",
                  "size": 120,
                  "browser_download_url": "https://example.com/SHA256SUMS.txt"
                }
              ]
            }
        """.trimIndent()

        val release = GitHubReleaseParser.parseSingleRelease(json)
        assertNotNull(release)
        release!!
        assertEquals("v1.1.0", release.tagName)
        assertEquals("YtDw-v1.1.0-arm64-v8a.apk", release.apkFileName)
        assertEquals("https://example.com/arm64.apk", release.apkDownloadUrl)
        assertEquals("https://example.com/SHA256SUMS.txt", release.checksumsUrl)
        assertTrue(release.releaseNotes.contains("Mejora de velocidad"))
        assertTrue(GitHubReleaseParser.isUpdateAvailable("1.0.0", release))
        assertFalse(GitHubReleaseParser.isUpdateAvailable("1.1.0", release))
        assertFalse(GitHubReleaseParser.isUpdateAvailable("1.2.0", release))
    }

    @Test
    fun `parses release list filtering drafts and optional prereleases`() {
        val json = """
            [
              {
                "tag_name": "v2.0.0-beta.1",
                "prerelease": true,
                "draft": false,
                "assets": [
                  { "name": "YtDw-v2.0.0-beta.1-arm64-v8a.apk", "size": 70000000, "browser_download_url": "https://example.com/beta.apk" }
                ]
              },
              {
                "tag_name": "v1.2.0",
                "prerelease": false,
                "draft": false,
                "assets": [
                  { "name": "YtDw-v1.2.0-arm64-v8a.apk", "size": 71000000, "browser_download_url": "https://example.com/stable.apk" }
                ]
              }
            ]
        """.trimIndent()

        val stableOnly = GitHubReleaseParser.parseReleaseList(json, includePrereleases = false)
        assertEquals("v1.2.0", stableOnly?.tagName)

        val withPre = GitHubReleaseParser.parseReleaseList(json, includePrereleases = true)
        assertEquals("v2.0.0-beta.1", withPre?.tagName)
    }

    @Test
    fun `validates github repository slug format`() {
        assertTrue(GitHubReleaseParser.isValidRepoSlug("Cesahz/YtDw"))
        assertTrue(GitHubReleaseParser.isValidRepoSlug("org-name/repo_1.0"))
        assertFalse(GitHubReleaseParser.isValidRepoSlug("invalid"))
        assertFalse(GitHubReleaseParser.isValidRepoSlug("https://github.com/Cesahz/YtDw"))
    }
}
