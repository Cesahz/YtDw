package com.mediavault.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AtomFeedReleaseParserTest {

    private val sampleAtom = """
        <?xml version="1.0" encoding="UTF-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom">
          <entry>
            <id>tag:github.com,2008:Repository/12345/v0.2.3-rc.2</id>
            <link rel="alternate" type="text/html" href="https://github.com/Cesahz/YtDw/releases/tag/v0.2.3-rc.2"/>
            <title>YtDw v0.2.3-rc.2</title>
            <content type="html">&lt;p&gt;Correcciones de estabilidad&lt;/p&gt;</content>
          </entry>
          <entry>
            <id>tag:github.com,2008:Repository/12345/v0.2.2</id>
            <link rel="alternate" type="text/html" href="https://github.com/Cesahz/YtDw/releases/tag/v0.2.2"/>
            <title>YtDw v0.2.2</title>
            <content type="html">&lt;p&gt;Lanzamiento estable&lt;/p&gt;</content>
          </entry>
        </feed>
    """.trimIndent()

    @Test
    fun parseAtomFeedFiltersPrereleasesWhenDisabled() {
        val stable = GitHubReleaseParser.parseAtomFeed(sampleAtom, "Cesahz/YtDw", includePrereleases = false)
        assertNotNull(stable)
        assertEquals("v0.2.2", stable!!.tagName)
        assertEquals("https://github.com/Cesahz/YtDw/releases/download/v0.2.2/YtDw-v0.2.2-arm64-v8a.apk", stable.apkDownloadUrl)
        assertEquals("https://github.com/Cesahz/YtDw/releases/download/v0.2.2/SHA256SUMS.txt", stable.checksumsUrl)
    }

    @Test
    fun parseAtomFeedSelectsPrereleaseWhenEnabled() {
        val pre = GitHubReleaseParser.parseAtomFeed(sampleAtom, "Cesahz/YtDw", includePrereleases = true)
        assertNotNull(pre)
        assertEquals("v0.2.3-rc.2", pre!!.tagName)
        assertTrue(pre.isPrerelease)
        assertEquals("Correcciones de estabilidad", pre.releaseNotes)
    }
}
