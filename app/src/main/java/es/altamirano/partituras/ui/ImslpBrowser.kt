@file:OptIn(ExperimentalMaterial3Api::class)

package es.altamirano.partituras.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import es.altamirano.partituras.R

/**
 * IMSLP ha contestado con una página en vez del PDF: su comprobación anti-robots (un captcha) o
 * su aviso de derechos de autor. Se enseña tal cual para que la resuelva quien usa la app; la
 * app no la rellena ni la salta. En cuanto la web empieza a dar el PDF (la vista web lo trata
 * como una descarga) o deja la cookie de «ya has pasado la comprobación», se baja desde la app
 * con esas mismas cookies y se abre.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ImslpBrowser(request: DownloadRequest, onClose: () -> Unit) {
    val context = LocalContext.current
    val fetcher = context.app.fetcher
    var loading by remember { mutableStateOf(true) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var cleared by remember { mutableStateOf(hasClearance()) }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.imslp_check), maxLines = 1) },
            navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, stringResource(R.string.cancel)) } },
            actions = { IconButton(onClick = { web?.loadUrl(request.pdfUrl) }) { Icon(Icons.Filled.Refresh, stringResource(R.string.retry)) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Text(stringResource(R.string.imslp_check_hint), Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp, 10.dp),
                fontSize = 13.sp)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true   // el captcha de IMSLP es JavaScript
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    // La vista web no enseña PDF: cuando IMSLP por fin lo da, llega como descarga.
                    setDownloadListener { url, userAgent, _, mime, _ ->
                        if (mime.contains("pdf", true) || url.endsWith(".pdf", true)) {
                            CookieManager.getInstance().flush()
                            fetcher.fetch(request.copy(pdfUrl = url), userAgent)
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        // Esta vista sólo está para pasar la comprobación de IMSLP y sus espejos.
                        // Un enlace que se toca y lleva a otro sitio (publicidad) se abre en el
                        // navegador, no aquí dentro con JavaScript y las cookies de la descarga.
                        // Las redirecciones a los espejos no vienen de un toque y siguen su curso.
                        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                            val host = req.url.host.orEmpty().lowercase()
                            val ours = "imslp" in host || "petrucci" in host
                            if (ours || !req.isForMainFrame || !req.hasGesture()) return false
                            runCatching {
                                view.context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, req.url)
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                            return true
                        }
                        override fun onPageFinished(view: WebView, url: String) {
                            loading = false
                            // Pasada la comprobación, IMSLP dice «vuelve atrás y prueba otra vez»: se hace solo, una vez.
                            if (!cleared && hasClearance()) { cleared = true; view.loadUrl(request.pdfUrl) }
                        }
                        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) { loading = true }
                    }
                    loadUrl(request.pdfUrl)
                    web = this
                }
            }, onRelease = { it.destroy() })
        }
    }
}

private fun hasClearance() = CookieManager.getInstance().getCookie("https://imslp.org")?.contains("BOT_DETECT_CLEARED") == true
