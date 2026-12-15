package es.altamirano.partituras.ui

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaPlayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import es.altamirano.partituras.R
import es.altamirano.partituras.core.Melody
import es.altamirano.partituras.core.Pitch
import es.altamirano.partituras.core.Written
import java.io.File
import java.util.Locale

/**
 * «Escribir notas»: lo que suena, como un afinador (nota y aguja), y la melodía escrita en un
 * pentagrama doble según se toca. Para una melodía a una voz: con acordes sale la nota que más pesa.
 */
@Composable
fun DictationView(onListen: () -> Unit) {
    val context = LocalContext.current
    val dictation = context.app.dictation
    val state by dictation.state.collectAsStateWithLifecycle()
    val view = LocalView.current
    LaunchedEffect(state.running) { view.keepScreenOn = state.running }
    val latin = Locale.getDefault().language in setOf("es", "fr", "it", "pt")
    val written = remember(state.notes, state.bpm) { Melody.quantize(state.notes, state.bpm) }
    val player = remember { MidiPreview() }
    DisposableEffect(Unit) { onDispose { player.release(); dictation.stop() } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = gutter(), vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        // La nota que suena, grande, con la desviación en centésimas.
        val midi = state.midi
        Text(midi?.let { Pitch.name(it, latin) } ?: "—", fontSize = 56.sp, fontWeight = FontWeight.Bold,
            color = if (midi != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Tuner(if (midi != null) state.cents else null)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(when { state.running -> R.string.dictation_running; !dictation.hasPermission() -> R.string.mic_needed; else -> R.string.dictation_hint }), fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 480.dp))
        Spacer(Modifier.height(12.dp))
        Staff(written)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.running) Button(onClick = dictation::stop) { Icon(Icons.Filled.Stop, null); Text("  " + stringResource(R.string.stop)) }
            else Button(onClick = onListen) {
                Icon(Icons.Filled.Mic, null)
                Text("  " + stringResource(if (state.notes.isEmpty()) R.string.dictation_start else R.string.dictation_continue))
            }
            if (!state.running && written.isNotEmpty()) FilledTonalButton(onClick = { player.play(context, Melody.midiFile(written, state.bpm)) }) {
                Icon(Icons.Filled.PlayArrow, stringResource(R.string.play_midi))
            }
        }
        // El tempo decide cómo se escriben las duraciones: lo tocado no cambia.
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { dictation.setBpm((state.bpm - 5).coerceAtLeast(40)) }) { Icon(Icons.Filled.Remove, stringResource(R.string.slower)) }
            Text(stringResource(R.string.tempo_bpm, state.bpm), Modifier.width(120.dp), textAlign = TextAlign.Center)
            IconButton(onClick = { dictation.setBpm((state.bpm + 5).coerceAtMost(200)) }) { Icon(Icons.Filled.Add, stringResource(R.string.faster)) }
        }
        if (!state.running && written.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val title = stringResource(R.string.dictation_title)
            AssistChip(onClick = { share(context, "dictado.abc", "text/vnd.abc", Melody.abc(written, state.bpm, title).toByteArray()) },
                label = { Text("ABC") }, leadingIcon = { Icon(Icons.Filled.Share, null, Modifier.size(18.dp)) })
            AssistChip(onClick = { share(context, "dictado.mid", "audio/midi", Melody.midiFile(written, state.bpm)) },
                label = { Text("MIDI") }, leadingIcon = { Icon(Icons.Filled.Share, null, Modifier.size(18.dp)) })
            AssistChip(onClick = dictation::clear, label = { Text(stringResource(R.string.clear_notes)) },
                leadingIcon = { Icon(Icons.Filled.Delete, null, Modifier.size(18.dp)) })
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.dictation_note), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 480.dp))
    }
}

