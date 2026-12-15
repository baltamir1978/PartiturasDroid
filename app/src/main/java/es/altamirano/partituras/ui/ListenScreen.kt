package es.altamirano.partituras.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Button
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import es.altamirano.common.ui.CenteredScroll
import es.altamirano.partituras.R
import es.altamirano.partituras.core.Song
import es.altamirano.partituras.data.ListenState

/**
 * Reconocer lo que suena. A diferencia de Letras no empieza solo al abrir (aquí se viene sobre
 * todo a buscar): se toca el micrófono. Al reconocer, se busca su partitura en la pestaña Buscar.
 */
@Composable
fun ListenScreen(onListen: () -> Unit, onDictate: () -> Unit, onSearch: (Song) -> Unit) {
    var notes by rememberSaveable { mutableStateOf(false) }
    val app = LocalContext.current.app
    Column(Modifier.fillMaxSize()) {
        // Dos maneras de escuchar: saber qué obra es, o escribir la melodía que suena.
        SingleChoiceSegmentedButtonRow(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) {
            SegmentedButton(!notes, { notes = false; app.dictation.stop() }, SegmentedButtonDefaults.itemShape(0, 2)) { Text(stringResource(R.string.mode_recognize)) }
            SegmentedButton(notes, { notes = true; app.listener.stop() }, SegmentedButtonDefaults.itemShape(1, 2)) { Text(stringResource(R.string.mode_notes)) }
        }
        Box(Modifier.weight(1f)) { if (notes) DictationView(onDictate) else Recognize(onListen, onSearch) }
    }
}

@Composable
private fun Recognize(onListen: () -> Unit, onSearch: (Song) -> Unit) {
    val context = LocalContext.current
    val listener = context.app.listener
    val state by listener.state.collectAsStateWithLifecycle()
    val view = LocalView.current
    LaunchedEffect(state) {
        view.keepScreenOn = state is ListenState.Listening
        (state as? ListenState.Found)?.let { onSearch(it.song) }
    }
    when (val s = state) {
        ListenState.PermissionDenied -> Empty(Icons.Filled.MicOff, stringResource(R.string.no_mic), stringResource(R.string.mic_needed)) {
            Button(onClick = {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }) { Text(stringResource(R.string.open_settings)) }
            TextButton(onClick = onListen) { Text(stringResource(R.string.retry)) }
        }
        else -> CenteredScroll(PaddingValues(32.dp)) {
            val on = s is ListenState.Listening
            val pulse by rememberInfiniteTransition(label = "onda").animateFloat(0.55f, 1f,
                infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "onda")
            Box(Modifier.size(136.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainer), contentAlignment = Alignment.Center) {
                Icon(if (on) Icons.Filled.GraphicEq else Icons.Filled.Mic, null, Modifier.size(56.dp).graphicsLayer { if (on) alpha = pulse },
                    tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(24.dp))
            Text(stringResource(when (s) { is ListenState.Listening -> R.string.listening; ListenState.NotFound -> R.string.not_recognized; else -> R.string.listen_title }),
                fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(when {
                s is ListenState.Listening && s.misses >= 2 -> R.string.still_listening
                s is ListenState.Listening -> R.string.listening_hint
                s == ListenState.NotFound -> R.string.not_recognized_hint
                else -> R.string.listen_hint
            }), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 480.dp))
            Spacer(Modifier.height(24.dp))
            if (on) TextButton(onClick = listener::stop) { Text(stringResource(R.string.stop)) }
            else Button(onClick = onListen) { Icon(Icons.Filled.Mic, null); Text("  " + stringResource(R.string.listen), fontWeight = FontWeight.SemiBold) }
            if (s == ListenState.NotFound) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.or_search), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
