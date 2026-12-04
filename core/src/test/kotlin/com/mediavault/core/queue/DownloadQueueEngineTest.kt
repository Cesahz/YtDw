package com.mediavault.core.queue

import com.mediavault.core.engine.ProgressEvent
import com.mediavault.core.model.DownloadConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class DownloadQueueEngineTest {

    @Test
    fun `enforces network and single-slot ffmpeg semaphores across batch`() = runBlocking {
        val currentNet = AtomicInteger(0)
        val peakNet = AtomicInteger(0)
        val currentFfmpeg = AtomicInteger(0)
        val peakFfmpeg = AtomicInteger(0)

        val executor = DownloadExecutor { _, onProgress, withPostProcessSlot ->
            val netNow = currentNet.incrementAndGet()
            peakNet.accumulateAndGet(netNow, Math::max)
            onProgress(
                ProgressEvent.Downloading(
                    percent = 50f,
                    speedLabel = "2MiB/s",
                    etaSeconds = 5,
                    playlistIndex = 1,
                    playlistTotal = 1,
                    title = "Track"
                )
            )
            delay(30)
            withPostProcessSlot {
                val ffNow = currentFfmpeg.incrementAndGet()
                peakFfmpeg.accumulateAndGet(ffNow, Math::max)
                delay(25)
                currentFfmpeg.decrementAndGet()
            }
            currentNet.decrementAndGet()
        }

        val engine = DownloadQueueEngine(scope = this, executor = executor, maxConcurrentDownloads = 2)
        val urls = listOf(
            "https://youtu.be/1",
            "https://youtu.be/2",
            "https://youtu.be/3",
            "https://youtu.be/4"
        )
        engine.enqueue(urls, DownloadConfig(workers = 2))

        // Esperar finalizacion
        repeat(50) {
            if (engine.tasks.value.all { it.status == DownloadStatus.COMPLETED }) return@repeat
            delay(20)
        }

        assertTrue(engine.tasks.value.all { it.status == DownloadStatus.COMPLETED })
        assertTrue("peakNet fue ${peakNet.get()}", peakNet.get() <= 2)
        assertEquals(1, peakFfmpeg.get())
    }

    @Test
    fun `isolates failures so remaining tasks still complete`() = runBlocking {
        val executor = DownloadExecutor { task, _, _ ->
            if (task.url.endsWith("bad")) {
                throw IllegalStateException("ExtractorError")
            }
            delay(10)
        }

        val engine = DownloadQueueEngine(scope = this, executor = executor, maxConcurrentDownloads = 1)
        engine.enqueue(listOf("https://youtu.be/bad", "https://youtu.be/good"), DownloadConfig())

        repeat(30) {
            if (engine.tasks.value.all {
                    it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.FAILED
                }
            ) return@repeat
            delay(15)
        }

        val tasks = engine.tasks.value
        assertEquals(DownloadStatus.FAILED, tasks[0].status)
        assertEquals("ExtractorError", tasks[0].errorMessage)
        assertEquals(DownloadStatus.COMPLETED, tasks[1].status)
    }

    @Test
    fun `retries failed task in place without duplicating queue items`() = runBlocking {
        val attempts = AtomicInteger(0)
        val executor = DownloadExecutor { _, _, _ ->
            if (attempts.incrementAndGet() == 1) {
                throw IllegalStateException("WARNING: outdated\nERROR: Network timeout")
            }
            delay(10)
        }

        val engine = DownloadQueueEngine(scope = this, executor = executor, maxConcurrentDownloads = 1)
        val created = engine.enqueue(listOf("https://youtu.be/fregObNcHC8"), DownloadConfig())
        val taskId = created.first().id
        engine.updateMetadata(taskId, "Canción de Prueba", "https://i.ytimg.com/vi/fregObNcHC8/hqdefault.jpg")

        repeat(30) {
            if (engine.tasks.value.first().status == DownloadStatus.FAILED) return@repeat
            delay(15)
        }

        val failed = engine.tasks.value.first()
        assertEquals(1, engine.tasks.value.size)
        assertEquals("Network timeout", failed.errorMessage)
        assertEquals(1, failed.errorHistory.size)

        assertTrue(engine.retry(taskId))
        repeat(30) {
            if (engine.tasks.value.first().status == DownloadStatus.COMPLETED) return@repeat
            delay(15)
        }

        val retried = engine.tasks.value.first()
        assertEquals(1, engine.tasks.value.size)
        assertEquals(taskId, retried.id)
        assertEquals("Canción de Prueba", retried.title)
        assertEquals(2, retried.attemptCount)
        assertEquals(DownloadStatus.COMPLETED, retried.status)
    }

    @Test
    fun `retries all failed tasks in a single batch call`() = runBlocking {
        val failFirstRound = AtomicInteger(2)
        val executor = DownloadExecutor { task, _, _ ->
            if (task.url.contains("fail") && failFirstRound.getAndDecrement() > 0) {
                throw IllegalStateException("ERROR: transient")
            }
            delay(10)
        }

        val engine = DownloadQueueEngine(scope = this, executor = executor, maxConcurrentDownloads = 2)
        engine.enqueue(
            listOf("https://youtu.be/fail1", "https://youtu.be/fail2", "https://youtu.be/ok3"),
            DownloadConfig()
        )
        repeat(40) {
            if (engine.tasks.value.all { it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.FAILED }) {
                return@repeat
            }
            delay(15)
        }
        assertEquals(2, engine.tasks.value.count { it.status == DownloadStatus.FAILED })

        val retriedCount = engine.retryAllFailed()
        assertEquals(2, retriedCount)

        repeat(40) {
            if (engine.tasks.value.all { it.status == DownloadStatus.COMPLETED }) return@repeat
            delay(15)
        }
        assertTrue(engine.tasks.value.all { it.status == DownloadStatus.COMPLETED })
    }
}
