package es.altamirano.partituras.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** Una partitura descargada: el PDF (y el MIDI, si lo había) en `files/partituras/`. */
@Serializable
data class Score(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val composer: String,
    /** «IMSLP» o «Mutopia». */
    val source: String,
    /** La edición, el movimiento o el arreglo: lo que distingue dos PDF de la misma obra. */
    val detail: String = "",
    val pdf: String,
    val midi: String? = null,
    /** Dónde está en la web, para volver a ella. */
    val pageUrl: String? = null,
    val license: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    val favorite: Boolean = false,
    /** La página en la que se dejó, para seguir por ahí. */
    val lastPage: Int = 0,
)

/** La biblioteca, lo último primero, en `biblioteca.json`. Sin conexión se sigue pudiendo leer todo. */
class Library(context: Context) {
    val dir = File(context.filesDir, "partituras").apply { mkdirs() }
    private val file = File(context.filesDir, "biblioteca.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Score.serializer())
    private val _scores = MutableStateFlow(runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList()))
    val scores: StateFlow<List<Score>> = _scores.asStateFlow()

    fun pdfFile(s: Score) = File(dir, s.pdf)
    fun midiFile(s: Score) = s.midi?.let { File(dir, it) }

    /** El nombre de un fichero nuevo, sin pisar ninguno. */
    fun newFile(ext: String): File = File(dir, UUID.randomUUID().toString() + "." + ext)

    /** La misma partitura bajada dos veces (misma dirección) no se repite: se devuelve la que había. */
    fun find(pageUrl: String?, detail: String): Score? = _scores.value.firstOrNull { it.pageUrl == pageUrl && it.detail == detail && pdfFile(it).exists() }

    fun add(score: Score): Score { set(listOf(score) + _scores.value); return score }

    fun get(id: String) = _scores.value.firstOrNull { it.id == id }
    fun toggleFavorite(id: String) = set(_scores.value.map { if (it.id == id) it.copy(favorite = !it.favorite) else it })
    fun setLastPage(id: String, page: Int) {
        if (get(id)?.lastPage == page) return
        set(_scores.value.map { if (it.id == id) it.copy(lastPage = page) else it })
    }

    fun delete(id: String) {
        get(id)?.let { s -> pdfFile(s).delete(); midiFile(s)?.delete() }
        set(_scores.value.filterNot { it.id == id })
    }

    /** Un solo hilo: las escrituras salen en el orden en que se piden y fuera del hilo de la pantalla. */
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor()

    init {
        // Lo que dejó a medias una descarga cortada (la app cerrada por el sistema, sin batería).
        writer.execute { dir.listFiles { f -> f.name.endsWith(".part") }?.forEach { it.delete() } }
    }

    /**
     * La lista cambia al momento; el fichero se escribe aparte. Pasar de página llama aquí
     * (`setLastPage`) y escribir en el hilo de la pantalla podía dar un tirón en cada página.
     */
    private fun set(list: List<Score>) {
        _scores.value = list
        writer.execute {
            runCatching {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(json.encodeToString(serializer, list)); tmp.renameTo(file)
            }
        }
    }
}
