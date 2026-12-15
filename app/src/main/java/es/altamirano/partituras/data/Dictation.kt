package es.altamirano.partituras.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
import es.altamirano.partituras.core.Note
import es.altamirano.partituras.core.NoteTracker
import es.altamirano.partituras.core.Pitch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DictationState(
    val running: Boolean = false,
    /** Lo que suena ahora: nota MIDI y desviación en centésimas (como un afinador), o null. */
    val midi: Int? = null,
    val cents: Int = 0,
    val notes: List<Note> = emptyList(),
    val bpm: Int = 80,
)

/**
 * «Escribir notas»: escucha sin parar y va anotando la melodía. Con YIN, ventanas de 2048
 * muestras a 16 kHz (128 ms: dos periodos del Mi grave del bajo) cada 512 (32 ms). Sólo con la
 * app a la vista, como el reconocimiento.
 */
class Dictation(private val context: Context, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(DictationState(bpm = prefs.getInt("tempo", 80)))
    val state: StateFlow<DictationState> = _state.asStateFlow()
    private val tracker = NoteTracker()
    private var job: Job? = null
    private var t0 = 0L
    /** Al seguir escribiendo tras una pausa, el tiempo sigue donde se quedó (sin un silencio enorme). */
    private var offset = 0L

    fun hasPermission() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun start() {
        if (job?.isActive == true || !hasPermission()) return
        offset = synchronized(tracker) { tracker.result }.lastOrNull()?.let { it.startMs + it.durMs + 500 } ?: 0L
        t0 = SystemClock.elapsedRealtime()
        _state.update { it.copy(running = true) }
        job = scope.launch(Dispatchers.Default) { runCatching { run() }.onFailure { Log.w("Partituras", "dictado", it) }; stop() }
    }

    fun stop() {
        job?.cancel(); job = null
        val notes = synchronized(tracker) { repeat(NoteTracker.STABLE) { tracker.add(null, now()) }; tracker.result }   // cierra la última nota
        _state.update { it.copy(running = false, midi = null, notes = notes) }
    }

    fun clear() { synchronized(tracker) { tracker.clear() }; offset = 0; _state.update { it.copy(notes = emptyList()) } }

    fun setBpm(bpm: Int) { prefs.edit { putInt("tempo", bpm) }; _state.update { it.copy(bpm = bpm) } }

    private fun now() = SystemClock.elapsedRealtime() - t0 + offset

    @SuppressLint("MissingPermission")
    private suspend fun run() {
        val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        // UNPROCESSED si lo hay: sin el control de ganancia y la supresión de ruido de las llamadas.
        val rec = AudioRecord(MediaRecorder.AudioSource.UNPROCESSED, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, WINDOW * 4))
            .takeIf { it.state == AudioRecord.STATE_INITIALIZED }
            ?: AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, WINDOW * 4))
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return }
        val window = FloatArray(WINDOW)
        val hop = ShortArray(HOP)
        rec.startRecording()
        try {
            var lastUi = 0L
            while (kotlin.coroutines.coroutineContext.isActive) {
                var got = 0
                while (got < HOP) { val n = rec.read(hop, got, HOP - got); if (n <= 0) return; got += n }
                // La ventana avanza un salto: lo viejo a la izquierda, lo nuevo al final.
                System.arraycopy(window, HOP, window, 0, WINDOW - HOP)
                for (i in 0 until HOP) window[WINDOW - HOP + i] = hop[i] / 32768f
                val hz = Pitch.detectLive(window, HOP, RATE)
                val (midi, cents) = hz?.let { Pitch.midi(it) } ?: (null to 0)
                val at = now()
                val (sounding, notes) = synchronized(tracker) { tracker.add(midi, at); tracker.sounding to tracker.result }
                // La pantalla, como mucho 15 veces por segundo.
                if (at - lastUi >= 66) {
                    lastUi = at
                    _state.update { it.copy(midi = sounding ?: midi, cents = if (midi != null) cents else 0, notes = notes) }
                }
            }
        } finally { rec.stop(); rec.release() }
    }

    companion object {
        const val RATE = 16000
        const val WINDOW = 2048
        const val HOP = 512
    }
}
