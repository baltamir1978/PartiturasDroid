package es.altamirano.partituras.core

import kotlinx.serialization.Serializable
import java.net.URLEncoder

/** Lo que reconoce Shazam. [genre] («Classical», «Soundtrack»…) decide dónde buscar primero. */
@Serializable
data class Song(
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val genre: String? = null,
) {
    /**
     * Las bandas sonoras y la música actual tienen derechos: no están en IMSLP ni en Mutopia, y
     * hay que mandar a MuseScore o a una tienda. Shazam lo dice en el género.
     */
    val likelyCopyrighted: Boolean
        get() = genre != null && !genre.contains("Classical", true) && !genre.contains("Clásica", true) &&
            !genre.contains("Opera", true) && !genre.contains("Ópera", true)
}

/** Los sitios a los que sólo se enlaza: tienen las partituras con derechos y no tienen API. */
object Links {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun imslpPage(page: String) = "https://imslp.org/wiki/" + enc(page.replace(' ', '_')).replace("%2F", "/").replace("%28", "(").replace("%29", ")").replace("%2C", ",")
    fun imslpSearch(q: String) = "https://imslp.org/index.php?title=Special:Search&fulltext=1&search=" + enc(q)
    /** Con «piano» en el texto: el filtro de instrumento de su web no tiene un número documentado. */
    fun musescore(q: String, piano: Boolean) = "https://musescore.com/sheetmusic?text=" + enc(if (piano) "$q piano" else q)
    fun musicnotes(q: String) = "https://www.musicnotes.com/search/go?w=" + enc(q)
    fun youtube(q: String) = "https://www.youtube.com/results?search_query=" + enc(q)
}
