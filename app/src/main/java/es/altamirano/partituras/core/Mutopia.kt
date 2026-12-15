package es.altamirano.partituras.core

/** Una pieza de Mutopia: partitura grabada con LilyPond, libre, con PDF y MIDI de descarga directa. */
data class MutopiaPiece(
    val id: String,
    val title: String,
    val composer: String,
    val opus: String,
    val instrument: String,
    val year: String,
    val style: String,
    val source: String,
    val license: String,
    val pdfA4: String?,
    val pdfLetter: String?,
    val midi: String?,
    val folder: String?,
) {
    val infoUrl get() = "https://www.mutopiaproject.org/cgibin/piece-info.cgi?id=$id"
}

/**
 * Mutopia no tiene API: su buscador (`make-table.cgi`) devuelve una tabla HTML por pieza
 * (`result-table`), siempre con la misma forma (comprobado el 15-dic-2026), de 10 en 10.
 */
object Mutopia {
    const val PAGE = 10

    fun searchUrl(query: String, pianoOnly: Boolean, startAt: Int = 0): String {
        val q = java.net.URLEncoder.encode(query, "UTF-8")
        return "https://www.mutopiaproject.org/cgibin/make-table.cgi?searchingfor=$q" +
            (if (pianoOnly) "&Instrument=Piano" else "") + (if (startAt > 0) "&startat=$startAt" else "")
    }

    private fun text(html: String) = html.replace(Regex("<[^>]+>"), "").replace("&nbsp;", " ").replace("&amp;", "&")
        .replace("&#8211;", "–").replace(Regex("\\s+"), " ").trim().let { if (it == "n/a") "" else it }

    fun parse(html: String): List<MutopiaPiece> =
        html.split("result-table").drop(1).mapNotNull { chunk ->
            val table = chunk.substringBefore("</table>")
            val cells = Regex("""<td[^>]*>(.*?)</td>""", RegexOption.DOT_MATCHES_ALL).findAll(table).map { it.groupValues[1] }.toList()
            if (cells.size < 12) return@mapNotNull null
            val links = Regex("""href="([^"]+)"""").findAll(table).map { it.groupValues[1] }.toList()
            val id = Regex("""piece-info\.cgi\?id=(\d+)""").find(table)?.groupValues?.get(1) ?: return@mapNotNull null
            MutopiaPiece(
                id = id,
                title = text(cells[0]),
                composer = text(cells[1]).removePrefix("by ").replace(Regex("\\s*\\([^)]*\\)$"), ""),
                opus = text(cells[2]),
                instrument = text(cells[4]).removePrefix("for "),
                year = text(cells[5]),
                style = text(cells[6]),
                source = text(cells[8]),
                license = text(cells[9]),
                pdfA4 = links.firstOrNull { it.endsWith("-a4.pdf") },
                pdfLetter = links.firstOrNull { it.endsWith("-let.pdf") },
                midi = links.firstOrNull { it.endsWith(".mid") },
                folder = links.firstOrNull { it.endsWith("/") && "/ftp/" in it },
            )
        }

    /** Hay más resultados si la página trae el enlace «Next 10». */
    fun hasMore(html: String) = Regex("""startat=\d+""").containsMatchIn(html) && html.contains("Next", ignoreCase = true)
}