/** La aguja: verde cerca del centro (±10 centésimas), como en un afinador. */
@Composable
private fun Tuner(cents: Int?) {
    val label = cents?.let { stringResource(R.string.cents, it) } ?: ""
    Box(Modifier.width(240.dp).height(28.dp).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh))
        Box(Modifier.size(2.dp, 20.dp).background(MaterialTheme.colorScheme.onSurfaceVariant))
        if (cents != null) {
            val ok = kotlin.math.abs(cents) <= 10
            Box(Modifier.offset(x = (cents.coerceIn(-50, 50) * 2.2f).dp).size(14.dp).clip(CircleShape)
                .background(if (ok) Color(0xFF2E9D5B) else MaterialTheme.colorScheme.primary))
        }
    }
    Text(cents?.let { (if (it > 0) "+" else "") + it + " ¢" } ?: " ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// --- El pentagrama ------------------------------------------------------------------------

/** Escalones diatónicos (Do central = 28) de las líneas: clave de fa (Sol2…La3) y de sol (Mi4…Fa5). */
private val bassLines = listOf(18, 20, 22, 24, 26)
private val trebleLines = listOf(30, 32, 34, 36, 38)
private const val TOP_STEP = 46       // lo más agudo que cabe (Sol6), con líneas adicionales
private const val BOTTOM_STEP = 10    // lo más grave (Fa1)

@Composable
private fun Staff(written: List<Written>) {
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    val total = written.sumOf { it.sixteenths }
    val unit = 11.dp
    val width = maxOf(unit * (total + 4) + 48.dp, 320.dp)
    val scroll = rememberScrollState()
    // Lo último que se ha tocado, siempre a la vista.
    LaunchedEffect(total) { scroll.animateScrollTo(scroll.maxValue) }
    val desc = stringResource(R.string.staff_desc, written.count { it.midi != null })
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
        .horizontalScroll(scroll).semantics { contentDescription = desc }) {
        Canvas(Modifier.width(width).height(250.dp).padding(vertical = 12.dp)) {
            val half = size.height / (TOP_STEP - BOTTOM_STEP)
            fun y(step: Int) = (TOP_STEP - step) * half
            val left = with(density) { 24.dp.toPx() }
            val u = with(density) { unit.toPx() }
            for (s in bassLines + trebleLines) drawLine(faint, Offset(0f, y(s)), Offset(size.width, y(s)), strokeWidth = 1.5f)
            drawLine(ink, Offset(4f, y(38)), Offset(4f, y(18)), strokeWidth = 5f)   // el corchete del sistema
            val sharpPaint = Paint().apply { color = ink.toArgb(); textSize = half * 3.2f; isAntiAlias = true; typeface = Typeface.DEFAULT_BOLD }
            var pos = 0
            for (w in written) {
                val x = left + pos * u + u
                if (w.midi == null) {
                    // Silencio: un rectángulo en el centro del sistema, ancho según lo que dura.
                    drawRect(faint, Offset(x - u * 0.4f, y(29) - half * 0.6f), Size(u * 0.8f, half * 1.2f))
                } else {
                    val (step, sharp) = Melody.staffStep(w.midi)
                    drawNote(step.coerceIn(BOTTOM_STEP, TOP_STEP), sharp, w.sixteenths, x, half, ::y, ink, accent, sharpPaint)
                }
                pos += w.sixteenths
                if (pos % Melody.BAR == 0) {
                    val bx = left + pos * u + u * 0.5f
                    drawLine(faint, Offset(bx, y(38)), Offset(bx, y(18)), strokeWidth = 1.5f)
                }
            }
        }
    }
}

private fun DrawScope.drawNote(step: Int, sharp: Boolean, sixteenths: Int, x: Float, half: Float, y: (Int) -> Float,
                               ink: Color, accent: Color, sharpPaint: Paint) {
    val cy = y(step)
    // Líneas adicionales: por encima de la clave de sol, por debajo de la de fa y el Do central.
    val ledger = mutableListOf<Int>()
    if (step >= 40) for (s in 40..step step 2) ledger += s
    if (step <= 16) for (s in 16 downTo step step 2) ledger += s
    if (step == 28) ledger += 28
    for (s in ledger) drawLine(ink, Offset(x - half * 1.9f, y(s)), Offset(x + half * 1.9f, y(s)), strokeWidth = 1.5f)
    val hollow = sixteenths >= 8            // blanca o redonda
    rotate(-20f, Offset(x, cy)) {
        val tl = Offset(x - half * 1.3f, cy - half * 0.9f)
        val sz = Size(half * 2.6f, half * 1.8f)
        if (hollow) drawOval(accent, tl, sz, style = Stroke(width = half * 0.45f)) else drawOval(accent, tl, sz)
    }
    if (sixteenths < 16) {
        // La plica: hacia arriba en la mitad baja de cada pentagrama, hacia abajo en la alta.
        val up = if (step >= 28) step < 34 else step < 22
        val sx = if (up) x + half * 1.15f else x - half * 1.15f
        drawLine(accent, Offset(sx, cy), Offset(sx, if (up) cy - half * 7 else cy + half * 7), strokeWidth = half * 0.3f)
        // Corchea (2) o semicorchea (1): sus banderas, como trazos.
        val flags = when { sixteenths <= 1 -> 2; sixteenths <= 3 -> 1; else -> 0 }
        repeat(flags) { i ->
            val fy = if (up) cy - half * 7 + i * half * 1.5f else cy + half * 7 - i * half * 1.5f
            drawLine(accent, Offset(sx, fy), Offset(sx + half * 1.6f, fy + (if (up) half * 2.2f else -half * 2.2f)), strokeWidth = half * 0.35f)
        }
    }
    if (sharp) drawContext.canvas.nativeCanvas.drawText("♯", x - half * 3.6f, cy + half * 1.1f, sharpPaint)
}

// --- Compartir y escuchar -----------------------------------------------------------------

private fun share(context: Context, name: String, mime: String, bytes: ByteArray) {
    val file = File(context.app.library.dir, name).apply { writeBytes(bytes) }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    runCatching {
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Escuchar lo escrito: el MIDI con el sintetizador de Android. */
private class MidiPreview {
    private var mp: MediaPlayer? = null
    fun play(context: Context, bytes: ByteArray) {
        release()
        val file = File(context.cacheDir, "escuchar.mid").apply { writeBytes(bytes) }
        mp = runCatching { MediaPlayer().apply { setDataSource(file.path); prepare(); start() } }.getOrNull()
    }
    fun release() { mp?.release(); mp = null }
}
