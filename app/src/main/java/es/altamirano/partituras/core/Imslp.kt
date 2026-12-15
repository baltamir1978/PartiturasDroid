package es.altamirano.partituras.core

import kotlinx.serialization.Serializable

/** Una obra encontrada en IMSLP: el título de su página es «Obra (Apellido, Nombre)». */
@Serializable
data class ImslpHit(val page: String, val size: Int) {
    val work: String get() = page.substringBeforeLast(" (", page)
    val composer: String get() = page.substringAfterLast(" (", "").removeSuffix(")").let(Imslp::composerName)
}

/** Un PDF de una obra. [part] es «Complete», un movimiento…; [arrangement], null si es la original. */
data class ImslpFile(
    val name: String,
    val description: String,
    val part: String,
    val arrangement: String?,
    val editor: String,
    val publisher: String,
    val copyright: String,
    val typeset: Boolean,
)

data class ImslpWork(
    val page: String,
    val title: String,
    val opus: String,
    val composer: String,
    val instrumentation: String,
    val year: String,
    val style: String,
    val files: List<ImslpFile>,
)

/**
 * La página de una obra de IMSLP es una plantilla (`{{#fte:imslppage …}}`) con secciones
 * `*****FILES*****`, `*****WORK INFO*****`…; dentro de FILES, encabezados `====Parte====`,
 * `===Arrangements and Transcriptions===` y `=====Para qué (quién)=====`, y un bloque
 * `{{#fte:imslpfile …}}` por edición, que puede traer varios ficheros (`File Name 1`, `2`…).
 */
object Imslp {
    /** «Chopin, Frédéric» → «Frédéric Chopin». */
    fun composerName(s: String): String {
        val parts = s.split(", ", limit = 2)
        return if (parts.size == 2) "${parts[1]} ${parts[0]}" else s
    }

    private fun section(text: String, name: String): String {
        val i = text.indexOf("*****$name*****").takeIf { it >= 0 } ?: return ""
        val start = text.indexOf('\n', i).takeIf { it >= 0 } ?: return ""
        val end = Regex("""\n\|\s*\*{5}""").find(text, start)?.range?.first ?: text.length
        return text.substring(start, end)
    }

    private fun field(block: String, key: String): String =
        Regex("""(?m)^\|\s*${Regex.escape(key)}\s*=(.*)$""").find(block)?.groupValues?.get(1)?.trim().orEmpty()

    /** Los bloques `{{#fte:imslpfile … }}`, con su posición, contando las llaves anidadas. */
    private fun fileBlocks(text: String): List<Pair<Int, String>> {
        val out = mutableListOf<Pair<Int, String>>()
        var i = text.indexOf("{{#fte:imslpfile")
        while (i >= 0) {
            var depth = 0; var j = i
            while (j < text.length - 1) {
                if (text[j] == '{' && text[j + 1] == '{') { depth++; j += 2; continue }
                if (text[j] == '}' && text[j + 1] == '}') { depth--; j += 2; if (depth == 0) break; continue }
                j++
            }
            out += i to text.substring(i, j)
            i = text.indexOf("{{#fte:imslpfile", j)
        }
        return out
    }

    fun parseWork(page: String, wikitext: String): ImslpWork {
        val info = section(wikitext, "WORK INFO")
        val files = section(wikitext, "FILES")
        val headings = Regex("""(?m)^(={3,5})\s*([^=\n]+?)\s*\1\s*$""").findAll(files).map { Triple(it.range.first, it.groupValues[1].length, it.groupValues[2]) }.toList()
        val result = mutableListOf<ImslpFile>()
        for ((pos, block) in fileBlocks(files)) {
            // Lo que manda en cada bloque es el último encabezado de cada nivel que hay antes.
            val before = headings.filter { it.first < pos }
            val arrIndex = before.indexOfLast { it.second == 3 }
            val inArrangements = arrIndex >= 0 && before[arrIndex].third.contains("Arrangement", ignoreCase = true)
            val part = before.lastOrNull { it.second == 4 }?.third?.let(::wiki).orEmpty().ifEmpty { "Complete" }
            val arrangement = if (inArrangements) before.drop(arrIndex).lastOrNull { it.second == 5 }?.third?.trimStart('*')?.let(::wiki) ?: "" else null
            val editor = wiki(field(block, "Editor"))
            val publisher = wiki(field(block, "Publisher Information"))
            val copyright = wiki(field(block, "Copyright"))
            val typeset = field(block, "Image Type").contains("Typeset", ignoreCase = true)
            var n = 1
            while (true) {
                val name = field(block, "File Name $n").ifEmpty { break }
                if (name.endsWith(".pdf", ignoreCase = true)) {
                    result += ImslpFile(name, wiki(field(block, "File Description $n")), part, arrangement, editor, publisher, copyright, typeset)
                }
                n++
            }
        }
        val composer = page.substringAfterLast(" (", "").removeSuffix(")").let(::composerName)
        return ImslpWork(
            page = page,
            title = wiki(field(info, "Work Title")).ifEmpty { page.substringBeforeLast(" (") },
            opus = wiki(field(info, "Opus/Catalogue Number")),
            composer = composer,
            instrumentation = wiki(field(info, "Instrumentation")),
            year = wiki(field(info, "Year/Date of Composition")),
            style = wiki(field(info, "Piece Style")),
            files = result,
        )
    }

