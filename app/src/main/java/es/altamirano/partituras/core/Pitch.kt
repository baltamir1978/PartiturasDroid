package es.altamirano.partituras.core

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * La altura de un sonido, como un afinador: el algoritmo YIN (de Cheveigné y Kawahara, 2002).
 * Sirve para **una sola nota a la vez** (voz, flauta, violín, una mano al piano); con acordes da la
 * nota que más pesa o nada. Por eso «Escribir notas» es para melodías.
 */
object Pitch {
    /** Por debajo de esto, silencio (RMS de muestras de 16 bits normalizadas a ±1). */
    const val SILENCE_RMS = 0.01
    /** El umbral de YIN: más bajo, más exigente con que el sonido sea periódico. */
    private const val THRESHOLD = 0.15
    /** Del La más grave del piano (27,5 Hz) no se baja: se queda en el Mi grave del bajo. */
    const val MIN_HZ = 40.0
    const val MAX_HZ = 2100.0

    fun rms(x: FloatArray): Double = sqrt(x.fold(0.0) { a, v -> a + v * v } / x.size.coerceAtLeast(1))

    /** La frecuencia fundamental en Hz, o null si es silencio o ruido. [x] debe cubrir dos periodos de la nota más grave. */
    fun detect(x: FloatArray, rate: Int): Double? {
        if (rms(x) < SILENCE_RMS) return null
        val maxLag = (rate / MIN_HZ).toInt().coerceAtMost(x.size / 2)
        val minLag = (rate / MAX_HZ).toInt().coerceAtLeast(2)
        if (maxLag <= minLag) return null
        val w = x.size - maxLag
        // Diferencia al cuadrado entre la señal y ella misma desplazada τ muestras.
        val d = DoubleArray(maxLag + 1)
        for (tau in 1..maxLag) {
            var s = 0.0
            for (i in 0 until w) { val v = x[i] - x[i + tau]; s += v * v }
            d[tau] = s
        }
        // Normalizada por la media acumulada: así no gana siempre el desplazamiento más pequeño.
        val n = DoubleArray(maxLag + 1); n[0] = 1.0
        var sum = 0.0
        for (tau in 1..maxLag) { sum += d[tau]; n[tau] = if (sum == 0.0) 1.0 else d[tau] * tau / sum }
        var tau = minLag
        while (tau < maxLag) {
            if (n[tau] < THRESHOLD) {
                while (tau + 1 < maxLag && n[tau + 1] < n[tau]) tau++
                break
            }
            tau++
        }
        if (tau >= maxLag || n[tau] >= THRESHOLD) return null
        // Interpolación parabólica alrededor del mínimo: precisión de fracciones de muestra.
        val better = if (tau in 1 until maxLag) {
            val a = n[tau - 1]; val b = n[tau]; val c = n[tau + 1]
            val den = a - 2 * b + c
            if (den != 0.0) tau + (a - c) / (2 * den) else tau.toDouble()
        } else tau.toDouble()
        return rate / better
    }

    /**
     * Para escuchar en directo con ventanas que se solapan: el silencio se decide con lo último que
     * ha llegado ([fresh] muestras), no con toda la ventana; si no, una nota seguida de silencio se
     * alargaría lo que dura la ventana.
     */
    fun detectLive(window: FloatArray, fresh: Int, rate: Int): Double? {
        var s = 0.0
        for (i in window.size - fresh until window.size) s += window[i] * window[i]
        if (sqrt(s / fresh) < SILENCE_RMS) return null
        return detect(window, rate)
    }

    /** Número MIDI (60 = Do central, 69 = La 440) y desviación en centésimas de semitono. */
    fun midi(hz: Double, a4: Double = 440.0): Pair<Int, Int> {
        val exact = 69 + 12 * log2(hz / a4)
        val note = exact.roundToInt()
        return note to ((exact - note) * 100).roundToInt()
    }

    fun hz(midi: Int, a4: Double = 440.0) = a4 * 2.0.pow((midi - 69) / 12.0)

    // Con sostenidos, como se dibujan en el pentagrama (Melody.staffStep).
    private val latin = listOf("Do", "Do♯", "Re", "Re♯", "Mi", "Fa", "Fa♯", "Sol", "Sol♯", "La", "La♯", "Si")
    private val english = listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")

    /** «La4», «C♯5»: con el octavo como en inglés (Do central = 4). */
    fun name(midi: Int, latinNames: Boolean): String =
        (if (latinNames) latin else english)[Math.floorMod(midi, 12)] + (Math.floorDiv(midi, 12) - 1)

    internal fun close(a: Double, b: Double, cents: Double) = abs(1200 * log2(a / b)) <= cents
}
