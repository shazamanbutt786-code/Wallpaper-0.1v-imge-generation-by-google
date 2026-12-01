package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.data.OfflineUpscaler
import com.example.data.UpscaleFactor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Lumina Walls", appName)
    }

    @Test
    fun `offline upscaler scales bitmap 2x without network`() = runTest {
        val source = Bitmap.createBitmap(64, 96, Bitmap.Config.ARGB_8888)
        val result = OfflineUpscaler.upscaleOffline(source, UpscaleFactor.X2)
        assertEquals(128, result.targetWidth)
        assertEquals(192, result.targetHeight)
        assertTrue(result.durationMs > 0L)
    }
}