    private val keyNames = mapOf('b' to "B", 'e' to "E", 'a' to "A", 'd' to "D", 'g' to "G", 'c' to "C", 'f' to "F")

    /** `{{K|Eb}}` → «E♭ major», `{{K|bb}}` → «B♭ minor» (como lo escribe IMSLP en inglés). */
    fun key(code: String): String {
        val c = code.trim()
        if (c.isEmpty()) return ""
        val minor = c[0].isLowerCase()
        val note = keyNames[c[0].lowercaseChar()] ?: c[0].uppercase()
        val acc = when (c.drop(1)) { "b" -> "♭"; "#", "s" -> "♯"; else -> "" }
        return "$note$acc ${if (minor) "minor" else "major"}"
    }

    /**
     * Texto legible a partir del marcado del wiki. Sólo lo que sale en los campos que se enseñan:
     * enlaces a personas (`{{LinkEd|Nombre|Apellido|…}}`), tonalidades, editoriales (`{{P|…}}`),
     * `[[enlaces|texto]]`, cursivas y `<br>`. Las plantillas que no se conocen se quitan.
     */
    fun wiki(s: String): String {
        var t = s
        repeat(4) { // de dentro afuera: las plantillas se anidan
            t = Regex("""\{\{([^{}]*)\}\}""").replace(t) { m ->
                val args = m.groupValues[1].split('|')
                val name = args[0].trim()
                when {
                    name.startsWith("Link", ignoreCase = true) && args.size >= 3 -> "${args[1]} ${args[2]}".trim()
                    name.equals("K", true) || name.equals("Key", true) -> key(args.getOrNull(1).orEmpty())
                    name == "P" -> listOf(args.getOrNull(2), args.getOrNull(3), args.getOrNull(4)).mapNotNull { it?.trim()?.ifEmpty { null } }.joinToString(", ")
                    name == "RC" -> listOf(args.getOrNull(2), args.getOrNull(3), args.getOrNull(5)).mapNotNull { it?.trim()?.ifEmpty { null } }.joinToString(", ")
                    name == "FE" -> "First edition"
                    name == "EN" -> "–"
                    name == "HMB" -> args.getOrNull(1).orEmpty()
                    name == "plain" -> args.getOrNull(2) ?: args.getOrNull(1).orEmpty()
                    else -> ""
                }
            }
        }
        t = Regex("""\[\[(?:[^|\]]*\|)?([^\]]*)\]\]""").replace(t, "$1")
        t = Regex("""\[https?://\S+\s+([^\]]*)\]""").replace(t, "$1")
        t = t.replace(Regex("(?i)<br\\s*/?>"), ", ").replace(Regex("<[^>]+>"), "").replace("'''", "").replace("''", "")
            .replace("&nbsp;", " ").replace("&amp;", "&")
        return t.replace(Regex("\\s+"), " ").replace(Regex("(,\\s*)+$"), "").replace(Regex("^\\s*,\\s*"), "").replace(" ,", ",").trim()
    }

    /** IMSLP guarda los nombres con `_` o espacios indistintamente; la API quiere `File:` + espacios. */
    fun fileTitle(name: String) = "File:" + name.replace('_', ' ')

    /** Páginas que son redirecciones o de usuarios (unos pocos bytes): fuera de los resultados. */
    const val MIN_PAGE_SIZE = 300
}
