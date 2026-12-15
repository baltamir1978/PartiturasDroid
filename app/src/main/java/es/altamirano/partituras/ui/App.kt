package es.altamirano.partituras.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import es.altamirano.common.ui.AppTheme
import es.altamirano.common.ui.CenteredScroll
import es.altamirano.common.ui.GlassNavigationBar
import es.altamirano.common.ui.READABLE_WIDTH
import es.altamirano.common.ui.isWide
import es.altamirano.common.ui.withBrandSelection
import es.altamirano.partituras.R
import es.altamirano.partituras.data.Dictation
import es.altamirano.partituras.data.DownloadResult
import es.altamirano.partituras.data.Downloads
import es.altamirano.partituras.data.Library
import es.altamirano.partituras.data.Listener
import es.altamirano.partituras.data.Score
import es.altamirano.partituras.data.Search
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PartiturasApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var library: Library; private set
    lateinit var listener: Listener; private set
    lateinit var search: Search; private set
    lateinit var fetcher: Fetcher; private set
    lateinit var dictation: Dictation; private set

    override fun onCreate() {
        super.onCreate()
        library = Library(this)
        listener = Listener(this, scope)
        search = Search(this, scope)
        fetcher = Fetcher(library, scope)
        dictation = Dictation(this, scope)
    }
}

val Context.app get() = applicationContext as PartiturasApp

/**
 * Lo que se quiere bajar: el PDF (y el MIDI de Mutopia) y cómo apuntarlo en la biblioteca. Si
 * la web pide pasar por el navegador (IMSLP), se guarda aquí hasta que vuelva.
 */
data class DownloadRequest(val pdfUrl: String, val midiUrl: String?, val score: Score)

sealed interface FetchState {
    data object Idle : FetchState
    data class Busy(val title: String) : FetchState
    data class NeedsBrowser(val request: DownloadRequest) : FetchState
    data class Ready(val scoreId: String) : FetchState
    data object Failed : FetchState
}

/** Baja una partitura a la biblioteca y dice cuándo abrirla. */
class Fetcher(private val library: Library, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<FetchState>(FetchState.Idle)
    val state = _state.asStateFlow()

    fun fetch(req: DownloadRequest, userAgent: String? = null) {
        library.find(req.score.pageUrl, req.score.detail)?.let { _state.value = FetchState.Ready(it.id); return }
        _state.value = FetchState.Busy(req.score.title)
        scope.launch {
            val pdf = library.newFile("pdf")
            when (val r = Downloads.download(req.pdfUrl, pdf, userAgent)) {
                DownloadResult.Ok -> {
                    // El MIDI es un extra: si no baja, la partitura vale igual.
                    val midi = req.midiUrl?.let { url -> library.newFile("mid").takeIf { Downloads.download(url, it) == DownloadResult.Ok } }
                    val s = library.add(req.score.copy(pdf = pdf.name, midi = midi?.name))
                    _state.value = FetchState.Ready(s.id)
                }
                DownloadResult.NeedsBrowser -> _state.value = FetchState.NeedsBrowser(req)
                is DownloadResult.Failed -> _state.value = FetchState.Failed
            }
        }
    }

    fun done() { _state.value = FetchState.Idle }
}

// --- Colores: tinta burdeos sobre papel ---------------------------------------------------

private val BrandLight = Color(0xFF7A2E3B); private val BrandDark = Color(0xFFE8A3B0)
private val BgLight = Color(0xFFF8F5EE); private val BgDark = Color(0xFF16110F)
private val SurfaceLight = Color(0xFFEFE8DC); private val SurfaceDark = Color(0xFF251C19)
private val SurfaceHighLight = Color(0xFFE7DED0); private val SurfaceHighDark = Color(0xFF2F2421)

@Composable
fun PartiturasTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(primary = BrandDark, onPrimary = BgDark, background = BgDark, surface = BgDark,
        surfaceContainer = SurfaceDark, surfaceContainerHigh = SurfaceHighDark, surfaceVariant = SurfaceDark,
        onBackground = Color(0xFFF1E9E4), onSurface = Color(0xFFF1E9E4), onSurfaceVariant = Color(0xFFB9A9A3))
    else lightColorScheme(primary = BrandLight, onPrimary = BgLight, background = BgLight, surface = BgLight,
        surfaceContainer = SurfaceLight, surfaceContainerHigh = SurfaceHighLight, surfaceVariant = SurfaceLight,
        onBackground = Color(0xFF1E1614), onSurface = Color(0xFF1E1614), onSurfaceVariant = Color(0xFF6B5A55))
    // Material 3 Expressive (droid-common): lo seleccionado, en un burdeos clarito.
    AppTheme(scheme.withBrandSelection(if (dark) BrandDark else BrandLight, dark), content = content)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // No hay escucha en segundo plano: al irse la app, se para.
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { app.listener.stop(); app.dictation.stop() }
        })
        setContent { PartiturasTheme { Root() } }
    }
}

private enum class Tab { SEARCH, LISTEN, LIBRARY }

/** Lo que se abre encima de las pestañas. */
sealed interface Overlay {
    data class Work(val page: String) : Overlay
    data class Viewer(val scoreId: String) : Overlay
    data class Browser(val request: DownloadRequest) : Overlay
    data object About : Overlay
}

