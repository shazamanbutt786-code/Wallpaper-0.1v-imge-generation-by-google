package com.example.data

import android.app.WallpaperManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class WallpaperTarget {
    HOME,
    LOCK,
    BOTH
}

class WallpaperStorageManager(private val context: Context) {

    private val wallpapersDir: File
        get() = File(context.filesDir, "wallpapers").apply {
            if (!exists()) mkdirs()
        }

    fun getLocalFile(fileName: String): File = File(wallpapersDir, fileName)

    suspend fun saveBitmapLocally(bitmap: Bitmap, fileName: String): File = withContext(Dispatchers.IO) {
        val outFile = getLocalFile(fileName)
        FileOutputStream(outFile).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
        }
        outFile
    }

    suspend fun deleteLocalFile(fileName: String) = withContext(Dispatchers.IO) {
        val file = getLocalFile(fileName)
        if (file.exists()) {
            file.delete()
        }
    }

    suspend fun loadBitmapFromSource(source: WallpaperSource): Bitmap? = withContext(Dispatchers.IO) {
        when (source) {
            is WallpaperSource.Bundled -> BitmapFactory.decodeResource(context.resources, source.resId)
            is WallpaperSource.LocalFile -> {
                if (source.file.exists()) BitmapFactory.decodeFile(source.file.absolutePath) else null
            }
        }
    }

    suspend fun loadBitmapFromUri(uri: Uri, maxEdge: Int = 1600): Bitmap? = withContext(Dispatchers.IO) {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        var sampleSize = 1
        val longest = maxOf(boundsOptions.outWidth, boundsOptions.outHeight)
        while (longest / sampleSize > maxEdge) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }

    suspend fun applyWallpaper(bitmap: Bitmap, target: WallpaperTarget): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val manager = WallpaperManager.getInstance(context)
            when (target) {
                WallpaperTarget.HOME -> {
                    manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
                }
                WallpaperTarget.LOCK -> {
                    manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK)
                }
                WallpaperTarget.BOTH -> {
                    manager.setBitmap(
                        bitmap,
                        null,
                        true,
                        WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                    )
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportToDeviceGallery(bitmap: Bitmap, displayTitle: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val safeName = displayTitle.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "lumina_wallpaper" }
            val fileName = "${safeName}_${System.currentTimeMillis()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LuminaWalls")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Unable to create MediaStore entry."))

            resolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 96, out)) {
                    throw IllegalStateException("Failed to compress wallpaper bitmap.")
                }
            } ?: throw IllegalStateException("Failed to open gallery output stream.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val update = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, update, null, null)
            }
            Result.success("Saved to Pictures/LuminaWalls/$fileName")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
