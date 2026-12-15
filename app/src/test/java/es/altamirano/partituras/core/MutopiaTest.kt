package es.altamirano.partituras.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Con la forma de la tabla de resultados de Mutopia (15-dic-2026), datos inventados. */
class MutopiaTest {
    private val base = "https://www.mutopiaproject.org/ftp/AutorA/O1/pieza"
    private val html = """
<table class="outer-table">
<tr><td>
<table class="table-bordered result-table">
<tr><td>Nocturne No. 3</td>
<td>by A. Autor (1810–1849)</td>
<td>Op. 1, No. 3</td>
<td>&nbsp;</td>
</tr><tr>
<td>for Piano</td>
<td>1832</td>
<td>Romantic</td>
<td><i>n/a</i></td>
</tr><tr>
<td>Editorial, 1915</td>
<td><a href="../legal.html#ccasa">Creative Commons Attribution-ShareAlike 4.0</a></td>
<td><a href="piece-info.cgi?id=1955">More Information</a></td>
<td>2014/05/26</td>
</tr><tr>
<td>Download: <a href="$base/pieza.ly">.ly file</a></td>
<td><a href="$base/pieza.mid">.mid file</a></td>
<td><a href="$base/pieza-preview.svg">Preview image</a></td>
<td><a href="$base/">Appropriate FTP area</a></td>
</tr><tr>
<td><a href="$base/pieza-a4.ps.gz">A4 .ps file (gzipped)</a></td>
<td><a href="$base/pieza-a4.pdf">A4 .pdf file</a></td>
<td><a href="$base/pieza-let.ps.gz">Letter .ps file (gzipped)</a></td>
<td><a href="$base/pieza-let.pdf">Letter .pdf file</a></td>
</tr>
</table>
</tr></td>
<tr><td>
<table class="table-bordered result-table">
<tr><td>Cuarteto</td><td>by B. Otro</td><td></td><td></td></tr>
<tr><td>for Violin, Viola, Cello</td><td>1800</td><td>Classical</td><td></td></tr>
<tr><td>Fuente</td><td>Public Domain</td><td><a href="piece-info.cgi?id=7">More Information</a></td><td>2001/01/01</td></tr>
<tr><td>Download: <a href="$base/q.ly">.ly file</a></td><td><a href="$base/q.mid">.mid file</a></td><td></td><td><a href="$base/">Appropriate FTP area</a></td></tr>
<tr><td><a href="$base/q-a4-pdfs.zip">A4 .pdf files (zipped)</a></td><td></td><td></td><td></td></tr>
</table>
</tr></td>
</table>
""".trimIndent()

    @Test fun parsesPieces() {
        val p = Mutopia.parse(html)
        assertEquals(2, p.size)
        with(p[0]) {
            assertEquals("1955", id)
            assertEquals("Nocturne No. 3", title)
            assertEquals("A. Autor", composer)
            assertEquals("Op. 1, No. 3", opus)
            assertEquals("Piano", instrument)
            assertEquals("Creative Commons Attribution-ShareAlike 4.0", license)
            assertEquals("$base/pieza-a4.pdf", pdfA4)
            assertEquals("$base/pieza.mid", midi)
        }
        assertNull("varios PDF en zip: no hay uno solo", p[1].pdfA4)
        assertEquals("$base/", p[1].folder)
    }

    @Test fun searchUrl() {
        assertEquals("https://www.mutopiaproject.org/cgibin/make-table.cgi?searchingfor=chopin+nocturne&Instrument=Piano&startat=10",
            Mutopia.searchUrl("chopin nocturne", true, 10))
    }

    @Test fun more() {
        assertFalse(Mutopia.hasMore(html))
        assertTrue(Mutopia.hasMore("""<a href="make-table.cgi?startat=10&searchingfor=X">Next 10</a>"""))
    }

    @Test fun copyrightGuess() {
        assertTrue(Song("Cornfield Chase", "Hans Zimmer", genre = "Soundtrack").likelyCopyrighted)
        assertFalse(Song("Nocturne", "Chopin", genre = "Classical").likelyCopyrighted)
        assertFalse(Song("Nocturne", "Chopin").likelyCopyrighted)
    }
}
