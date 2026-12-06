package com.mediavault.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalCoverArtStoreTest {

    @Test
    fun compressesOversizedArtworkForMediaSession() {
        val largeBmp = Bitmap.createBitmap(1200, 1200, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until height step 2) {
                for (x in 0 until width step 2) {
                    setPixel(x, y, Color.rgb((x * 7) % 255, (y * 11) % 255, ((x + y) * 3) % 255))
                }
            }
        }
        val rawOut = ByteArrayOutputStream()
        largeBmp.compress(Bitmap.CompressFormat.PNG, 100, rawOut)
        val rawBytes = rawOut.toByteArray()
        assertTrue(rawBytes.size > 120 * 1024)

        val compressed = LocalCoverArtStore.compressArtworkForMediaSession(rawBytes)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(compressed, 0, compressed.size, bounds)
        assertTrue(maxOf(bounds.outWidth, bounds.outHeight) <= 512)
        assertTrue(compressed.size < rawBytes.size)
    }

    @Test
    fun capsCustomCoverImageEdgeAndRejectsSmallOrCorruptInput() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalCoverArtStore(context)

        val largeBmp = Bitmap.createBitmap(1600, 900, Bitmap.Config.ARGB_8888)
        largeBmp.eraseColor(Color.MAGENTA)
        val bigFile = File(context.cacheDir, "big_cover.png")
        bigFile.outputStream().use { out -> largeBmp.compress(Bitmap.CompressFormat.PNG, 100, out) }

        val saved = store.saveCustomCoverFromUri("/music/track.m4a", Uri.fromFile(bigFile))
        assertNotNull(saved)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(saved!!.absolutePath, bounds)
        assertTrue(maxOf(bounds.outWidth, bounds.outHeight) <= 800)

        val tinyFile = File(context.cacheDir, "tiny.bin").apply { writeBytes(ByteArray(32)) }
        val rejected = store.saveCustomCoverFromUri("/music/tiny.m4a", Uri.fromFile(tinyFile))
        assertNull(rejected)
        assertEquals(true, saved.delete())
    }
}
