package es.altamirano.partituras.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import es.altamirano.common.shazam.ShazamSignature
import es.altamirano.partituras.core.Song
import es.altamirano.partituras.net.Shazam
import es.altamirano.partituras.net.ShazamOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface ListenState {
    data object Idle : ListenState
    /** [misses]: intentos sin reconocer, para decir «no lo reconozco» tras unos cuantos. */
    data class Listening(val misses: Int = 0) : ListenState
    data class Found(val song: Song) : ListenState
    data object NotFound : ListenState
    data object PermissionDenied : ListenState
}

/**
 * Escucha hasta reconocer lo que suena y para: aquí no hay letra que seguir, sólo hace falta
 * saber qué obra es para buscar su partitura. La forma de escuchar es la de Letras (16 kHz mono
 * en un búfer circular, primer intento con 5 s y luego cada 3 s con los últimos 10 s), y se
 * rinde a los 30 s. Sólo con la app a la vista: al irse, se para.
 */
class Listener(private val context: Context, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow<ListenState>(ListenState.Idle)
    val state: StateFlow<ListenState> = _state.asStateFlow()
    private var job: Job? = null

    fun hasPermission() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun start() {
        if (job?.isActive == true) return
        if (!hasPermission()) { _state.value = ListenState.PermissionDenied; return }
        _state.value = ListenState.Listening()
        job = scope.launch(Dispatchers.Default) { runCatching { run() }.onFailure { Log.w(TAG, "escucha", it); _state.value = ListenState.NotFound } }
    }

    fun stop() {
        job?.cancel(); job = null
        if (_state.value is ListenState.Listening) _state.value = ListenState.Idle
    }

    fun reset() { stop(); _state.value = ListenState.Idle }
    fun permissionDenied() { _state.value = ListenState.PermissionDenied }

    @SuppressLint("MissingPermission")
    private suspend fun run() {
        val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, RATE))
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); _state.value = ListenState.NotFound; return }
        val ring = Ring(RATE * WINDOW_S)
        val reader = scope.launch(Dispatchers.IO) {
            val block = ShortArray(RATE / 10)
            rec.startRecording()
            try {
                // Un error del micrófono vuelve al instante: sin la espera, el bucle giraba a tope
                // de CPU; si no se arregla en unos segundos, se deja de leer.
                var errors = 0
                while (isActive) {
                    val n = rec.read(block, 0, block.size)
                    if (n > 0) { errors = 0; ring.write(block, n) }
                    else if (n < 0) { if (++errors > 25) break; kotlinx.coroutines.delay(200) }
                }
            } finally { rec.stop(); rec.release() }
        }
        try {
            var nextAt = RATE * FIRST_S.toLong()
            var misses = 0
            while (kotlin.coroutines.coroutineContext.isActive) {
                if (ring.total < nextAt) { delay(200); continue }
                when (val outcome = Shazam.recognize(ShazamSignature.of(ring.last(RATE * WINDOW_S)))) {
                    is ShazamOutcome.Match -> { _state.value = ListenState.Found(outcome.song); return }
                    else -> {
                        misses++
                        if (ring.total > RATE * GIVE_UP_S.toLong()) { _state.value = ListenState.NotFound; return }
                        _state.value = ListenState.Listening(misses)
                        if (outcome == ShazamOutcome.Failed) delay(2000)
                        nextAt = ring.total + RATE * 3L
                    }
                }
            }
        } finally { reader.cancel() }
    }

    private class Ring(size: Int) {
        private val buf = ShortArray(size)
        @Volatile var total = 0L; private set

        @Synchronized fun write(block: ShortArray, n: Int) {
            for (i in 0 until n) buf[((total + i) % buf.size).toInt()] = block[i]
            total += n
        }

        @Synchronized fun last(n: Int): ShortArray {
            val count = minOf(n.toLong(), total, buf.size.toLong()).toInt()
            val start = total - count
            return ShortArray(count) { buf[((start + it) % buf.size).toInt()] }
        }
    }

    companion object {
        private const val TAG = "Partituras"
        const val RATE = 16000
        const val WINDOW_S = 10
        const val FIRST_S = 5
        const val GIVE_UP_S = 30
    }
}
