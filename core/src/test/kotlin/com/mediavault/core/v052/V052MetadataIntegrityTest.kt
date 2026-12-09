package com.mediavault.core.v052

import com.mediavault.core.engine.CommandBuilder
import com.mediavault.core.engine.YtDlpOutputParser
import com.mediavault.core.library.MetadataIntegrityGuard
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.queue.DownloadExecutor
import com.mediavault.core.queue.DownloadQueueEngine
import com.mediavault.core.storage.VaultPathPolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V052MetadataIntegrityTest {

    @Test
    fun outputParserExtractsMoveFilesPostProcessAndRemapsTempPaths() {
        val ppLine = "[MV_PP]|finished|/storage/emulated/0/Download/YtDw/audio/Rock/Mac DeMarco - Heart To Heart.m4a"
        assertEquals(
            "/storage/emulated/0/Download/YtDw/audio/Rock/Mac DeMarco - Heart To Heart.m4a",
            YtDlpOutputParser.extractOutputPath(ppLine)
        )

        val moveLine =
            """[MoveFiles] Moving file "/storage/emulated/0/Download/YtDw/.tmp/Rock/Song "A".m4a" to "/storage/emulated/0/Download/YtDw/audio/Rock/Song "A".m4a""""
        assertEquals(
            """/storage/emulated/0/Download/YtDw/audio/Rock/Song "A".m4a""",
            YtDlpOutputParser.extractOutputPath(moveLine)
        )

        val metaLine = """[Metadata] Adding metadata to "/storage/emulated/0/Download/YtDw/audio/General/Track.m4a""""
        assertEquals(
            "/storage/emulated/0/Download/YtDw/audio/General/Track.m4a",
            YtDlpOutputParser.extractOutputPath(metaLine)
        )

        val remapped = YtDlpOutputParser.remapTempPathToHome(
            capturedPath = "/storage/emulated/0/Download/YtDw/.tmp/Rock/Heart To Heart.m4a",
            tempDir = "/storage/emulated/0/Download/YtDw/.tmp",
            homeDir = "/storage/emulated/0/Download/YtDw/audio"
        )
        assertEquals("/storage/emulated/0/Download/YtDw/audio/Rock/Heart To Heart.m4a", remapped)
        assertNull(
            YtDlpOutputParser.remapTempPathToHome(
                capturedPath = "/storage/emulated/0/Download/YtDw/audio/Rock/Heart To Heart.m4a",
                tempDir = "/storage/emulated/0/Download/YtDw/.tmp",
                homeDir = "/storage/emulated/0/Download/YtDw/audio"
            )
        )
    }

    @Test
    fun commandBuilderIncludesPostProcessTemplateForExactFilepathCapture() {
        val policy = VaultPathPolicy("/storage/emulated/0/Download/YtDw")
        val args = CommandBuilder.build(
            url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            config = DownloadConfig(mode = MediaMode.AUDIO),
            paths = policy
        )
        assertTrue(args.contains(YtDlpOutputParser.POSTPROCESS_TEMPLATE))
    }

    @Test
    fun integrityGuardRejectsGenericNoiseOverlapAndHandlesAccentsAndUnicode() {
        // Dos canciones distintas con "Official Video" NO deben considerarse compatibles
        assertFalse(
            MetadataIntegrityGuard.areTitlesCompatible(
                indexedTitle = "The Neighbourhood - Sweater Weather (Official Video)",
                fileBaseName = "Mac DeMarco - Heart To Heart (Official Video)"
            )
        )
        // Tildes y mayúsculas sí coinciden
        assertTrue(
            MetadataIntegrityGuard.areTitlesCompatible(
                indexedTitle = "Canción Animal - Soda Stereo",
                fileBaseName = "Soda Stereo - Cancion Animal (Remastered)"
            )
        )
        // Vacío nunca devuelve true por accidente
        assertFalse(MetadataIntegrityGuard.areTitlesCompatible("", "Heart To Heart"))
        assertFalse(MetadataIntegrityGuard.areTitlesCompatible("Official Video HD", "Official Audio 4K"))
    }

    @Test
    fun integrityGuardDetectsCrossedMetadataWhileProtectingUserEditsAndRawFiles() {
        // Caso real de cruce por descarga concurrente con portada automática sp_
        assertTrue(
            MetadataIntegrityGuard.isMetadataClearlyCrossed(
                rawFileBaseName = "Mac DeMarco - Heart To Heart",
                embeddedTitle = "Heart To Heart",
                embeddedArtist = "Mac DeMarco",
                storedCleanTitle = "Sweater Weather",
                storedArtist = "The Neighbourhood",
                storedCoverPath = "/storage/emulated/0/Download/YtDw/.meta/covers/sp_2QjOHCTQ1Jl3zawyYOpxh6.jpg",
                hasCrossedDownloadIndex = true
            )
        )

        // Portada personalizada elegida manualmente por el usuario (custom_...) nunca se toca
        assertFalse(
            MetadataIntegrityGuard.isMetadataClearlyCrossed(
                rawFileBaseName = "Mac DeMarco - Heart To Heart",
                embeddedTitle = "Heart To Heart",
                embeddedArtist = "Mac DeMarco",
                storedCleanTitle = "Mi Título Personalizado",
                storedArtist = "Otro",
                storedCoverPath = "/storage/emulated/0/Download/YtDw/.meta/covers/custom_abc123.jpg",
                hasCrossedDownloadIndex = false
            )
        )

        // Archivo sin nombre identificable (AUD-...) nunca se resetea
        assertFalse(
            MetadataIntegrityGuard.isMetadataClearlyCrossed(
                rawFileBaseName = "AUD-20260501-WA0001",
                embeddedTitle = null,
                embeddedArtist = null,
                storedCleanTitle = "Heart To Heart",
                storedArtist = "Mac DeMarco",
                storedCoverPath = "/storage/emulated/0/Download/YtDw/.meta/covers/hd_1234.jpg",
                hasCrossedDownloadIndex = false
            )
        )

        // Canción japonesa donde coincide el artista no debe ser falso positivo
        assertFalse(
            MetadataIntegrityGuard.isMetadataClearlyCrossed(
                rawFileBaseName = "YOASOBI「アイドル」Official Music Video",
                embeddedTitle = null,
                embeddedArtist = "YOASOBI",
                storedCleanTitle = "Idol",
                storedArtist = "YOASOBI",
                storedCoverPath = "/storage/emulated/0/Download/YtDw/.meta/covers/sp_12345.jpg",
                hasCrossedDownloadIndex = false
            )
        )
    }

    @Test
    fun itunesMatcherRejectsUnrelatedCoversAndAcceptsValidMatches() {
        assertTrue(
            MetadataIntegrityGuard.isItunesResultMatch(
                queryTitle = "Heart To Heart",
                queryArtist = "Mac DeMarco",
                resultTrackName = "Heart to Heart",
                resultArtistName = "Mac DeMarco"
            )
        )
        assertFalse(
            MetadataIntegrityGuard.isItunesResultMatch(
                queryTitle = "Heart To Heart",
                queryArtist = "Mac DeMarco",
                resultTrackName = "Heart to Heart",
                resultArtistName = "Kenny Loggins"
            )
        )
        assertFalse(
            MetadataIntegrityGuard.isItunesResultMatch(
                queryTitle = "Sweater Weather",
                queryArtist = "The Neighbourhood",
                resultTrackName = "Completely Different Track",
                resultArtistName = "Random Artist"
            )
        )
    }

    @Test
    fun queueEngineReceivesPrefilledTitleBeforeLaunchingExecutor() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val observedTitle = CompletableDeferred<String>()
            val observedThumb = CompletableDeferred<String?>()
            val executor = DownloadExecutor { task, _, _ ->
                observedTitle.complete(task.title)
                observedThumb.complete(task.thumbnailUrl)
            }
            val engine = DownloadQueueEngine(scope = scope, executor = executor)
            val url = "https://www.youtube.com/watch?v=fregObNcHC8"
            engine.enqueue(
                urls = listOf(url),
                config = DownloadConfig(mode = MediaMode.AUDIO),
                prefilledMeta = mapOf(url to ("Nirvana - The Man Who Sold The World" to "https://cdn.example/cover.jpg"))
            )

            assertEquals("Nirvana - The Man Who Sold The World", withTimeout(3_000L) { observedTitle.await() })
            assertEquals("https://cdn.example/cover.jpg", withTimeout(3_000L) { observedThumb.await() })
        } finally {
            scope.cancel()
        }
    }
}
