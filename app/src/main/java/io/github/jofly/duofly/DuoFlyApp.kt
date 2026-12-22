package io.github.jofly.duofly

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache

class DuoFlyApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.start()
    }

    /** Alle Bilder liegen schon auf dem Gerät; ein zweiter Zwischenspeicher auf der Platte wäre Verschwendung. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            .diskCache(null)
            .build()
}

val Context.container: AppContainer get() = (applicationContext as DuoFlyApp).container
