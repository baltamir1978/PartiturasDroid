@file:OptIn(ExperimentalMaterial3Api::class)

package es.altamirano.partituras.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.core.content.edit
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import es.altamirano.partituras.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/**
 * El PDF abierto con el `PdfRenderer` de Android (sin librerías): página a página, a lo ancho,
 * con zoom por botones (y desplazamiento lateral con zoom), recordando la página por la que se
 * iba. Si la partitura trae MIDI (Mutopia), se puede escuchar mientras se lee.
 */
@Composable
fun ViewerScreen(scoreId: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val library = context.app.library
    val score = remember(scoreId) { library.get(scoreId) } ?: run { onClose(); return }
    val file = library.pdfFile(score)
    val doc = remember(file) { runCatching { PdfDoc(file) }.getOrNull() }
    DisposableEffect(doc) { onDispose { doc?.close() } }
    // Quien lee una partitura no toca la pantalla: que no se apague.
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    var zoom by remember { mutableFloatStateOf(1f) }
    var menu by remember { mutableStateOf(false) }
    val midi = library.midiFile(score)?.takeIf(File::exists)
    val player = remember(midi) { midi?.let { MidiPlayer(it) } }
    DisposableEffect(player) { onDispose { player?.release() } }
    var playing by remember { mutableStateOf(false) }
    // Atril: página a página a pantalla completa (se recuerda la elección).
    val prefs = remember { context.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE) }
    var paged by remember { mutableStateOf(prefs.getBoolean("atril", false)) }
    var bars by remember { mutableStateOf(true) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        if (!paged || bars) TopAppBar(title = {
            TitleBlock(score.title, score.composer)
        },
            navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            actions = {
                if (player != null) IconButton(onClick = { playing = player.toggle() }) {
                    Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, stringResource(if (playing) R.string.pause_midi else R.string.play_midi))
                }
                if (!paged) {
                    IconButton(onClick = { zoom = (zoom - 0.5f).coerceAtLeast(1f) }, enabled = zoom > 1f) { Icon(Icons.Filled.ZoomOut, stringResource(R.string.zoom_out)) }
                    IconButton(onClick = { zoom = (zoom + 0.5f).coerceAtMost(3f) }, enabled = zoom < 3f) { Icon(Icons.Filled.ZoomIn, stringResource(R.string.zoom_in)) }
                }
                IconButton(onClick = { paged = !paged; prefs.edit { putBoolean("atril", paged) } }) {
                    Icon(if (paged) Icons.Filled.ViewDay else Icons.AutoMirrored.Filled.MenuBook, stringResource(if (paged) R.string.mode_scroll else R.string.mode_stand))
                }
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.open_with)) }, leadingIcon = { Icon(Icons.Filled.PictureAsPdf, null) }, onClick = {
                        menu = false
                        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
                        runCatching { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) }
                    })
                    score.pageUrl?.let { url ->
                        DropdownMenuItem(text = { Text(stringResource(R.string.open_source, score.source)) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) },
                            onClick = { menu = false; openUrl(context, url) })
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { pad ->
        if (doc == null) { Box(Modifier.padding(pad)) { Empty(Icons.Filled.PictureAsPdf, stringResource(R.string.cant_open), stringResource(R.string.cant_open_hint)) }; return@Scaffold }
        if (paged) { Box(Modifier.padding(pad)) { Stand(doc, score.lastPage, { library.setLastPage(score.id, it) }) { bars = !bars } }; return@Scaffold }
        val list = rememberLazyListState(initialFirstVisibleItemIndex = score.lastPage.coerceIn(0, doc.count - 1))
        LaunchedEffect(list) { snapshotFlow { list.firstVisibleItemIndex }.collect { library.setLastPage(score.id, it) } }
        BoxWithConstraints(Modifier.padding(pad).fillMaxSize().background(Color(0xFF8A8580))) {
            val pageWidth = maxWidth * zoom
            val px = with(LocalDensity.current) { pageWidth.toPx() }.toInt()
            Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState(), enabled = zoom > 1f)) {
                LazyColumn(Modifier.width(pageWidth).fillMaxSize(), state = list, contentPadding = PaddingValues(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(doc.count) { i -> Page(doc, i, px) }
                }
            }
        }
    }
}

/**
 * Modo atril: una página entera en la pantalla. Tocar el tercio derecho pasa página, el izquierdo
 * vuelve y el centro esconde la barra; también se desliza. Pellizcar amplía y, ampliada, se mueve
 * con el dedo; doble toque vuelve al tamaño entero. Pensado para el móvil en el atril.
 */
