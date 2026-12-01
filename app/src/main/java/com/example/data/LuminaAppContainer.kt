package com.example.data

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.R
import com.example.ads.AdController
import com.google.firebase.firestore.FirebaseFirestore
import okhttp3.OkHttpClient
import java.io.File

/**
 * Process-scoped lightweight dependency container to avoid re-instantiating
 * OkHttpClient, Coil ImageLoader, DataStore wrappers, and AdController across auth transitions.
 */
class LuminaAppContainer private constructor(appContext: Context) {

    val httpClient: OkHttpClient = AiWallpaperService.defaultHttpClient()

    val imageLoader: ImageLoader = ImageLoader.Builder(appContext)
        .okHttpClient(httpClient)
        .memoryCache {
            MemoryCache.Builder(appContext)
                .maxSizePercent(0.25)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(File(appContext.cacheDir, "lumina_image_cache"))
                .maxSizeBytes(64L * 1024L * 1024L)
                .build()
        }
        .crossfade(220)
        .respectCacheHeaders(false)
        .build()

    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }

    val repository: LuminaRepository by lazy { LuminaRepository(firestore) }
    val guestStore: GuestLocalStore by lazy { GuestLocalStore(appContext) }
    val storageManager: WallpaperStorageManager by lazy { WallpaperStorageManager(appContext) }
    val aiService: AiWallpaperService by lazy { AiWallpaperService(httpClient) }
    val adController: AdController by lazy { AdController(appContext) }

    companion object {
        @Volatile
        private var instance: LuminaAppContainer? = null

        fun get(context: Context): LuminaAppContainer {
            return instance ?: synchronized(this) {
                instance ?: LuminaAppContainer(context.applicationContext).also { instance = it }
            }
        }
    }
}
