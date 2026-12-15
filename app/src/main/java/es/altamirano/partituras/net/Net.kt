package es.altamirano.partituras.net

import es.altamirano.common.shazam.ShazamSignature
import es.altamirano.partituras.core.Imslp
import es.altamirano.partituras.core.ImslpHit
import es.altamirano.partituras.core.ImslpWork
import es.altamirano.partituras.core.Mutopia
import es.altamirano.partituras.core.MutopiaPiece
import es.altamirano.partituras.core.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

/** IMSLP pide a los programas que se identifiquen. */
const val USER_AGENT = "Partituras-Android/0.2 (https://github.com/baltamir1978/PartiturasDroid)"

val http: OkHttpClient = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
private val json = Json { ignoreUnknownKeys = true }

private fun get(url: String): String {
    val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
    return http.newCall(req).execute().use { r ->
        if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
        r.body.string()
    }
}

private fun JsonElement?.obj() = this as? JsonObject
private fun JsonElement?.arr() = this as? JsonArray
private fun JsonElement?.str() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

sealed interface ShazamOutcome {
    data class Match(val song: Song) : ShazamOutcome
    data object NoMatch : ShazamOutcome
    data object Failed : ShazamOutcome
}

/**
 * Shazam sin ShazamKit, como en Letras y FMDroid: la misma petición que su app, con la huella
 * calculada en el móvil (`ShazamSignature`, de droid-common). **No es una API pública**: si
 * Shazam la cambia, deja de reconocer.
 */
object Shazam {
    suspend fun recognize(signature: ShazamSignature): ShazamOutcome = withContext(Dispatchers.IO) {
        val lang = Locale.getDefault().language.ifEmpty { "en" }
        val country = Locale.getDefault().country.ifEmpty { "ES" }
        val url = "https://amp.shazam.com/discovery/v5/$lang/$country/android/-/tag/" +
            "${UUID.randomUUID().toString().uppercase()}/${UUID.randomUUID().toString().uppercase()}" +
            "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true" +
            "&hubv5minorversion=v5.1&hidelb=true&video=v3"
        val body = buildJsonObject {
            put("timezone", TimeZone.getDefault().id)
            putJsonObject("signature") { put("uri", signature.toUri()); put("samplems", signature.sampleMs) }
            put("timestamp", System.currentTimeMillis())
            putJsonObject("context") {}
            putJsonObject("geolocation") {}
        }.toString()
        val req = Request.Builder().url(url)
            .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 14)").header("Accept", "*/*").header("Accept-Language", lang)
            .post(body.toRequestBody("application/json".toMediaType())).build()
        try {
            http.newCall(req).execute().use { r -> if (!r.isSuccessful) ShazamOutcome.Failed else parse(r.body.string()) }
        } catch (e: IOException) { ShazamOutcome.Failed }
    }

    fun parse(text: String): ShazamOutcome {
        val data = runCatching { json.parseToJsonElement(text).obj() }.getOrNull() ?: return ShazamOutcome.Failed
        val match = data["matches"].arr()?.firstOrNull()
        val track = data["track"].obj()
        if (match == null || track == null) return ShazamOutcome.NoMatch
        val title = track["title"].str() ?: return ShazamOutcome.NoMatch
        // El `offset` (en qué segundo va) no hace falta: todavía no se sigue la partitura al compás.
        return ShazamOutcome.Match(Song(title, track["subtitle"].str().orEmpty(), track["images"].obj()?.get("coverart").str(),
            track["genres"].obj()?.get("primary").str()))
    }
}

/**
 * IMSLP por su API de MediaWiki (`api.php`). Se busca en los títulos de las páginas, que son
 * «Obra (Apellido, Nombre)». Los PDF no se bajan por aquí: ver `Downloads`.
 */
object ImslpApi {
    private const val API = "https://imslp.org/api.php"

