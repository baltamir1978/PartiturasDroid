package es.altamirano.partituras.data

import android.webkit.CookieManager
import es.altamirano.partituras.net.USER_AGENT
import es.altamirano.partituras.net.http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException

sealed interface DownloadResult {
    data object Ok : DownloadResult
    /** La web ha contestado con una página (IMSLP: la comprobación de que eres una persona o su aviso legal). */
    data object NeedsBrowser : DownloadResult
    data class Failed(val error: Throwable) : DownloadResult
}

/**
 * Bajar un fichero con las cookies de la vista web de la app. IMSLP pone delante de sus PDF una
 * comprobación anti-robots (un captcha, desde 2026) y a veces su aviso de derechos de autor: la
 * app **no los salta**. Si en vez del PDF llega una página, se abre esa página en la vista web
 * (`ImslpBrowser`) para que la resuelva la persona; IMSLP deja entonces una cookie que dura más de
 * un año, y las descargas siguientes ya salen directas, porque aquí se mandan esas mismas cookies.
 */
object Downloads {
    suspend fun download(url: String, dest: File, userAgent: String? = null): DownloadResult = withContext(Dispatchers.IO) {
        val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        val req = Request.Builder().url(url).header("User-Agent", userAgent ?: USER_AGENT)
            .apply { if (!cookies.isNullOrEmpty()) header("Cookie", cookies) }.build()
        try {
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext DownloadResult.Failed(IOException("HTTP ${r.code}"))
                val type = r.header("Content-Type").orEmpty().lowercase()
                if (type.startsWith("text/html")) return@withContext DownloadResult.NeedsBrowser
                val tmp = File(dest.parentFile, dest.name + ".part")
                // Si la red se corta a media descarga, el trozo no se queda ocupando sitio.
                try {
                    r.body.byteStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
                } catch (e: IOException) {
                    tmp.delete(); throw e
                }
                // Un PDF empieza por «%PDF»; si no, algo ha ido mal (una página sin el tipo bien puesto).
                if (dest.extension.equals("pdf", true) && !startsWithPdf(tmp)) {
                    tmp.delete(); return@withContext DownloadResult.NeedsBrowser
                }
                if (!tmp.renameTo(dest)) { tmp.delete(); return@withContext DownloadResult.Failed(IOException("no se pudo guardar")) }
                DownloadResult.Ok
            }
        } catch (e: IOException) { DownloadResult.Failed(e) }
    }

    private fun startsWithPdf(f: File): Boolean {
        val head = ByteArray(4)
        val n = f.inputStream().use { it.read(head) }
        return n == 4 && String(head, Charsets.ISO_8859_1) == "%PDF"
    }
}