@Composable
private fun Stand(doc: PdfDoc, start: Int, onPage: (Int) -> Unit, onToggleBars: () -> Unit) {
    val pager = rememberPagerState(initialPage = start.coerceIn(0, doc.count - 1)) { doc.count }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect(onPage) }
    Box(Modifier.fillMaxSize().background(Color(0xFF8A8580))) {
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { i ->
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            // Al cambiar de página, la que se deja vuelve a su tamaño.
            LaunchedEffect(pager.currentPage) { if (pager.currentPage != i) { scale = 1f; offset = Offset.Zero } }
            val zoom = rememberTransformableState { z, pan, _ ->
                scale = (scale * z).coerceIn(1f, 4f)
                offset = if (scale == 1f) Offset.Zero else offset + pan
            }
            BoxWithConstraints(Modifier.fillMaxSize()
                .pointerInput(i) {
                    detectTapGestures(onDoubleTap = { scale = 1f; offset = Offset.Zero }, onTap = { p ->
                        when {
                            p.x < size.width / 3f -> scope.launch { pager.animateScrollToPage((i - 1).coerceAtLeast(0)) }
                            p.x > size.width * 2 / 3f -> scope.launch { pager.animateScrollToPage((i + 1).coerceAtMost(doc.count - 1)) }
                            else -> onToggleBars()
                        }
                    })
                }
                .transformable(zoom, canPan = { scale > 1f }), contentAlignment = Alignment.Center) {
                // La página entera cabe a lo ancho o a lo alto, lo que mande; se pinta a 1,5× para que al ampliar no se emborrone tanto.
                val ratio = doc.ratio(i)
                val fitW = if (maxWidth / maxHeight < ratio) maxWidth else maxHeight * ratio
                val px = (with(LocalDensity.current) { fitW.toPx() } * 1.5f).toInt()
                Box(Modifier.width(fitW).graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }) {
                    Page(doc, i, px)
                }
            }
        }
        Text("${pager.currentPage + 1} / ${doc.count}", Modifier.align(Alignment.BottomCenter).padding(12.dp)
            .clip(RoundedCornerShape(12.dp)).background(Color(0x99000000)).padding(10.dp, 4.dp), color = Color.White, fontSize = 13.sp)
    }
}

@Composable
private fun TitleBlock(title: String, sub: String) {
    Column {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub.isNotEmpty()) Text(sub, maxLines = 1, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Page(doc: PdfDoc, index: Int, widthPx: Int) {
    val ratio = doc.ratio(index)
    val label = stringResource(R.string.page_n, index + 1, doc.count)
    val bitmap by produceState<Bitmap?>(null, doc, index, widthPx) { value = doc.render(index, widthPx) }
    Box(Modifier.fillMaxWidth().aspectRatio(ratio).background(Color.White).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
    }
}

/**
 * `PdfRenderer` no admite dos páginas abiertas a la vez: todo pasa por un solo hilo y un cerrojo.
 * Las proporciones se leen al abrir, para que la lista sepa lo que mide cada página sin pintarla.
 */
private class PdfDoc(file: File) {
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(fd)
    private val lock = Mutex()
    private val thread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    val count = renderer.pageCount
    private val ratios = FloatArray(count) { i -> renderer.openPage(i).use { it.width.toFloat() / it.height } }
    @Volatile private var closed = false

    fun ratio(i: Int) = ratios[i].takeIf { it > 0 } ?: 0.707f

    suspend fun render(i: Int, widthPx: Int): Bitmap? = withContext(thread) {
        lock.withLock {
            if (closed || widthPx <= 0) return@withLock null
            // Tope de tamaño: a 3× en una tableta saldría un mapa de bits enorme.
            val w = widthPx.coerceAtMost(3000)
            val bmp = createBitmap(w, (w / ratio(i)).toInt().coerceAtLeast(1))
            bmp.eraseColor(AColor.WHITE)
            renderer.openPage(i).use { it.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY) }
            bmp
        }
    }

    fun close() {
        closed = true
        kotlinx.coroutines.runBlocking(Dispatchers.Default) { lock.withLock { renderer.close(); fd.close() } }
        thread.close()
    }
}

/** El MIDI con el sintetizador de Android (`MediaPlayer` lo lee sin más). */
private class MidiPlayer(file: File) {
    private val mp = runCatching { MediaPlayer().apply { setDataSource(file.path); prepare() } }.getOrNull()
    fun toggle(): Boolean {
        val m = mp ?: return false
        if (m.isPlaying) m.pause() else m.start()
        return m.isPlaying
    }
    fun release() { mp?.release() }
}
