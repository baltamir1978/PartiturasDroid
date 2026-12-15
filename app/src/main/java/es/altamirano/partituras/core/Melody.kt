package es.altamirano.partituras.core

import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Una nota escrita: altura MIDI, cuándo empieza y cuánto dura (ms desde que se empezó a escribir). */
data class Note(val midi: Int, val startMs: Long, val durMs: Long)

/** Una nota ya medida en semicorcheas (1/16), para escribirla: [midi] null es un silencio. */
data class Written(val midi: Int?, val sixteenths: Int)

/**
 * De la sucesión de alturas que da [Pitch] (una cada pocos ms) a notas: una nota empieza cuando
 * la misma altura se repite [STABLE] veces seguidas (los primeros milisegundos de un sonido
 * bailan) y acaba cuando llega otra estable o el silencio. Va añadiendo: se le da cada lectura.
 */
class NoteTracker {
    private val notes = mutableListOf<Note>()
    private var candidate: Int? = null
    private var candidateSince = 0L
    private var candidateCount = 0
    private var current: Int? = null
    private var currentStart = 0L
    private var lastAt = 0L

    val result: List<Note> get() = notes + (current?.let { listOf(Note(it, currentStart, lastAt - currentStart)) } ?: emptyList())
    /** La nota que suena ahora mismo (ya estable), para enseñarla grande. */
    val sounding: Int? get() = current

    fun add(midi: Int?, atMs: Long) {
        lastAt = atMs
        if (midi == candidate) candidateCount++ else { candidate = midi; candidateSince = atMs; candidateCount = 1 }
        if (candidateCount < STABLE || candidate == current) return
        // Cambia lo que suena: se cierra la nota anterior donde empezó a sonar la nueva.
        current?.let { notes += Note(it, currentStart, candidateSince - currentStart) }
        current = candidate
        currentStart = candidateSince
    }

    fun clear() { notes.clear(); candidate = null; current = null; candidateCount = 0 }

    companion object { const val STABLE = 3 }
}

object Melody {
    /** Notas más cortas que esto son temblores entre dos notas: fuera. */
    const val MIN_NOTE_MS = 60L

    /**
     * Al compás: con el tempo dado (negras por minuto), cada nota y cada silencio entre notas pasa
     * a semicorcheas, como mínimo una. El silencio antes de la primera nota no se escribe.
     */
    fun quantize(notes: List<Note>, bpm: Int): List<Written> {
        val sixteenth = 60_000.0 / bpm / 4
        val clean = notes.filter { it.durMs >= MIN_NOTE_MS }
        val t0 = clean.firstOrNull()?.startMs ?: return emptyList()
        // Cada inicio y cada final, contado desde el principio: así el redondeo no se acumula.
        fun pos(t: Long) = ((t - t0) / sixteenth).roundToInt()
        val out = mutableListOf<Written>()
        var prevEnd = 0
        for (n in clean) {
            val start = maxOf(pos(n.startMs), prevEnd)
            val end = maxOf(pos(n.startMs + n.durMs), start + 1)
            if (start > prevEnd) out += Written(null, start - prevEnd)
            // Dos notas iguales seguidas se quedan separadas: se tocaron dos veces.
            out += Written(n.midi, end - start)
            prevEnd = end
        }
        return out
    }

    private val letters = listOf("C", "^C", "D", "^D", "E", "F", "^F", "G", "^G", "A", "^A", "B")

    /** La altura en ABC: Do central = `C`, una octava arriba `c`, más arriba `c'`, más abajo `C,`. */
    fun abcPitch(midi: Int): String {
        val name = letters[Math.floorMod(midi, 12)]
        val octave = Math.floorDiv(midi, 12) - 5        // 0 = la octava del Do central
        return when {
            octave >= 1 -> name.lowercase() + "'".repeat(octave - 1)
            else -> name + ",".repeat(-octave)
        }
    }

    private fun abcLen(n: Int) = if (n == 1) "" else n.toString()

    /**
     * ABC (abcnotation.com), con L:1/16 para que cada duración sea un número entero de
     * semicorcheas y compás de 4/4: las notas que cruzan la barra se parten con ligadura (`-`).
     */
    fun abc(written: List<Written>, bpm: Int, title: String): String {
        val sb = StringBuilder("X:1\nT:$title\nM:4/4\nL:1/16\nQ:1/4=$bpm\nK:C\n")
        var inBar = 0
        var barsInLine = 0
        for (w in written) {
            var left = w.sixteenths
            while (left > 0) {
                val take = minOf(left, BAR - inBar)
                left -= take
                sb.append(if (w.midi == null) "z" else abcPitch(w.midi)).append(abcLen(take))
                if (left > 0 && w.midi != null) sb.append('-')
                inBar += take
                if (inBar == BAR) {
                    inBar = 0; barsInLine++
                    sb.append(if (barsInLine % 4 == 0) " |\n" else " | ")
                } else sb.append(' ')
            }
        }
        val text = sb.toString().trimEnd()
        return (if (text.endsWith("|")) text.dropLast(1).trimEnd() else text) + " |]\n"
    }

    /** Un MIDI de una pista (formato 0) con piano: para escuchar lo escrito o abrirlo en otra app. */
    fun midiFile(written: List<Written>, bpm: Int): ByteArray {
        val ticks = 120                     // por negra: una semicorchea son 30
        val track = ByteArrayOutputStream()
        fun vlq(v: Int) {
            var buffer = v and 0x7F; var value = v shr 7
            while (value > 0) { buffer = (buffer shl 8) or ((value and 0x7F) or 0x80); value = value shr 7 }
            while (true) { track.write(buffer and 0xFF); if (buffer and 0x80 != 0) buffer = buffer shr 8 else break }
        }
        val usPerQuarter = 60_000_000 / bpm
        vlq(0); track.write(byteArrayOf(0xFF.toByte(), 0x51, 3, (usPerQuarter shr 16).toByte(), (usPerQuarter shr 8).toByte(), usPerQuarter.toByte()))
        vlq(0); track.write(byteArrayOf(0xC0.toByte(), 0))          // programa 0: piano de cola
        var pending = 0
        for (w in written) {
            val len = w.sixteenths * ticks / 4
            if (w.midi == null) { pending += len; continue }
            vlq(pending); track.write(byteArrayOf(0x90.toByte(), w.midi.toByte(), 90))
            vlq(len); track.write(byteArrayOf(0x80.toByte(), w.midi.toByte(), 0))
            pending = 0
        }
        vlq(pending); track.write(byteArrayOf(0xFF.toByte(), 0x2F, 0))
        val body = track.toByteArray()
        val out = ByteArrayOutputStream()
        out.write("MThd".toByteArray()); out.write(byteArrayOf(0, 0, 0, 6, 0, 0, 0, 1, 0, ticks.toByte()))
        out.write("MTrk".toByteArray())
        out.write(byteArrayOf((body.size shr 24).toByte(), (body.size shr 16).toByte(), (body.size shr 8).toByte(), body.size.toByte()))
        out.write(body)
        return out.toByteArray()
    }

    /**
     * Dónde va la nota en el pentagrama: el escalón diatónico (Do central = 28, cada línea o
     * espacio uno) y si lleva sostenido. Las teclas negras se escriben con sostenido.
     */
    fun staffStep(midi: Int): Pair<Int, Boolean> {
        val pc = Math.floorMod(midi, 12)
        val letter = intArrayOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6)[pc]
        val sharp = pc in intArrayOf(1, 3, 6, 8, 10)
        return (Math.floorDiv(midi, 12) - 1) * 7 + letter to sharp
    }

    const val BAR = 16
}
