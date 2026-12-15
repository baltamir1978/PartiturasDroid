package es.altamirano.partituras.core

import java.text.Normalizer

/**
 * Cómo se pregunta a IMSLP. Su buscador compara palabras enteras del título, sin plurales ni
 * acentos sueltos (medido el 15-dic-2026): «chopin nocturne op 9» no encuentra «Nocturnes, Op.9
 * (Chopin, Frédéric)», pero «chopin nocturne* Op.9» sí. Así que:
 * - los números de catálogo se escriben como en sus títulos (`Op.9`, `No.14`, `K.545`, `BWV 846`);
 * - las palabras largas llevan comodín (`nocturne*` casa con «Nocturnes»);
 * - si no sale nada, se prueba con menos palabras (ver [candidates]).
 */
object Query {
    /** Prefijos de catálogo → cómo los escribe IMSLP. `kv` es el Köchel alemán. */
    private val catalog = listOf(
        "opus" to "Op.", "op" to "Op.", "no" to "No.", "nr" to "No.", "n" to "No.", "num" to "No.",
        "kv" to "K.", "k" to "K.", "bwv" to "BWV ", "hwv" to "HWV ", "woo" to "WoO ", "d" to "D.", "s" to "S.",
        "l" to "L.", "cd" to "CD ", "hob" to "Hob.", "rv" to "RV ", "sz" to "Sz.", "bb" to "BB ", "fs" to "FS ",
    )
    private val catalogRe = Regex("""(?i)\b(${catalog.joinToString("|") { it.first }})(?![a-z])\.?\s*º?\s*(\d+[a-z]?)""")

    /** Palabras que no ayudan a encontrar una obra (y en Shazam vienen en muchos títulos). */
    private val stop = setOf(
        "in", "the", "of", "and", "for", "a", "an", "de", "del", "la", "le", "les", "el", "en", "y", "et", "und", "für",
        "major", "minor", "mayor", "menor", "dur", "moll", "majeur", "mineur",
        "flat", "sharp", "bemol", "sostenido", "live", "remastered", "remaster", "version",
    )
    private val keyRe = Regex("""(?i)^[a-h](-?(flat|sharp|bemol|sostenido|dur|moll|is|es))?$""")

    /** Quita acentos: el buscador de IMSLP distingue «Gymnopédie» de «Gymnopedie». */
    fun fold(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    /** Junta «op 9», «Op. 9», «opus 9» en `Op.9`, y lo demás en palabras. */
    fun tokens(text: String): List<String> {
        val marked = catalogRe.replace(text) { m ->
            val pre = catalog.first { it.first.equals(m.groupValues[1], ignoreCase = true) }.second
            " \u0001" + pre.replace(' ', '\u0002') + m.groupValues[2] + " "
        }
        return marked.split(Regex("[\\s,;:()\\[\\]\"“”«»/–—]+|(?<!\\w)-|-(?!\\w)"))
            .map { it.trim('.', '\'', '’') }
            .filter { it.isNotEmpty() }
            .map { it.replace('\u0002', ' ') }
    }

    private fun String.isCatalog() = startsWith('\u0001')
    private fun String.clean() = removePrefix("\u0001")

    /** Un término para IMSLP: los números, tal cual; las palabras largas, con comodín. */
    private fun term(t: String): String = when {
        t.isCatalog() -> t.clean()
        t.length >= 4 && t.all { it.isLetter() || it == '\'' || it == '-' } -> "$t*"
        else -> t
    }

    private fun useful(t: String) = t.isCatalog() || (t.lowercase() !in stop && !keyRe.matches(t) && !(t.length == 1 && !t[0].isDigit()))

    /**
     * Las consultas que se prueban, de la más precisa a la más suelta, sin repetir:
     * 1. todo lo útil (sin «in E-flat major» ni palabras vacías);
     * 2. sin los `No.N`, que en IMSLP suelen ser el número dentro de la colección
     *    («Nocturne No.2, Op.9 No.2» está en «Nocturnes, Op.9»);
     * 3. sólo los números de catálogo y las dos palabras más largas;
     * 4. las dos palabras más largas solas;
     * 5. y 6. las de 1 y 3 con las palabras largas cortadas a su raíz (`gymno*`): sin tilde,
     *    «gymnopedie*» no encuentra «Gymnopédies», pero la raíz sí.
     * Y si algo lleva acentos, cada una también sin ellos.
     */
    fun candidates(text: String): List<String> {
        val all = tokens(text).filter(::useful)
        if (all.isEmpty()) return emptyList()
        val words = all.filterNot { it.isCatalog() }
        val longest = words.filter { it.length >= 3 && it.any(Char::isLetter) }.sortedByDescending { it.length }.take(2).toSet()
        val noNumbers = all.filterNot { it.isCatalog() && it.clean().startsWith("No.") }
        val catalogAndLongest = all.filter { (it.isCatalog() && !it.clean().startsWith("No.")) || it in longest }
        val variants = (listOf(all, noNumbers, catalogAndLongest, all.filter { it in longest })
            .filter { it.isNotEmpty() }
            .map { v -> v.joinToString(" ", transform = ::term) }) +
            listOf(all, catalogAndLongest).filter { v -> v.size >= 2 && v.any(::isLong) }.map { v -> v.joinToString(" ") { if (isLong(it)) stem(it) + "*" else term(it) } }
        return variants.flatMap { q -> listOf(q, fold(q)) }.distinct()
    }

    /**
     * Lo que se busca a partir de lo que ha reconocido Shazam. En clásica, `artist` puede ser el
     * compositor («Erik Satie») o el intérprete («Lang Lang»): se prueba primero con su apellido
     * y después sin él.
     */
    fun fromSong(title: String, artist: String): List<String> {
        val cleanTitle = title.replace(Regex("""(?i)\s*[(\[][^)\]]*(remaster|live|version|feat|from)[^)\]]*[)\]]"""), "")
        val surname = artist.split(Regex("\\s*(,|&| and | y | feat\\.? )\\s*")).firstOrNull()?.trim()?.split(' ')?.lastOrNull().orEmpty()
        val withArtist = if (surname.length >= 3) candidates("$cleanTitle $surname") else emptyList()
        return (withArtist + candidates(cleanTitle)).distinct()
    }

    private fun isLong(t: String) = !t.isCatalog() && t.length >= STEM_FROM && t.all { it.isLetter() }
    private fun stem(t: String) = fold(t).take(STEM)

    /**
     * Las raíces de lo escrito, para Mutopia (que busca por trozos de palabra, todos a la vez):
     * «satie gymnopedie» → «satie gymno».
     */
    fun stems(text: String): String {
        val t = tokens(text).filter(::useful)
        // Una palabra sola cortada casa con demasiado («inter» de «interstellar»).
        return if (t.size < 2) "" else t.joinToString(" ") { if (isLong(it)) stem(it) else fold(it.clean()) }
    }

    private const val STEM = 5
    private const val STEM_FROM = 7

    /** Para Mutopia, MuseScore y demás: palabras normales, sin acentos ni comodines. */
    fun plain(text: String): String = fold(text).replace(Regex("\\s+"), " ").trim()
}
