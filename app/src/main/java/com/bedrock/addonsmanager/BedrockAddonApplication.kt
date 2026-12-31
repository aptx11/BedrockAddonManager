package com.bedrock.addonsmanager

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.bedrock.addonsmanager.core.curseforge.CurseForgeClient
import com.bedrock.addonsmanager.data.source.CurseForgeInstaller
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BedrockAddonApplication : Application(), ImageLoaderFactory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        @Suppress("UNUSED_PROPERTY")
        var instance: BedrockAddonApplication? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Configure libsu
        Shell.enableVerboseLogging = false
        Shell.setDefaultBuilder(
            Shell.Builder.create()
                .setTimeout(15)
        )

        // Initialize OkHttp disk cache for CurseForge API responses
        CurseForgeClient.initCache(cacheDir)

        // Sweep any orphaned CurseForge downloads or temp imports from previous sessions
        appScope.launch {
            CurseForgeInstaller.cleanupOrphanedDownloads(this@BedrockAddonApplication)
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(50L * 1024L * 1024L)
                    .build()
            }
            .crossfade(200)
            .allowHardware(true)
            // Thumbnails are effectively immutable; honoring short/no-store headers
            // made the disk cache useless and redownloaded on every scroll.
            .respectCacheHeaders(false)
            .build()
    }
}
