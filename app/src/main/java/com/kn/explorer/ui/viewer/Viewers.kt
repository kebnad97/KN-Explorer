package com.kn.explorer.ui.viewer

import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.kn.explorer.R
import com.kn.explorer.data.NaturalOrder
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.util.FileOpener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Top bar shared by every viewer. */
@Composable
fun ViewerBar(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    // [dark] = a bar over a black photo / video / PDF page: always light content, whatever the app theme is
    val content = if (dark) Color.White else KnColors.Text
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides content) {
        Row(
            modifier.fillMaxWidth().background(if (dark) Color(0xE60F1719) else KnColors.TopBar).statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = content) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = if (dark) Color(0xFFB0BEC5) else KnColors.Muted, maxLines = 1)
            }
            actions()
        }
    }
}

private fun siblings(file: File, accept: (File) -> Boolean): List<File> =
    (file.parentFile?.listFiles()?.filter { it.isFile && accept(it) } ?: listOf(file))
        .sortedWith { a, b -> NaturalOrder.compare(a.name, b.name) }

// ------------------------------------------------------------------ images

@Composable
fun ImageViewer(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    val list = remember(file) { siblings(file) { ViewerKinds.kindOf(it) == VKind.IMAGE }.ifEmpty { listOf(file) } }
    val pager = rememberPagerState(initialPage = list.indexOf(file).coerceAtLeast(0)) { list.size }
    var zoomed by remember { mutableStateOf(false) }
    var bars by remember { mutableStateOf(true) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed, beyondViewportPageCount = 1) { page ->
            ZoomImage(list[page], onZoom = { zoomed = it }, onTap = { bars = !bars })
        }
        if (bars) {
            val cur = list[pager.currentPage.coerceIn(0, list.lastIndex)]
            ViewerBar(
                cur.name, "${pager.currentPage + 1} / ${list.size}", onClose,
                Modifier.align(Alignment.TopCenter),
                dark = true,
            ) { IconButton(onClick = { FileOpener.openExternal(context, cur) }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.open_with)) } }
        }
    }
}

@Composable
private fun ZoomImage(file: File, onZoom: (Boolean) -> Unit, onTap: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    fun clamp(o: Offset, s: Float): Offset {
        val mx = box.width * (s - 1f) / 2f; val my = box.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }
    Box(
        Modifier.fillMaxSize().onSizeChanged { box = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f; onZoom(scale > 1f) },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val ev = awaitPointerEvent()
                        if (ev.changes.size > 1 || scale > 1f) {
                            val z = ev.calculateZoom(); val pan = ev.calculatePan()
                            scale = (scale * z).coerceIn(1f, 8f)
                            offset = if (scale <= 1f) Offset.Zero else clamp(offset + pan, scale)
                            ev.changes.forEach { if (it.positionChanged()) it.consume() }
                            onZoom(scale > 1f)
                        }
                    } while (ev.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = file, contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
        )
    }
}

// ------------------------------------------------------------------ PDF