@Composable
private fun Root() {
    val context = LocalContext.current
    val app = context.app
    var tab by rememberSaveable { mutableStateOf(Tab.SEARCH) }
    // Una pila: de una obra se abre su PDF, y al volver se vuelve a la obra.
    var stack by remember { mutableStateOf(listOf<Overlay>()) }
    val open: (Overlay) -> Unit = { stack = stack + it }
    val close: () -> Unit = { stack = stack.dropLast(1) }
    val snackbar = remember { SnackbarHostState() }
    val fetch by app.fetcher.state.collectAsStateWithLifecycle()
    val failedText = stringResource(R.string.download_failed)
    LaunchedEffect(fetch) {
        when (val f = fetch) {
            is FetchState.Ready -> { stack = stack.filterNot { it is Overlay.Browser } + Overlay.Viewer(f.scoreId); app.fetcher.done() }
            is FetchState.NeedsBrowser -> { if (stack.lastOrNull() !is Overlay.Browser) stack = stack + Overlay.Browser(f.request) }
            FetchState.Failed -> { app.fetcher.done(); snackbar.showSnackbar(failedText) }
            else -> Unit
        }
    }

    // El mismo permiso para reconocer y para escribir notas: al darlo, se sigue con lo que se pidió.
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) afterPermission?.invoke() else app.listener.permissionDenied()
    }
    fun withMic(action: () -> Unit) { if (app.listener.hasPermission()) action() else { afterPermission = action; ask.launch(Manifest.permission.RECORD_AUDIO) } }
    val listen = { withMic { app.listener.start() } }
    val dictate = { withMic { app.dictation.start() } }

    Box(Modifier.fillMaxSize()) {
        when (val top = stack.lastOrNull()) {
            null -> AdaptiveNavigation(listOf(
                NavItem(tab == Tab.SEARCH, { tab = Tab.SEARCH }, Icons.Filled.Search, stringResource(R.string.tab_search)),
                NavItem(tab == Tab.LISTEN, { tab = Tab.LISTEN }, Icons.Filled.Mic, stringResource(R.string.tab_listen)),
                NavItem(tab == Tab.LIBRARY, { tab = Tab.LIBRARY }, Icons.Filled.LibraryMusic, stringResource(R.string.tab_library)),
            ), snackbar) {
                when (tab) {
                    Tab.SEARCH -> SearchScreen(open, onAbout = { open(Overlay.About) })
                    Tab.LISTEN -> ListenScreen(onListen = listen, onDictate = dictate, onSearch = { song -> app.search.searchSong(song); app.listener.reset(); tab = Tab.SEARCH })
                    Tab.LIBRARY -> LibraryScreen(open)
                }
            }
            is Overlay.Work -> { BackHandler(onBack = close); WorkScreen(top.page, close, snackbar) }
            is Overlay.Viewer -> { BackHandler(onBack = close); ViewerScreen(top.scoreId, close) }
            is Overlay.Browser -> {
                val dismiss = { app.fetcher.done(); close() }
                BackHandler(onBack = dismiss); ImslpBrowser(top.request, dismiss)
            }
            Overlay.About -> { BackHandler(onBack = close); AboutScreen(close) }
        }
        (fetch as? FetchState.Busy)?.let { Busy(it.title) }
    }
}

/** Mientras baja un PDF: no se puede hacer otra cosa (y suele tardar poco). */
@Composable
private fun Busy(title: String) {
    Dialog(onDismissRequest = {}) {
        Row(Modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(24.dp),
            verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(28.dp))
            Column(Modifier.padding(start = 16.dp)) {
                Text(stringResource(R.string.downloading), fontWeight = FontWeight.SemiBold)
                Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 2)
            }
        }
    }
}

// --- Navegación: barra abajo en el móvil, riel a la izquierda si la ventana es ancha ---------

class NavItem(val selected: Boolean, val onClick: () -> Unit, val icon: ImageVector, val label: String)

@Composable
fun gutter(min: Dp = 16.dp, max: Dp = READABLE_WIDTH): Dp =
    es.altamirano.common.ui.gutter(min, max, reserved = if (isWide()) 80.dp else 0.dp)

@Composable
private fun AdaptiveNavigation(items: List<NavItem>, snackbar: SnackbarHostState, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    if (isWide()) {
        Scaffold(containerColor = colors.background, contentWindowInsets = WindowInsets(0), snackbarHost = { SnackbarHost(snackbar) }) { pad ->
            Row(Modifier.padding(pad).fillMaxSize().background(colors.background)) {
                NavigationRail(Modifier.fillMaxHeight(), containerColor = colors.surfaceContainer) {
                    Spacer(Modifier.padding(top = 8.dp))
                    items.forEach { NavigationRailItem(it.selected, it.onClick, { Icon(it.icon, null) }, label = { Text(it.label) }) }
                }
                Box(Modifier.weight(1f).fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End))) { content() }
            }
        }
    } else {
        Scaffold(containerColor = colors.background, contentWindowInsets = WindowInsets.safeDrawing, snackbarHost = { SnackbarHost(snackbar) }, bottomBar = {
            GlassNavigationBar { items.forEach { NavigationBarItem(it.selected, it.onClick, { Icon(it.icon, null) }, label = { Text(it.label) }) } }
        }) { padding ->
            Box(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize()) { content() }
        }
    }
}

// --- Piezas comunes ------------------------------------------------------------------------

fun openUrl(context: Context, url: String) =
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

@Composable
fun Empty(icon: ImageVector, title: String, text: String, actions: @Composable () -> Unit = {}) {
    CenteredScroll(PaddingValues(32.dp)) {
        Icon(icon, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 480.dp))
        Spacer(Modifier.height(16.dp))
        actions()
    }
}

@Composable
fun Section(title: String? = null, content: @Composable () -> Unit) {
    Column {
        title?.let { Text(it.uppercase(), Modifier.padding(start = 16.dp, bottom = 6.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp, 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
fun LabelValue(label: String, value: String, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)) {
        Text(label, Modifier.weight(1f))
        Text(value, color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
