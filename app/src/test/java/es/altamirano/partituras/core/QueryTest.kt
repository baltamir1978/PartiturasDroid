package es.altamirano.partituras.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryTest {
    @Test fun catalogNumbersLikeImslp() {
        assertEquals(listOf("chopin", "nocturne", "\u0001Op.9"), Query.tokens("chopin nocturne op 9"))
        assertEquals("\u0001Op.27", Query.tokens("Opus 27")[0])
        assertEquals("\u0001K.545", Query.tokens("KV 545")[0])
        assertEquals("\u0001BWV 846", Query.tokens("bwv846")[0])
        assertEquals("\u0001No.14", Query.tokens("Sonata nº 14")[1])
        assertEquals("\u0001WoO 59", Query.tokens("WoO. 59")[0])
    }

    @Test fun firstCandidateHasWildcardsAndCatalog() {
        assertEquals("chopin* nocturne* Op.9", Query.candidates("chopin nocturne op 9").first())
        assertEquals("Mozart* sonata* K.545", Query.candidates("Mozart sonata KV 545").first())
    }

    @Test fun shazamClassicalTitleDropsKeyAndInnerNumber() {
        val c = Query.candidates("Nocturne No. 2 in E-Flat Major, Op. 9 No. 2")
        assertEquals("Nocturne* No.2 Op.9 No.2", c[0])
        assertTrue("sin los No.", "Nocturne* Op.9" in c)
    }

    @Test fun accentsAlsoWithout() {
        val c = Query.candidates("Gymnopédie")
        assertEquals(listOf("Gymnopédie*", "Gymnopedie*"), c)
    }

    @Test fun fromSongTriesSurnameFirst() {
        val c = Query.fromSong("Gymnopédie No. 1", "Erik Satie")
        assertEquals("Gymnopédie* No.1 Satie*", c[0])
        assertTrue(c.any { !it.contains("Satie") })
    }

    @Test fun fromSongStripsRemaster() {
        assertEquals("Clair* lune*", Query.fromSong("Clair de lune (Remastered 2015)", "").first())
    }

    @Test fun emptyQuery() {
        assertEquals(emptyList<String>(), Query.candidates("  de la  "))
    }

    @Test fun stemsWhenAccentIsMissing() {
        val c = Query.candidates("satie gymnopedie")
        assertTrue(c.toString(), "satie* gymno*" in c)
        assertEquals("satie gymno", Query.stems("satie gymnopedie"))
        assertEquals("chopin noctu Op.9", Query.stems("chopin nocturne op 9"))
        assertEquals("", Query.stems("interstellar"))
    }
}
