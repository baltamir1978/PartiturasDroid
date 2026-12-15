package es.altamirano.partituras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import es.altamirano.partituras.R
import es.altamirano.partituras.core.ImslpHit
import es.altamirano.partituras.core.Links
import es.altamirano.partituras.core.MutopiaPiece
import es.altamirano.partituras.data.Loadable
import es.altamirano.partituras.data.Score
import es.altamirano.partituras.data.SearchState

@Composable
fun SearchScreen(open: (Overlay) -> Unit, onAbout: () -> Unit) {
    val context = LocalContext.current
    val search = context.app.search
    val state by search.state.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    val side = gutter()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = side, end = side, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "titulo") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.app_name), Modifier.weight(1f).padding(start = 4.dp), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onAbout) { Icon(Icons.Filled.Info, stringResource(R.string.about), tint = MaterialTheme.colorScheme.primary) }
            }
        }
        item(key = "buscador") {
            OutlinedTextField(state.query, search::setQuery, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = { if (state.query.isNotEmpty()) IconButton(onClick = { search.setQuery("") }) { Icon(Icons.Filled.Clear, stringResource(R.string.clear)) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); search.search() }),
                shape = RoundedCornerShape(28.dp))
        }
        item(key = "filtros") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(state.pianoOnly, { search.setPianoOnly(!state.pianoOnly) }, { Text(stringResource(R.string.piano_only)) },
                    leadingIcon = { Icon(Icons.Filled.Piano, null, Modifier.size(18.dp)) })
                Spacer(Modifier.weight(1f))
                if (state.query.isNotBlank()) FilledTonalButton(onClick = { keyboard?.hide(); search.search() }) { Text(stringResource(R.string.search)) }
            }
        }
        state.song?.let { song ->
            item(key = "reconocida") {
                Section {
                    Text(stringResource(R.string.recognized), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(song.title, fontWeight = FontWeight.SemiBold)
                    if (song.artist.isNotEmpty()) Text(song.artist, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (song.likelyCopyrighted) Text(stringResource(R.string.copyrighted_hint), fontSize = 13.sp)
                }
            }
        }
        if (state.recent.isNotEmpty() && (!state.searched || state.query.isBlank())) item(key = "recientes") {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.recent), Modifier.weight(1f).padding(start = 4.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = search::clearRecent) { Text(stringResource(R.string.clear_recent), fontSize = 13.sp) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.recent.forEach { q -> AssistChip(onClick = { keyboard?.hide(); search.searchRecent(q) }, label = { Text(q) }) }
                }
            }
        }
        if (!state.searched) {
            item(key = "ayuda") { Hint() }
            return@LazyColumn
        }
        // Lo que tiene derechos (bandas sonoras) primero si lo reconocido lo parece.
        if (state.song?.likelyCopyrighted == true) item(key = "fuera1") { Elsewhere(state) }
        header("IMSLP", R.string.imslp_sub)
        imslpResults(state.imslp, open)
        header("Mutopia", R.string.mutopia_sub)
        mutopiaResults(state, open)
        if (state.song?.likelyCopyrighted != true) item(key = "fuera2") { Elsewhere(state) }
    }
}

private fun LazyListScope.header(title: String, sub: Int) = item(key = "h$title") {
    Column(Modifier.padding(start = 4.dp, top = 12.dp)) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(sub), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Hint() {
    Section {
        Text(stringResource(R.string.search_help_title), fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.search_help), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
}

@Composable
private fun Status(state: Loadable<*>, emptyText: String) {
    when (state) {
        Loadable.Loading -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
        Loadable.Failed -> Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.WifiOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.source_failed), Modifier.padding(start = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        is Loadable.Done<*> -> if ((state.value as List<*>).isEmpty()) Text(emptyText, Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Loadable.Idle -> Unit
    }
}

private fun LazyListScope.imslpResults(state: Loadable<List<ImslpHit>>, open: (Overlay) -> Unit) {
    val hits = (state as? Loadable.Done)?.value
    if (hits.isNullOrEmpty()) { item(key = "imslp-estado") { Status(state, stringResource(R.string.nothing_found)) }; return }
    items(hits.take(30), key = { "i" + it.page }) { hit ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { open(Overlay.Work(hit.page)) }.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(hit.work, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(hit.composer, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun LazyListScope.mutopiaResults(state: SearchState, open: (Overlay) -> Unit) {
    val pieces = (state.mutopia as? Loadable.Done)?.value
    if (pieces.isNullOrEmpty()) { item(key = "mutopia-estado") { Status(state.mutopia, stringResource(R.string.nothing_found)) }; return }
    items(pieces, key = { "m" + it.id }) { MutopiaCard(it) }
    if (state.mutopiaMore) item(key = "mutopia-mas") {
        val search = LocalContext.current.app.search
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (state.loadingMore) CircularProgressIndicator(Modifier.size(24.dp))
            else TextButton(onClick = search::moreMutopia) { Text(stringResource(R.string.more_results)) }
        }
    }
}

@Composable
private fun MutopiaCard(p: MutopiaPiece) {
    val context = LocalContext.current
    val fetcher = context.app.fetcher
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp, 12.dp)) {
        Text(p.title, fontWeight = FontWeight.SemiBold)
        Text(listOf(p.composer, p.opus).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(listOf(p.instrument, p.style, p.license).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            val pdf = p.pdfA4 ?: p.pdfLetter
            if (pdf != null) AssistChip(onClick = {
                fetcher.fetch(DownloadRequest(pdf, p.midi, Score(title = p.title, composer = p.composer, source = "Mutopia",
                    detail = listOf(p.opus, p.source).filter { it.isNotEmpty() }.joinToString(" · "), pdf = "", pageUrl = p.infoUrl, license = p.license)))
            }, label = { Text(stringResource(R.string.open_score)) }, leadingIcon = { Icon(Icons.Filled.PictureAsPdf, null, Modifier.size(18.dp)) })
            else AssistChip(onClick = { openUrl(context, p.folder ?: p.infoUrl) }, label = { Text(stringResource(R.string.several_files)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)) })
            if (pdf != null && p.midi != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.MusicNote, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(2.dp))
                Text(stringResource(R.string.with_midi), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Bandas sonoras y música con derechos: no están en IMSLP ni en Mutopia, sólo se enlaza. */
@Composable
private fun Elsewhere(state: SearchState) {
    val context = LocalContext.current
    val q = state.song?.let { listOf(it.title, it.artist).filter(String::isNotBlank).joinToString(" ") } ?: state.query
    Column(Modifier.padding(top = 12.dp)) {
        Text(stringResource(R.string.elsewhere), Modifier.padding(start = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.elsewhere_sub), Modifier.padding(start = 4.dp, bottom = 8.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("MuseScore" to Links.musescore(q, state.pianoOnly), "Musicnotes" to Links.musicnotes(if (state.pianoOnly) "$q piano" else q),
                "IMSLP" to Links.imslpSearch(q), "YouTube" to Links.youtube("$q sheet music")).forEach { (name, url) ->
                AssistChip(onClick = { openUrl(context, url) }, label = { Text(name) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)) })
            }
        }
    }
}
