package es.altamirano.partituras.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import es.altamirano.partituras.core.ImslpHit
import es.altamirano.partituras.core.MutopiaPiece
import es.altamirano.partituras.core.Query
import es.altamirano.partituras.core.Song
import es.altamirano.partituras.net.ImslpApi
import es.altamirano.partituras.net.MutopiaApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Loadable<out T> {
    data object Idle : Loadable<Nothing>
    data object Loading : Loadable<Nothing>
    data class Done<T>(val value: T) : Loadable<T>
    data object Failed : Loadable<Nothing>
}

data class SearchState(
    val query: String = "",
    val pianoOnly: Boolean = true,
    /** Lo que ha reconocido Shazam, si la búsqueda viene de ahí. */
    val song: Song? = null,
    val imslp: Loadable<List<ImslpHit>> = Loadable.Idle,
    val mutopia: Loadable<List<MutopiaPiece>> = Loadable.Idle,
    val mutopiaQuery: String = "",
    val mutopiaMore: Boolean = false,
    val loadingMore: Boolean = false,
    /** Lo último buscado a mano, lo más nuevo primero. */
    val recent: List<String> = emptyList(),
) {
    val searched get() = imslp != Loadable.Idle
}

/**
 * El buscador: IMSLP y Mutopia a la vez, cada uno con su estado (uno puede fallar y el otro no).
 * «Sólo piano» se recuerda entre sesiones.
 */
class Search(context: Context, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(SearchState(pianoOnly = prefs.getBoolean("soloPiano", true),
        recent = prefs.getString("recientes", "").orEmpty().split('\n').filter { it.isNotBlank() }))
    val state: StateFlow<SearchState> = _state.asStateFlow()
    private var jobs = listOf<Job>()

    fun setQuery(q: String) = _state.update { it.copy(query = q) }

    fun setPianoOnly(on: Boolean) {
        prefs.edit { putBoolean("soloPiano", on) }
        _state.update { it.copy(pianoOnly = on) }
        if (_state.value.searched) rerun()
    }

    private var lastImslp: List<String> = emptyList()
    private var lastMutopia: List<String> = emptyList()

    fun search() {
        val q = _state.value.query.trim()
        if (q.isEmpty()) return
        _state.update { it.copy(song = null) }
        remember(q)
        run(Query.candidates(q), listOf(Query.plain(q), Query.stems(q)).filter { it.isNotBlank() }.distinct())
    }

    /** Volver a una búsqueda reciente. */
    fun searchRecent(q: String) { setQuery(q); search() }

    fun clearRecent() { prefs.edit { remove("recientes") }; _state.update { it.copy(recent = emptyList()) } }

    private fun remember(q: String) {
        val list = (listOf(q) + _state.value.recent.filterNot { it.equals(q, ignoreCase = true) }).take(MAX_RECENT)
        prefs.edit { putString("recientes", list.joinToString("\n")) }
        _state.update { it.copy(recent = list) }
    }

    /** Lo que ha reconocido Shazam: se busca con el título y, si se puede, el apellido del artista. */
    fun searchSong(song: Song) {
        _state.update { it.copy(query = song.title, song = song) }
        val imslp = Query.fromSong(song.title, song.artist)
        run(imslp, (imslp.map { Query.plain(it.replace("*", "")) } + Query.stems(song.title)).filter { it.isNotBlank() }.distinct())
    }

    private fun rerun() = run(lastImslp, lastMutopia)

    private fun run(imslpQueries: List<String>, mutopiaQueries: List<String>) {
        jobs.forEach { it.cancel() }
        lastImslp = imslpQueries; lastMutopia = mutopiaQueries
        val piano = _state.value.pianoOnly
        _state.update { it.copy(imslp = Loadable.Loading, mutopia = Loadable.Loading, mutopiaMore = false) }
        jobs = listOf(
            scope.launch {
                val r = runCatching { ImslpApi.search(imslpQueries, piano) }.onFailure { Log.w(TAG, "IMSLP", it) }
                _state.update { it.copy(imslp = r.fold({ v -> Loadable.Done(v) }, { Loadable.Failed })) }
            },
            scope.launch {
                val r = runCatching { MutopiaApi.searchFirst(mutopiaQueries, piano) }.onFailure { Log.w(TAG, "Mutopia", it) }
                _state.update { s ->
                    r.fold({ found -> s.copy(mutopia = Loadable.Done(found?.second?.pieces.orEmpty()), mutopiaQuery = found?.first.orEmpty(),
                        mutopiaMore = found?.second?.more == true) }, { s.copy(mutopia = Loadable.Failed) })
                }
            },
        )
    }

    /** Los 10 siguientes de Mutopia (va de 10 en 10). */
    fun moreMutopia() {
        val s = _state.value
        val current = (s.mutopia as? Loadable.Done)?.value ?: return
        if (s.loadingMore || !s.mutopiaMore) return
        _state.update { it.copy(loadingMore = true) }
        scope.launch {
            val r = runCatching { MutopiaApi.search(s.mutopiaQuery, s.pianoOnly, current.size) }
            _state.update { st ->
                r.fold({ p -> st.copy(mutopia = Loadable.Done(current + p.pieces), mutopiaMore = p.more, loadingMore = false) },
                    { st.copy(loadingMore = false) })
            }
        }
    }

    companion object { private const val TAG = "Partituras"; const val MAX_RECENT = 8 }
}
