package es.altamirano.partituras.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Una página con la forma de las de IMSLP (resumida a mano), para no depender de la red. */
class ImslpTest {
    private val page = """
{{#fte:imslppage

| *****AUDIO***** =
====Complete====
{{#fte:imslpaudio
|File Name 1=audio.mp3
}}
| *****FILES***** =
====Complete====
{{#fte:imslpfile
|File Name 1=PMLP1-Nocturnes_Op9.pdf
|File Description 1=Complete Score
|Editor={{LinkEd|Theodor|Kullak|1818|1882}}
|Image Type=Normal Scan
|Publisher Information={{P|Schirmer|G. Schirmer|New York|1881}}
|Copyright=Public Domain
}}
====Andante (No.2)====
{{#fte:imslpfile
|File Name 1=PMLP1-No2.pdf
|File Name 2=PMLP1-No2.mid
|File Description 1=Andante ({{K|Eb}})
|Editor={{FE}} (German)
|Image Type=Typeset
|Copyright=Creative Commons Attribution 4.0
}}
===Arrangements and Transcriptions===
====Andante (No.2)====
=====For Violin and Piano (Sarasate)=====
{{#fte:imslpfile
|File Name 1=PMLP1-Violin.pdf
|File Name 2=PMLP1-Violin-part.pdf
|File Description 1=Piano Score
|File Description 2=Violin Part
|Editor=[[Pablo de Sarasate|Sarasate]]<br>''arranger''
|Copyright=Public Domain
}}
| *****WORK INFO*****

|Work Title=Nocturnes
|Opus/Catalogue Number=Op.9
|Year/Date of Composition=1830-31
|Piece Style=Romantic
|Instrumentation=piano

| *****END OF TEMPLATE***** }}
""".trimIndent()

    @Test fun workInfo() {
        val w = Imslp.parseWork("Nocturnes, Op.9 (Chopin, Frédéric)", page)
        assertEquals("Nocturnes", w.title)
        assertEquals("Op.9", w.opus)
        assertEquals("Frédéric Chopin", w.composer)
        assertEquals("piano", w.instrumentation)
        assertEquals("1830-31", w.year)
    }

    @Test fun filesOnlyPdfWithSectionsAndArrangements() {
        val f = Imslp.parseWork("X (A, B)", page).files
        assertEquals(listOf("PMLP1-Nocturnes_Op9.pdf", "PMLP1-No2.pdf", "PMLP1-Violin.pdf", "PMLP1-Violin-part.pdf"), f.map { it.name })
        assertEquals("Complete", f[0].part); assertNull(f[0].arrangement)
        assertEquals("Theodor Kullak", f[0].editor)
        assertEquals("New York, 1881", f[0].publisher.substringAfter("G. Schirmer, "))
        assertFalse(f[0].typeset)
        assertEquals("Andante (No.2)", f[1].part); assertTrue(f[1].typeset)
        assertEquals("Andante (E♭ major)", f[1].description)
        assertEquals("For Violin and Piano (Sarasate)", f[2].arrangement)
        assertEquals("Violin Part", f[3].description)
        assertEquals("Sarasate, arranger", f[2].editor)
    }

    @Test fun hitNames() {
        val h = ImslpHit("Piano Sonata No.14, Op.27 No.2 (Beethoven, Ludwig van)", 50000)
        assertEquals("Piano Sonata No.14, Op.27 No.2", h.work)
        assertEquals("Ludwig van Beethoven", h.composer)
    }

    @Test fun keys() {
        assertEquals("B♭ minor", Imslp.key("bb"))
        assertEquals("F♯ major", Imslp.key("F#"))
    }

    @Test fun fileTitle() = assertEquals("File:PMLP1 Nocturnes Op9.pdf", Imslp.fileTitle("PMLP1_Nocturnes_Op9.pdf"))
}
