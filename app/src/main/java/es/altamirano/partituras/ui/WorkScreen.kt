@file:OptIn(ExperimentalMaterial3Api::class)

package es.altamirano.partituras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import es.altamirano.partituras.R
import es.altamirano.partituras.core.ImslpFile
import es.altamirano.partituras.core.ImslpWork
import es.altamirano.partituras.core.Links
import es.altamirano.partituras.data.Loadable
import es.altamirano.partituras.data.Score
import es.altamirano.partituras.net.ImslpApi
import kotlinx.coroutines.launch

/** Arreglos para piano solo o a cuatro manos («For Piano (Liszt)»), no «For Violin and Piano». */
fun isPianoArrangement(name: String) = Regex("""(?i)^for\s+piano\b(?!\s*(and|,|&|\+))""").containsMatchIn(name.trim())

@Composable
fun WorkScreen(page: String, onClose: () -> Unit, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val app = context.app
    val pianoOnly = app.search.state.collectAsStateWithLifecycle().value.pianoOnly
    var attempt by remember { mutableIntStateOf(0) }
    var work by remember { mutableStateOf<Loadable<ImslpWork>>(Loadable.Loading) }
    var originalOnly by remember { mutableStateOf(false) }
    LaunchedEffect(page, attempt) {
        work = Loadable.Loading
        work = runCatching { ImslpApi.work(page) }.fold({ Loadable.Done(it) }, { Loadable.Failed })
    }
    val scope = rememberCoroutineScope()
    val failed = stringResource(R.string.download_failed)
    val title = (work as? Loadable.Done)?.value?.title ?: page.substringBeforeLast(" (")

    fun download(w: ImslpWork, f: ImslpFile) = scope.launch {
        val url = runCatching { ImslpApi.fileUrl(f.name) }.getOrNull()?.first
        if (url == null) { snackbar.showSnackbar(failed); return@launch }
        val detail = listOfNotNull(f.arrangement, f.part.takeIf { it != "Complete" }, f.description, f.editor.ifEmpty { null }, f.publisher.ifEmpty { null })
            .distinct().joinToString(" · ")
        app.fetcher.fetch(DownloadRequest(url, null, Score(title = listOf(w.title, w.opus).filter { it.isNotEmpty() }.joinToString(", "),
            composer = w.composer, source = "IMSLP", detail = detail, pdf = "", pageUrl = Links.imslpPage("File:" + f.name), license = f.copyright)))
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snackbar) }, topBar = {
        TopAppBar(title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            actions = { IconButton(onClick = { openUrl(context, Links.imslpPage(page)) }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, stringResource(R.string.open_in_imslp)) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { pad ->
        when (val w = work) {
            Loadable.Loading, Loadable.Idle -> Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            Loadable.Failed -> Box(Modifier.padding(pad)) {
                Empty(Icons.Filled.WifiOff, stringResource(R.string.no_connection), stringResource(R.string.imslp_failed)) {
                    Button(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
                }
            }
            is Loadable.Done -> {
                val all = w.value.files
                val shown = all.filter { f ->
                    f.arrangement == null || (!originalOnly && (!pianoOnly || isPianoArrangement(f.arrangement)))
                }
                val side = gutter()
                LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(start = side, end = side, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "info") { WorkInfo(w.value) }
                    if (all.any { it.arrangement != null }) item(key = "filtro") {
                        FilterChip(originalOnly, { originalOnly = !originalOnly }, { Text(stringResource(R.string.original_only)) })
                    }
                    if (shown.isEmpty()) item(key = "nada") {
                        Text(stringResource(R.string.no_pdfs), Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    // Agrupado: primero la obra original por partes, luego cada arreglo.
                    shown.groupBy { (it.arrangement ?: "") to it.part }.forEach { (key, files) ->
                        val (arr, part) = key
                        item(key = "g$arr|$part") {
                            Column(Modifier.padding(start = 4.dp, top = 12.dp)) {
                                if (arr.isNotEmpty()) Text(arr, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                Text(if (part == "Complete") stringResource(R.string.complete) else part, fontWeight = FontWeight.Bold)
                            }
                        }
                        items(files, key = { "f" + it.name + arr + part }) { f -> FileRow(f) { download(w.value, f) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkInfo(w: ImslpWork) {
    Section {
        Text(w.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(listOf(w.composer, w.opus).filter { it.isNotEmpty() }.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (w.instrumentation.isNotEmpty()) LabelValue(stringResource(R.string.instrumentation), w.instrumentation)
        if (w.year.isNotEmpty()) LabelValue(stringResource(R.string.composed), w.year)
        if (w.style.isNotEmpty()) LabelValue(stringResource(R.string.style), w.style)
    }
}

@Composable
private fun FileRow(f: ImslpFile, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = onClick)
        .padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.PictureAsPdf, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(f.description.ifEmpty { f.name }, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (f.editor.isNotEmpty()) Text(f.editor, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (f.publisher.isNotEmpty()) Text(f.publisher, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(stringResource(if (f.typeset) R.string.typeset else R.string.scan), f.copyright.ifEmpty { null }).joinToString(" · "),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
