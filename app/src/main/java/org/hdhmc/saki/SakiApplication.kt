package org.hdhmc.saki

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import org.hdhmc.saki.data.remote.EndpointSelector
import org.hdhmc.saki.domain.model.DEFAULT_IMAGE_CACHE_SIZE_MB
import org.hdhmc.saki.data.repository.DataStorePlaybackPreferencesRepository
import org.hdhmc.saki.data.repository.DefaultServerConfigRepository
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

internal fun imageDiskCache(cacheDir: File, imageCacheSizeMb: Int): DiskCache = DiskCache.Builder()
    .directory(cacheDir.resolve("image_cache"))
    .maxSizeBytes(imageCacheSizeMb.toLong() * 1024L * 1024L)
    .build()

@HiltAndroidApp
class SakiApplication : Application(), SingletonImageLoader.Factory {
    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var endpointSelector: EndpointSelector

    @Inject
    lateinit var playbackPreferencesRepository: DataStorePlaybackPreferencesRepository

    @Inject
    lateinit var servers: Lazy<DefaultServerConfigRepository>

    override fun onCreate() {
        super.onCreate()
        endpointSelector.start()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                servers.get().retryPendingDeletions()
            } catch (failure: Exception) {
                android.util.Log.w("SakiApp", "Could not check pending server deletions", failure)
            }
        }
    }

    override fun newImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.15)
                    .build()
            }
            .diskCache {
                val imageCacheSizeMb = playbackPreferencesRepository.currentPreferences?.imageCacheSizeMb
                    ?: DEFAULT_IMAGE_CACHE_SIZE_MB
                imageDiskCache(cacheDir, imageCacheSizeMb)
            }
            .build()
    }
}