    private fun api(vararg params: Pair<String, String>): JsonObject {
        val url = API.toHttpUrl().newBuilder().apply {
            addQueryParameter("format", "json"); params.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        return json.parseToJsonElement(get(url.toString())).obj() ?: throw IOException("IMSLP ilegible")
    }

    /** Una consulta tal cual (ya preparada por `Query`): los títulos que salen, redirecciones incluidas. */
    private fun searchOnce(q: String): List<String> =
        api("action" to "query", "list" to "search", "srsearch" to q, "srwhat" to "title", "srlimit" to "50")["query"]
            .obj()?.get("search").arr().orEmpty().mapNotNull { it.obj()?.get("title").str() }

    /**
     * Prueba las consultas de [candidates] en orden hasta que una da obras. Las redirecciones se
     * siguen («Fur elise» → «Für Elise, WoO 59 (Beethoven…)», «Claire de Lune» → «Suite
     * bergamasque»): sin tildes, muchas veces sólo casa la redirección. Las páginas grandes son
     * las de las obras de verdad (muchas ediciones); las pequeñas, arreglos de usuarios.
     */
    suspend fun search(candidates: List<String>, pianoOnly: Boolean): List<ImslpHit> = withContext(Dispatchers.IO) {
        for (q in candidates) {
            val titles = searchOnce(q)
            if (titles.isEmpty()) continue
            val hits = resolve(titles, pianoOnly)
            if (hits.isNotEmpty()) return@withContext hits
        }
        emptyList()
    }

    /**
     * Sigue las redirecciones y mira tamaño y categorías de lo que queda, de 50 en 50. Con
     * [pianoOnly], sólo lo que IMSLP tiene en «For piano» (original o arreglo).
     */
    private fun resolve(titles: List<String>, pianoOnly: Boolean): List<ImslpHit> {
        val out = linkedMapOf<String, ImslpHit>()
        titles.chunked(50).forEach { chunk ->
            val q = api("action" to "query", "titles" to chunk.joinToString("|"), "redirects" to "1", "prop" to "info|categories",
                "clcategories" to "Category:For piano|Category:For piano (arr)", "cllimit" to "500")["query"].obj()
            q?.get("pages").obj()?.values?.forEach { e ->
                val p = e.obj() ?: return@forEach
                val title = p["title"].str() ?: return@forEach
                val size = (p["length"] as? JsonPrimitive)?.intOrNull ?: 0
                val piano = p["categories"].arr()?.isNotEmpty() == true
                if (size >= Imslp.MIN_PAGE_SIZE && "(" in title && (!pianoOnly || piano)) out[title] = ImslpHit(title, size)
            }
        }
        return out.values.sortedByDescending { it.size }
    }

    suspend fun work(page: String): ImslpWork = withContext(Dispatchers.IO) {
        val pages = api("action" to "query", "prop" to "revisions", "rvprop" to "content", "titles" to page, "redirects" to "1")["query"].obj()?.get("pages").obj()
        val p = pages?.values?.firstOrNull().obj() ?: throw IOException("IMSLP: sin página")
        val text = p["revisions"].arr()?.firstOrNull().obj()?.get("*").str() ?: throw IOException("IMSLP: página vacía")
        Imslp.parseWork(p["title"].str() ?: page, text)
    }

    /** La dirección y el tamaño de un fichero. La dirección puede llevar a la comprobación anti-robots. */
    suspend fun fileUrl(name: String): Pair<String, Long>? = withContext(Dispatchers.IO) {
        val pages = api("action" to "query", "titles" to Imslp.fileTitle(name), "prop" to "imageinfo", "iiprop" to "url|size")["query"].obj()?.get("pages").obj()
        val info = pages?.values?.firstOrNull().obj()?.get("imageinfo").arr()?.firstOrNull().obj() ?: return@withContext null
        val url = info["url"].str() ?: return@withContext null
        (if (url.startsWith("//")) "https:$url" else url) to ((info["size"] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L)
    }
}

object MutopiaApi {
    data class Page(val pieces: List<MutopiaPiece>, val more: Boolean)

    suspend fun search(query: String, pianoOnly: Boolean, startAt: Int = 0): Page = withContext(Dispatchers.IO) {
        val html = get(Mutopia.searchUrl(query, pianoOnly, startAt))
        Page(Mutopia.parse(html), Mutopia.hasMore(html))
    }

    /** Mutopia busca por palabras sueltas: se prueban las consultas hasta que una da algo. */
    suspend fun searchFirst(queries: List<String>, pianoOnly: Boolean): Pair<String, Page>? {
        for (q in queries.take(4)) {
            val page = search(q, pianoOnly)
            if (page.pieces.isNotEmpty()) return q to page
        }
        return null
    }
}
