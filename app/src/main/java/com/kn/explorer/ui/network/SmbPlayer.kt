package com.kn.explorer.ui.network

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.kn.explorer.R
import com.kn.explorer.data.smb.SmbEntry
import com.kn.explorer.data.smb.SmbServer
import com.kn.explorer.data.smb.SmbStreamServer
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.util.FileOpener
import java.io.File

/** What the built-in player should play. Set by the network browser right before navigating. */
object SmbPlayerState {
    @Volatile var server: SmbServer? = null
    @Volatile var share: String = ""
    @Volatile var items: List<SmbEntry> = emptyList()
    @Volatile var index: Int = 0
    @Volatile var video: Boolean = true
}

/** Built-in video / music player. Streams from the share (seeking works) and goes on with the next file of the folder. */
@OptIn(UnstableApi::class)
@Composable
fun SmbPlayerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val server = SmbPlayerState.server
    val items = SmbPlayerState.items
    if (server == null || items.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val share = SmbPlayerState.share
    val video = SmbPlayerState.video
    val start = SmbPlayerState.index.coerceIn(0, items.lastIndex)
    var title by remember { mutableStateOf(items[start].name) }
    var current by remember { mutableStateOf(items[start]) }
    var error by remember { mutableStateOf<String?>(null) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(if (video) C.AUDIO_CONTENT_TYPE_MOVIE else C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_NETWORK)
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                error = null
                val i = player.currentMediaItemIndex
                if (i in items.indices) { current = items[i]; title = items[i].name }
            }
            override fun onPlayerError(e: PlaybackException) {
                error = e.errorCodeName
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player) {
        val list = items.map { e ->
            MediaItem.Builder()
                .setUri(SmbStreamServer.urlFor(server, share, e, FileOpener.mimeOf(File(e.name))))
                .setMediaMetadata(MediaMetadata.Builder().setTitle(e.name).build())
                .build()
        }
        player.setMediaItems(list, start, 0L)
        player.prepare()
        player.playWhenReady = true
    }
    // Videos pause when the app goes to the background; music keeps playing
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (video) player.pause() }

    fun openElsewhere() {
        val e = current
        val mime = FileOpener.mimeOf(File(e.name))
        val url = SmbStreamServer.urlFor(server, share, e, mime)
        try {
            context.startActivity(
                Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(url), mime), context.getString(R.string.open_with))
            )
        } catch (x: Exception) {
            Toast.makeText(context, x.message ?: "Error", Toast.LENGTH_LONG).show()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val playerView: @Composable (Modifier) -> Unit = { modifier ->
            AndroidView(
                modifier = modifier,
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                        controllerShowTimeoutMs = if (video) 3000 else 0
                        controllerHideOnTouch = video
                        setShowNextButton(true)
                        setShowPreviousButton(true)
                    }
                },
            )
        }
        if (video) {
            playerView(Modifier.fillMaxSize())
        } else {
            Column(Modifier.fillMaxSize().padding(top = 72.dp)) {
                Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.MusicNote, null, tint = KnColors.Turquoise, modifier = Modifier.size(96.dp))
                    Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
                }
                playerView(Modifier.fillMaxWidth().height(230.dp))
            }
        }
        ViewerBar(
            title = if (video) title else "",
            subtitle = null,
            onBack = onBack,
            onOpenWith = { openElsewhere() },
            modifier = Modifier.align(Alignment.TopCenter),
        )
        error?.let { msg ->
            Column(
                Modifier.align(Alignment.Center).background(Color(0xE6101A1C)).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(msg, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                Button(
                    onClick = { openElsewhere() },
                    modifier = Modifier.padding(top = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = KnColors.Turquoise, contentColor = Color.Black),
                ) { Text(stringResource(R.string.open_with)) }
            }
        }
    }
}
