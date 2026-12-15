@file:OptIn(ExperimentalMaterial3Api::class)

package es.altamirano.partituras.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import es.altamirano.common.ui.onSecondaryClick
import es.altamirano.partituras.R
import es.altamirano.partituras.data.Score

/** Lo descargado, para leerlo sin conexión. Las favoritas, arriba si se filtra por ellas. */
@Composable
fun LibraryScreen(open: (Overlay) -> Unit) {
    val library = LocalContext.current.app.library
    val scores by library.scores.collectAsStateWithLifecycle()
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Score?>(null) }
    val side = gutter()
    if (scores.isEmpty()) { Empty(Icons.Filled.LibraryMusic, stringResource(R.string.library_empty), stringResource(R.string.library_empty_hint)); return }
    val shown = if (favoritesOnly) scores.filter { it.favorite } else scores
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = side, end = side, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "titulo") {
            Text(stringResource(R.string.tab_library), Modifier.padding(start = 4.dp, top = 6.dp), fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        item(key = "filtro") {
            FilterChip(favoritesOnly, { favoritesOnly = !favoritesOnly }, { Text(stringResource(R.string.favorites)) },
                leadingIcon = { Icon(Icons.Filled.Favorite, null, Modifier.size(18.dp)) })
        }
        items(shown, key = { it.id }) { s ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                .onSecondaryClick { toDelete = s }.clickable { open(Overlay.Viewer(s.id)) }.padding(start = 16.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(if (s.midi != null) Icons.Filled.MusicNote else Icons.Filled.PictureAsPdf, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(s.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(s.composer, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(listOf(s.source, s.detail).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { library.toggleFavorite(s.id) }) {
                    Icon(if (s.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        stringResource(if (s.favorite) R.string.unmark_favorite else R.string.mark_favorite),
                        tint = if (s.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { toDelete = s }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
    toDelete?.let { s ->
        AlertDialog(onDismissRequest = { toDelete = null }, title = { Text(s.title) }, text = { Text(stringResource(R.string.delete_confirm)) },
            confirmButton = { TextButton(onClick = { library.delete(s.id); toDelete = null }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
fun AboutScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).let { "${it.versionName} (${it.longVersionCode})" } }.getOrDefault("?")
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.about)) },
            navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = gutter(), vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Section { Text(stringResource(R.string.about_text)) }
            Section(stringResource(R.string.sources)) {
                LabelValue("IMSLP", "imslp.org") { openUrl(context, "https://imslp.org") }
                HorizontalDivider(color = MaterialTheme.colorScheme.background)
                LabelValue("Mutopia", "mutopiaproject.org") { openUrl(context, "https://www.mutopiaproject.org") }
                HorizontalDivider(color = MaterialTheme.colorScheme.background)
                LabelValue(stringResource(R.string.music_recognition), "Shazam")
                Text(stringResource(R.string.sources_note), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Section(stringResource(R.string.privacy)) { Text(stringResource(R.string.privacy_text)) }
            Section { LabelValue(stringResource(R.string.version), version) }
            Spacer(Modifier.height(8.dp))
        }
    }
}
