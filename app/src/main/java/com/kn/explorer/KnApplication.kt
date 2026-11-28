package com.kn.explorer

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder

class KnApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        com.kn.explorer.util.CrashLog.install(this)
        // Keep the "start Web Access on Wi-Fi" watcher registered
        com.kn.explorer.web.AutoStart.sync(this)
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .build()
}
