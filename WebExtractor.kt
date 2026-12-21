package com.mike.textocartapdf

import android.annotation.SuppressLint
import android.content.Context
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

class WebExtractor(private val context: Context) {
    private val requestSeq = AtomicLong(0L)

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun extract(
        webView: WebView,
        url: String,
        mode: ExtractionMode,
        userAgent: UserAgentPreset,
        timeoutSeconds: Int,
        onStatus: (String) -> Unit
    ): ExtractionResult = withContext(Dispatchers.Main) {
        val readabilityJs = ReadabilityBridge.loadReadabilityAsset(context)
        val mainHandler = Handler(Looper.getMainLooper())

        suspendCancellableCoroutine { cont ->
            val requestId = requestSeq.incrementAndGet()
            webView.tag = requestId
            val finished = AtomicBoolean(false)
            val pollingStarted = AtomicBoolean(false)
            var lastLength = -1
            var stableHits = 0
            var pollCount = 0

            fun cleanup() {
                mainHandler.removeCallbacksAndMessages(null)
                try {
                    if (webView.tag == requestId) {
                        webView.stopLoading()
                        webView.webViewClient = WebViewClient()
                        webView.webChromeClient = null
                    }
                } catch (_: Exception) {
                }
            }

            fun finish(result: ExtractionResult) {
                if (finished.compareAndSet(false, true)) {
                    cleanup()
                    if (cont.isActive) cont.resume(result)
                }
            }

            fun runExtraction() {
                if (finished.get()) return
                val hasAsset = mode == ExtractionMode.READABILITY && !readabilityJs.isNullOrBlank()
                if (hasAsset && readabilityJs != null) {
                    onStatus("Ejecutando Mozilla Readability.js...")
                    val inject = ReadabilityBridge.buildInjectionWrapper(readabilityJs)
                    webView.evaluateJavascript(inject) { _ ->
                        if (finished.get()) return@evaluateJavascript
                        val call = "${ReadabilityBridge.EXTRACT_SCRIPT}(true);"
                        webView.evaluateJavascript(call) { raw ->
                            val json = ReadabilityBridge.decodeEvaluateResult(raw)
                            if (json == null) {
                                finish(
                                    ExtractionResult.Failure(
                                        type = ExtractionErrorType.UNKNOWN,
                                        title = "Error ejecutando Readability.js",
                                        detail = "El script no devolvió respuesta válida en esta página."
                                    )
                                )
                            } else {
                                finish(ReadabilityBridge.parseExtractedJson(url, json))
                            }
                        }
                    }
                } else {
                    onStatus("Extrayendo DOM literal completo...")
                    val call = "${ReadabilityBridge.EXTRACT_SCRIPT}(false);"
                    webView.evaluateJavascript(call) { raw ->
                        val json = ReadabilityBridge.decodeEvaluateResult(raw)
                        if (json == null) {
                            finish(
                                ExtractionResult.Failure(
                                    type = ExtractionErrorType.UNKNOWN,
                                    title = "Error leyendo el DOM de la página",
                                    detail = "El WebView no devolvió contenido legible."
                                )
                            )
                        } else {
                            finish(ReadabilityBridge.parseExtractedJson(url, json))
                        }
                    }
                }
            }

            fun schedulePoll() {
                if (finished.get()) return
                mainHandler.postDelayed({
                    if (finished.get()) return@postDelayed
                    pollCount++
                    webView.evaluateJavascript(
                        "(function(){return JSON.stringify({r:document.readyState,l:(document.body?(document.body.innerText||'').trim().length:0)});})();"
                    ) { raw ->
                        if (finished.get()) return@evaluateJavascript
                        val decoded = ReadabilityBridge.decodeEvaluateResult(raw)
                        var ready = true
                        var length = 0
                        if (decoded != null) {
                            try {
                                val o = JSONObject(decoded)
                                ready = o.optString("r") == "complete"
                                length = o.optInt("l", 0)
                            } catch (_: Exception) {
                            }
                        }
                        if (ready && length > 120 && length == lastLength) {
                            stableHits++
                        } else {
                            stableHits = 0
                        }
                        lastLength = length
                        if ((stableHits >= 2 && ready) || pollCount >= 6) {
                            runExtraction()
                        } else {
                            onStatus("Esperando contenido dinámico ($length car.)...")
                            schedulePoll()
                        }
                    }
                }, 650L)
            }

            val timeoutRunnable = Runnable {
                if (!finished.get()) {
                    if (lastLength > 150) {
                        onStatus("Tiempo límite alcanzado; extrayendo texto ya cargado...")
                        runExtraction()
                    } else {
                        finish(
                            ExtractionResult.Failure(
                                type = ExtractionErrorType.TIMEOUT,
                                title = "Tiempo de espera agotado",
                                detail = "El sitio tardó más de $timeoutSeconds segundos en responder o completar su carga."
                            )
                        )
                    }
                }
            }

            cont.invokeOnCancellation {
                finished.set(true)
                if (Looper.myLooper() == Looper.getMainLooper()) cleanup()
                else mainHandler.post { cleanup() }
            }

            with(webView.settings) {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = false
                blockNetworkImage = true
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                userAgentString = userAgent.value
                setSupportZoom(false)
                builtInZoomControls = false
            }

            webView.webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    if (!finished.get() && newProgress in 10..95) {
                        onStatus("Cargando página ($newProgress%)...")
                    }
                }
            }

            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                    if (finished.get()) return
                    if (loadedUrl == null || loadedUrl == "about:blank") return
                    if (pollingStarted.compareAndSet(false, true)) {
                        onStatus("Estabilizando DOM renderizado...")
                        schedulePoll()
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?
                ) {
                    if (finished.get() || request?.isForMainFrame != true) return
                    val code = errorResponse?.statusCode ?: return
                    if (code >= 400) {
                        val (type, title, detail) = when (code) {
                            401, 403 -> Triple(
                                ExtractionErrorType.HTTP_BLOCKED,
                                "Acceso bloqueado (HTTP $code)",
                                "El sitio restringe el acceso público o bloquea lectores automatizados."
                            )
                            404, 410 -> Triple(
                                ExtractionErrorType.HTTP_NOT_FOUND,
                                "Página no encontrada (HTTP $code)",
                                "Verifica que el enlace exista y esté escrito correctamente."
                            )
                            429 -> Triple(
                                ExtractionErrorType.HTTP_BLOCKED,
                                "Demasiadas solicitudes (HTTP 429)",
                                "El servidor limitó temporalmente las peticiones desde tu conexión."
                            )
                            else -> Triple(
                                ExtractionErrorType.HTTP_ERROR,
                                "Error del servidor (HTTP $code)",
                                "El sitio devolvió un error HTTP al intentar cargar la página."
                            )
                        }
                        finish(ExtractionResult.Failure(type, title, detail, code))
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (finished.get() || request?.isForMainFrame != true) return
                    val desc = error?.description?.toString() ?: "Error de conexión"
                    finish(
                        ExtractionResult.Failure(
                            type = ExtractionErrorType.HTTP_ERROR,
                            title = "No se pudo cargar el enlace",
                            detail = desc
                        )
                    )
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?
                ) {
                    handler?.cancel()
                    if (!finished.get()) {
                        finish(
                            ExtractionResult.Failure(
                                type = ExtractionErrorType.SSL_ERROR,
                                title = "Certificado SSL no confiable",
                                detail = "Por seguridad no se abrió el sitio debido a un problema con su certificado HTTPS."
                            )
                        )
                    }
                }
            }

            onStatus("Conectando con ${UrlUtils.extractDomain(url)}...")
            mainHandler.postDelayed(timeoutRunnable, timeoutSeconds * 1000L)
            webView.loadUrl(url)
        }
    }
}
