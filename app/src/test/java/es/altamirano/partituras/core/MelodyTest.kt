package es.altamirano.partituras.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class MelodyTest {
    private val rate = 16000

    /** Un tono con armónicos, como un instrumento de verdad (no un seno puro). */
    private fun tone(hz: Double, n: Int = 2048) = FloatArray(n) { i ->
        val t = i.toDouble() / rate
        (0.5 * sin(2 * PI * hz * t) + 0.25 * sin(4 * PI * hz * t) + 0.12 * sin(6 * PI * hz * t)).toFloat()
    }

    @Test fun yinFindsTheFundamental() {
        for (hz in listOf(82.41, 261.63, 440.0, 987.77)) {
            val f = Pitch.detect(tone(hz), rate)
            assertTrue("$hz → $f", f != null && Pitch.close(f, hz, 10.0))
        }
    }

    @Test fun silenceAndNoise() {
        assertNull(Pitch.detect(FloatArray(2048), rate))
        val r = java.util.Random(1)
        assertNull(Pitch.detect(FloatArray(2048) { (r.nextGaussian() * 0.3).toFloat() }, rate))
    }

    @Test fun midiAndNames() {
        assertEquals(69 to 0, Pitch.midi(440.0))
        assertEquals(60, Pitch.midi(261.63).first)
        assertEquals(69 to 20, Pitch.midi(445.1))
        assertEquals("La4", Pitch.name(69, true))
        assertEquals("C♯5", Pitch.name(73, false))
    }

    @Test fun trackerNeedsStableReadings() {
        val t = NoteTracker()
        // Do estable, un temblor de una lectura, Re estable, silencio.
        listOf(60, 60, 60, 60, 61, 60, 62, 62, 62, 62, null, null, null).forEachIndexed { i, m -> t.add(m, i * 50L) }
        assertEquals(listOf(Note(60, 0, 300), Note(62, 300, 200)), t.result)
        assertNull(t.sounding)
    }

    @Test fun quantizeToSixteenths() {
        // A 60 negras por minuto una semicorchea son 250 ms.
        val w = Melody.quantize(listOf(Note(60, 1000, 980), Note(62, 2010, 480), Note(64, 3000, 30), Note(64, 3000, 1000)), 60)
        assertEquals(listOf(Written(60, 4), Written(62, 2), Written(null, 2), Written(64, 4)), w)
    }

    @Test fun abcWithBarsAndTies() {
        assertEquals("C", Melody.abcPitch(60)); assertEquals("c", Melody.abcPitch(72)); assertEquals("c'", Melody.abcPitch(84))
        assertEquals("C,", Melody.abcPitch(48)); assertEquals("^F", Melody.abcPitch(66))
        val abc = Melody.abc(listOf(Written(60, 12), Written(62, 8), Written(null, 4), Written(64, 8)), 90, "Prueba")
        assertTrue(abc, abc.startsWith("X:1\nT:Prueba\nM:4/4\nL:1/16\nQ:1/4=90\nK:C\n"))
        assertTrue(abc, abc.endsWith("C12 D4- | D4 z4 E8 |]\n"))
    }

    @Test fun midiFileHeader() {
        val m = Melody.midiFile(listOf(Written(60, 4)), 120)
        assertArrayEquals("MThd".toByteArray(), m.copyOfRange(0, 4))
        assertArrayEquals("MTrk".toByteArray(), m.copyOfRange(14, 18))
        // Fin de pista al final.
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0x2F, 0), m.copyOfRange(m.size - 3, m.size))
    }

    @Test fun staff() {
        assertEquals(28 to false, Melody.staffStep(60))
        assertEquals(28 to true, Melody.staffStep(61))
        assertEquals(35 to false, Melody.staffStep(72))
        assertEquals(30 to false, Melody.staffStep(64))  // Mi4: primera línea de la clave de sol
    }

    /**
     * De principio a fin, como `Dictation`: ventanas de 2048 muestras cada 512 sobre una melodía
     * sintética (Do4 medio segundo, Mi4 medio segundo, un silencio y Sol4 un segundo) a 120 por minuto.
     */
    @Test fun pipelineWritesTheMelody() {
        val parts = listOf(261.63 to 0.5, 329.63 to 0.5, 0.0 to 0.25, 392.0 to 1.0, 0.0 to 0.3)
        val signal = FloatArray((parts.sumOf { it.second } * rate).toInt())
        var i = 0
        for ((hz, secs) in parts) repeat((secs * rate).toInt()) {
            val t = it.toDouble() / rate
            if (i < signal.size) signal[i] = if (hz == 0.0) 0f else (0.4 * sin(2 * PI * hz * t) + 0.2 * sin(4 * PI * hz * t)).toFloat()
            i++
        }
        val tracker = NoteTracker()
        val window = FloatArray(2048)
        var pos = 0
        while (pos + 512 <= signal.size) {
            System.arraycopy(window, 512, window, 0, 2048 - 512)
            System.arraycopy(signal, pos, window, 2048 - 512, 512)
            pos += 512
            tracker.add(Pitch.detectLive(window, 512, rate)?.let { Pitch.midi(it).first }, pos * 1000L / rate)
        }
        val written = Melody.quantize(tracker.result, 120)
        assertEquals(listOf(60, 64, null, 67), written.map { it.midi })
        assertEquals(listOf(4, 4, 2, 8), written.map { it.sixteenths })
    }
}
