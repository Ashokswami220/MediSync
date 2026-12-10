package com.example.medisync

import android.app.Activity
import android.app.Application
import android.os.Bundle
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import com.cloudinary.android.MediaManager
import com.example.medisync.di.appModule
import com.example.medisync.utils.MediSyncMessagingService
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

object AppVisibilityTracker : Application.ActivityLifecycleCallbacks {
    private val startedCount = AtomicInteger(0)

    val isForeground: Boolean
        get() = startedCount.get() > 0

    override fun onActivityStarted(activity: Activity) {
        startedCount.incrementAndGet()
    }

    override fun onActivityStopped(activity: Activity) {
        startedCount.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}

class MediSyncApp : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .diskCache {
                DiskCache.Builder()
                    .directory(File(filesDir, "image_cache"))
                    .maxSizePercent(0.05)
                    .build()
            }
            .build()
    }

    override fun onCreate() {
        super.onCreate()

        registerActivityLifecycleCallbacks(AppVisibilityTracker)
        MediSyncMessagingService.createNotificationChannel(this)

        startKoin {
            androidContext(this@MediSyncApp)
            modules(appModule)
        }

        // Only public cloud_name is needed on the client for unsigned uploads;
        // report deletions are handled server-side via Firebase Cloud Functions.
        val config = mapOf(
            "cloud_name" to BuildConfig.CLOUDINARY_CLOUD_NAME,
            "secure" to true
        )
        MediaManager.init(this, config)
    }
}
