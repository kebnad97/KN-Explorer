package com.kn.explorer.ui.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.storage.StorageManager
import android.system.ErrnoException
import android.system.OsConstants
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.kn.explorer.R
import com.kn.explorer.data.smb.Smb
import com.kn.explorer.data.smb.SmbEntry
import com.kn.explorer.data.smb.SmbServer
import com.kn.explorer.data.smb.SmbStreamServer
import com.kn.explorer.ui.theme.KnColors
import com.kn.explorer.util.FileOpener
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** What the viewers should show. Set by the network browser right before navigating. */
object SmbViewerState {
    @Volatile var server: SmbServer? = null
    @Volatile var share: String = ""
    @Volatile var images: List<SmbEntry> = emptyList()
    @Volatile var index: Int = 0
    @Volatile var pdf: SmbEntry? = null
}

/** Downloads one network file to the cache and opens it with another app (fallback / "Open with"). */
private fun openExternally(context: Context, scope: kotlinx.coroutines.CoroutineScope, s: SmbServer, share: String, e: SmbEntry) {
    Toast.makeText(context, R.string.smb_opening, Toast.LENGTH_SHORT).show()
    scope.launch {
        try {
            val cache = File(context.cacheDir, "smb").apply { deleteRecursively(); mkdirs() }
            val (_, made) = Smb.download(s, share, listOf(e), cache) { }
            made.firstOrNull()?.let { FileOpener.openExternal(context, it) }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            Toast.makeText(context, t.message ?: "Error", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
internal fun ViewerBar(title: String, subtitle: String?, onBack: () -> Unit, onOpenWith: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(Color(0xB3000000)).statusBarsPadding().padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = Color.White) }
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            if (subtitle != null) Text(subtitle, color = Color(0xFFB0BEC0), style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
        androidx.compose.material3.TextButton(onClick = onOpenWith) {
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = Color.White, modifier = Modifier.size(18.dp))
            androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.open_with), color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
    }
}

// ---------------------------------------------------------------- photos

/** Swipe through the photos of a network folder. Pictures are streamed, never saved on the phone. */
@Composable
fun SmbImageViewer(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val server = SmbViewerState.server
    val images = SmbViewerState.images
    if (server == null || images.isEmpty()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val share = SmbViewerState.share
    val pager = rememberPagerState(initialPage = SmbViewerState.index.coerceIn(0, images.lastIndex)) { images.size }
    var zoomed by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed, beyondViewportPageCount = 1) { page ->
            val e = images[page]
            val url = remember(page) { SmbStreamServer.urlFor(server, share, e, FileOpener.mimeOf(File(e.name))) }
            ZoomableNetImage(url) { z -> zoomed = z }
        }
        val current = images[pager.currentPage.coerceIn(0, images.lastIndex)]
        ViewerBar(
            title = current.name,
            subtitle = "${pager.currentPage + 1} / ${images.size}",
            onBack = onBack,
            onOpenWith = { openExternally(context, scope, server, share, current) },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun ZoomableNetImage(url: String, onZoomChanged: (Boolean) -> Unit) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }

    fun clamp(o: Offset, sc: Float): Offset {
        val mx = boxSize.width * (sc - 1f) / 2f
        val my = boxSize.height * (sc - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }

    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    scale = if (scale > 1f) 1f else 2.5f
                    offset = Offset.Zero
                    onZoomChanged(scale > 1f)
                })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        // One finger on an un-zoomed photo is left alone so the pager can swipe
                        if (event.changes.size > 1 || scale > 1f) {
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            offset = if (scale > 1f) clamp(offset + pan, scale) else Offset.Zero
                            onZoomChanged(scale > 1f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(url).diskCachePolicy(CachePolicy.DISABLED).crossfade(true).build(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
        )
    }
}

// ---------------------------------------------------------------- PDF

/** A seekable file handle backed by network reads, so PdfRenderer can fetch only the pages it needs. */
private class SmbPdfCallback(private val file: com.kn.explorer.data.remote.RemoteFile, private val total: Long) : ProxyFileDescriptorCallback() {
    override fun onGetSize(): Long = total

    override fun onRead(offset: Long, size: Int, data: ByteArray): Int {
        return try {
            synchronized(file) {
                var done = 0
                while (done < size) {
                    val n = file.read(data, offset + done, done, size - done)
                    if (n <= 0) break
                    done += n
                }
                done
            }
        } catch (e: Exception) {
            throw ErrnoException("onRead", OsConstants.EIO)
        }
    }

    override fun onRelease() {
        runCatching { file.close() }
    }
}

private class PdfDoc(val renderer: PdfRenderer, val pfd: ParcelFileDescriptor, val thread: HandlerThread) {
    val mutex = Mutex()
    val pages: Int get() = renderer.pageCount
}

private suspend fun openPdf(context: Context, s: SmbServer, share: String, e: SmbEntry): PdfDoc = withContext(Dispatchers.IO) {
    val file = Smb.openRead(s, share, e.path)
    val thread = HandlerThread("smb-pdf").apply { start() }
    try {
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
        val pfd = sm.openProxyFileDescriptor(ParcelFileDescriptor.MODE_READ_ONLY, SmbPdfCallback(file, e.size), Handler(thread.looper))
        PdfDoc(PdfRenderer(pfd), pfd, thread)
    } catch (t: Throwable) {
        runCatching { file.close() }
        thread.quitSafely()
        throw t
    }
}

private suspend fun renderPage(doc: PdfDoc, index: Int, widthPx: Int): Bitmap = doc.mutex.withLock {
    withContext(Dispatchers.IO) {
        val page = doc.renderer.openPage(index)
        try {
            val h = (widthPx.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        } finally {
            page.close()
        }
    }
}

/** Reads a PDF straight from the share, page by page. Nothing is saved on the phone. */
@OptIn(DelicateCoroutinesApi::class)
@Composable
fun SmbPdfViewer(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val server = SmbViewerState.server
    val entry = SmbViewerState.pdf
    if (server == null || entry == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val share = SmbViewerState.share
    var doc by remember { mutableStateOf<PdfDoc?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            doc = openPdf(context, server, share, entry)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            error = t.message ?: t.javaClass.simpleName
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val d = doc
            if (d != null) {
                GlobalScope.launch(Dispatchers.IO) {
                    d.mutex.withLock {
                        runCatching { d.renderer.close() }
                        runCatching { d.pfd.close() }
                        d.thread.quitSafely()
                    }
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF202A2C))) {
        val d = doc
        when {
            error != null -> Column(Modifier.align(Alignment.Center).padding(32.dp)) {
                Text(error ?: "", color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
            d == null -> CircularProgressIndicator(color = KnColors.Turquoise, modifier = Modifier.align(Alignment.Center))
            else -> {
                val widthPx = (context.resources.displayMetrics.widthPixels * 1.6f).toInt()
                LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 72.dp, bottom = 24.dp)) {
                    items(d.pages, key = { it }) { index ->
                        val bmp by produceState<Bitmap?>(null, index) {
                            value = try { renderPage(d, index, widthPx) } catch (t: Throwable) {
                                if (t is kotlinx.coroutines.CancellationException) throw t
                                null
                            }
                        }
                        val b = bmp
                        if (b != null) {
                            Image(
                                b.asImageBitmap(), null,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                                contentScale = ContentScale.FillWidth,
                            )
                        } else {
                            Box(Modifier.fillMaxWidth().height(420.dp).padding(8.dp).background(Color(0xFF2A3638)), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = KnColors.Turquoise, modifier = Modifier.height(28.dp))
                            }
                        }
                    }
                }
            }
        }
        ViewerBar(
            title = entry.name,
            subtitle = doc?.let { "${it.pages} pages" },
            onBack = onBack,
            onOpenWith = { openExternally(context, scope, server, share, entry) },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}