@Composable
fun PdfViewer(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    val renderer by produceState<PdfRenderer?>(null, file) {
        value = withContext(Dispatchers.IO) {
            try { PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)) }
            catch (e: Throwable) { error = e.message ?: e.javaClass.simpleName; null }
        }
    }
    val lock = remember { Mutex() }
    val closed = remember(renderer) { java.util.concurrent.atomic.AtomicBoolean(false) }
    // Close only when no page is being drawn, otherwise the native renderer can crash the app
    DisposableEffect(renderer) {
        onDispose {
            val r0 = renderer
            if (r0 != null) {
                closed.set(true)
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { lock.withLock { runCatching { r0.close() } } }
            }
        }
    }
    var zoomIdx by remember { mutableIntStateOf(0) }
    val zooms = listOf(1f, 1.5f, 2f, 3f)
    val state = rememberLazyListState()
    val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val page by remember { derivedStateOf { state.firstVisibleItemIndex + 1 } }

    Column(Modifier.fillMaxSize().background(Color(0xFF202A2C))) {
        ViewerBar(file.name, renderer?.let { stringResource(R.string.pdf_page_of, page, it.pageCount) }, onClose, dark = true) {
            IconButton(onClick = { zoomIdx = (zoomIdx + 1) % zooms.size }) { Icon(Icons.Outlined.ZoomIn, stringResource(R.string.pdf_zoom), tint = if (zoomIdx > 0) KnColors.Turquoise else Color.White) }
            IconButton(onClick = { FileOpener.openExternal(context, file) }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.open_with)) }
        }
        val r = renderer
        when {
            error != null -> Text(stringResource(R.string.pdf_error, error ?: ""), color = Color(0xFFB0BEC5), modifier = Modifier.padding(24.dp))
            r == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = KnColors.Turquoise) }
            else -> {
                val z = zooms[zoomIdx]
                val hScroll = rememberScrollState()
                Box(Modifier.fillMaxSize().then(if (z > 1f) Modifier.horizontalScroll(hScroll) else Modifier)) {
                    val w = (widthPx * z).toInt().coerceAtMost(2400)
                    LazyColumn(
                        state = state, verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.then(if (z > 1f) Modifier.width(with(LocalDensity.current) { w.toDp() }).fillMaxHeight() else Modifier.fillMaxSize()),
                    ) {
                        itemsIndexed(List(r.pageCount) { it }) { _, i ->
                            val bmp by produceState<Bitmap?>(null, i, w) {
                                value = withContext(Dispatchers.IO) {
                                    lock.withLock {
                                        if (closed.get()) null else runCatching {
                                            r.openPage(i).use { p ->
                                                // Keep every page bitmap small enough to draw (very tall pages shrink)
                                                var bw = w
                                                var bh = (bw.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
                                                if (bw.toLong() * bh > 12_000_000L) {
                                                    val k = kotlin.math.sqrt(12_000_000.0 / (bw.toLong() * bh))
                                                    bw = (bw * k).toInt().coerceAtLeast(1)
                                                    bh = (bh * k).toInt().coerceAtLeast(1)
                                                }
                                                Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888).also {
                                                    it.eraseColor(AColor.WHITE)
                                                    p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                                }
                                            }
                                        }.getOrNull()
                                    }
                                }
                            }
                            val b = bmp
                            if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                            else Box(Modifier.fillMaxWidth().height(480.dp).background(Color.White.copy(alpha = .06f)), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = KnColors.Turquoise, modifier = Modifier.size(24.dp)) }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ video / music

@Composable
fun MediaViewer(file: File, video: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val kind = if (video) VKind.VIDEO else VKind.AUDIO
    val list = remember(file) { siblings(file) { ViewerKinds.kindOf(it) == kind }.ifEmpty { listOf(file) } }
    val player = remember {
        ExoPlayer.Builder(context).build().also { p ->
            val items = list.map { f ->
                val subs = if (video) subtitlesFor(f) else emptyList()
                MediaItem.Builder().setUri(Uri.fromFile(f)).setMediaId(f.absolutePath)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(f.name).build())
                    .setSubtitleConfigurations(subs).build()
            }
            p.setMediaItems(items, list.indexOf(file).coerceAtLeast(0), 0L)
            p.prepare(); p.playWhenReady = true
        }
    }
    var title by remember { mutableStateOf(file.name) }
    var bars by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf<String?>(null) }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onMediaItemTransition(item: MediaItem?, reason: Int) { title = item?.mediaMetadata?.title?.toString() ?: title }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { failed = error.message ?: error.errorCodeName }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (!video) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.MusicNote, null, tint = KnColors.Turquoise, modifier = Modifier.size(96.dp))
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp), maxLines = 2)
        }
        AndroidView(
            factory = { c ->
                PlayerView(c).apply {
                    this.player = player; useController = true; setShowNextButton(list.size > 1); setShowPreviousButton(list.size > 1)
                    controllerShowTimeoutMs = 3000; setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    if (!video) { controllerHideOnTouch = false; showController() }
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> bars = v == android.view.View.VISIBLE })
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (bars) ViewerBar(title, if (list.size > 1) "${player.currentMediaItemIndex + 1} / ${list.size}" else null, onClose, Modifier.align(Alignment.TopCenter), dark = true) {
            IconButton(onClick = { FileOpener.openExternal(context, file) }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(R.string.open_with)) }
        }
        failed?.let { Text(stringResource(R.string.media_error, it), color = KnColors.Danger, modifier = Modifier.align(Alignment.BottomCenter).padding(32.dp)) }
    }
}

private fun subtitlesFor(video: File): List<MediaItem.SubtitleConfiguration> {
    val base = video.nameWithoutExtension.lowercase()
    val dir = video.parentFile ?: return emptyList()
    return dir.listFiles().orEmpty().filter {
        val e = it.extension.lowercase()
        val n = it.nameWithoutExtension.lowercase()
        (e == "srt" || e == "vtt") && (n == base || n.startsWith("$base."))
    }.map {
        MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(it))
            .setMimeType(if (it.extension.equals("vtt", true)) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP)
            .setLanguage("und").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
    }
}
