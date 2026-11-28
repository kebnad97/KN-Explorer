package com.kn.explorer

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder

class KnApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        com.kn.explorer.data.remote.AppContext.app = this
        com.kn.explorer.data.ThemePrefs.load()
        com.kn.explorer.data.Organizer.schedulePurge()
        com.kn.explorer.util.CrashLog.install(this)
        com.kn.explorer.widget.Shortcuts.publishDefaults(this)
        com.kn.explorer.data.transfer.TransferQueue.restore()
        com.kn.explorer.data.transfer.SyncStore.load()
        com.kn.explorer.data.transfer.OfflineStore.load()
        // Keep the "start Web Access on Wi-Fi" watcher registered
        com.kn.explorer.web.AutoStart.sync(this)
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .build()
}
