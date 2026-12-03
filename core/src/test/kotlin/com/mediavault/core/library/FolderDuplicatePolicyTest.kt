package com.mediavault.core.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FolderDuplicatePolicyTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun findsExactByteDuplicatesEvenWithGeneratedNumericSuffixesAndProtectsOriginal() {
        val dir = tempFolder.newFolder("randoms")
        val content = "fake-mp3-audio-payload-identical-bytes-0123456789".repeat(200).toByteArray()
        val original = File(dir, "Here Without You.mp3").apply {
            writeBytes(content)
            setLastModified(1_700_000_000_000L)
        }
        val copy1 = File(dir, "Here Without You_4821.mp3").apply {
            writeBytes(content)
            setLastModified(1_700_000_100_000L)
        }
        val copy2 = File(dir, "Here Without You (1).mp3").apply {
            writeBytes(content)
            setLastModified(1_700_000_200_000L)
        }
        val differentSameSize = File(dir, "Other Track.mp3").apply {
            writeBytes(content.copyOf().also { it[0] = 'X'.code.toByte() })
            setLastModified(1_700_000_050_000L)
        }

        val candidates = listOf(copy2, copy1, differentSameSize, original).map { f ->
            FolderFileCandidate(
                path = f.absolutePath,
                name = f.name,
                folderName = "randoms",
                sizeBytes = f.length(),
                lastModified = f.lastModified()
            )
        }

        val report = FolderDuplicatePolicy.findDuplicates(candidates)

        assertEquals(1, report.groups.size)
        val group = report.groups.first()
        assertEquals(original.absolutePath, group.keeper.path)
        assertEquals(setOf(copy1.absolutePath, copy2.absolutePath), report.redundantPaths)
        assertFalse(differentSameSize.absolutePath in report.allDuplicatePaths)
        assertEquals(content.size.toLong() * 2L, report.totalReclaimableBytes)
        assertEquals(original.absolutePath, report.keeperByRedundantPath[copy1.absolutePath])
        assertEquals(original.absolutePath, report.keeperByRedundantPath[copy2.absolutePath])
    }

    @Test
    fun detectsCopySuffixesAccuratelyWithoutFalsePositives() {
        assertTrue(FolderDuplicatePolicy.hasGeneratedCopySuffix("Song_4821.mp3"))
        assertTrue(FolderDuplicatePolicy.hasGeneratedCopySuffix("Song (1).m4a"))
        assertTrue(FolderDuplicatePolicy.hasGeneratedCopySuffix("Song - copia.mp4"))
        assertFalse(FolderDuplicatePolicy.hasGeneratedCopySuffix("Song 2026.mp3"))
        assertFalse(FolderDuplicatePolicy.hasGeneratedCopySuffix("Nirvana - Live.m4a"))
    }

    @Test
    fun prefersVaultFileOverMappedExternalAsKeeperWhenCrossFolderDuplicateExists() {
        val vaultCopy = FolderFileCandidate(
            path = "/Download/YtDw/audio/randoms/track.mp3",
            name = "track.mp3",
            folderName = "randoms",
            sizeBytes = 5_000_000L,
            lastModified = 1_700_000_500_000L,
            isMappedExternal = false
        )
        val externalCopy = FolderFileCandidate(
            path = "/Download/track.mp3",
            name = "track.mp3",
            folderName = "Download",
            sizeBytes = 5_000_000L,
            lastModified = 1_700_000_000_000L,
            isMappedExternal = true
        )

        val report = FolderDuplicatePolicy.findDuplicates(
            candidates = listOf(externalCopy, vaultCopy),
            signatureProvider = { "5000000:samehash" }
        )

        assertEquals(1, report.groups.size)
        assertEquals(vaultCopy.path, report.groups.first().keeper.path)
        assertEquals(setOf(externalCopy.path), report.redundantPaths)
    }

    @Test
    fun nextUniqueFilenameUsesCleanNumberingOnlyOnCollision() {
        val existing = setOf("song.mp3", "song (2).mp3")
        assertEquals("Song (3).mp3", FolderDuplicatePolicy.nextUniqueFilename(existing, "Song.mp3"))
        assertEquals("Other.mp3", FolderDuplicatePolicy.nextUniqueFilename(existing, "Other.mp3"))
    }

    @Test
    fun signatureHandlesEmptyOrMissingFileSafely() {
        val missing = File(tempFolder.root, "nope.mp3")
        val empty = File(tempFolder.root, "empty.mp3").apply { createNewFile() }
        val real = File(tempFolder.root, "real.mp3").apply { writeText("audio-data") }

        assertEquals(null, FolderDuplicatePolicy.computeFastContentSignature(missing))
        assertEquals(null, FolderDuplicatePolicy.computeFastContentSignature(empty))
        assertNotNull(FolderDuplicatePolicy.computeFastContentSignature(real))
    }
}
