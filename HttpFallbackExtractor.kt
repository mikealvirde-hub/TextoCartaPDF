package com.mike.textocartapdf

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

object HttpFallbackExtractor {

    private const val MAX_BYTES = 8 * 1024 * 1024 // 8 MB safety cap

    private val baseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val SKIP_TAGS = setOf(
        "script", "style", "noscript", "svg", "template", "iframe",
        "object", "embed", "canvas", "audio", "video", "source",
        "nav", "footer", "aside", "form", "button", "input",
        "select", "textarea", "dialog"
    )

    private val INLINE_TAGS = setOf(
        "span", "a", "strong", "b", "em", "i", "u", "mark", "code",
        "small", "sub", "sup", "abbr", "time", "cite", "q", "kbd",
        "s", "del", "ins", "font", "label"
    )

    private val BLOCK_TAGS = setOf(
        "p", "div", "section", "article", "main", "ul", "ol", "li",
        "blockquote", "pre", "table", "tr", "h1", "h2", "h3", "h4", "h5", "h6"
    )

    suspend fun extract(
        url: String,
        userAgent: UserAgentPreset,
        timeoutSeconds: Int,
        onStatus: (String) -> Unit
    ): ExtractionResult = withContext(Dispatchers.IO) {
        onStatus("Descargando HTML directo con OkHttp...")
        val client = baseClient.newBuilder()
            .connectTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds.toLong(), TimeUnit.SECONDS)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent.value)
            .header("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.5")
            .header("Accept-Language", "es-MX,es;q=0.9,en;q=0.8")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                val code = response.code
                if (!response.isSuccessful) {
                    val (type, title, detail) = when (code) {
                        401, 403 -> Triple(
                            ExtractionErrorType.HTTP_BLOCKED,
                            "Acceso bloqueado (HTTP $code)",
                            "El servidor denegó la lectura pública de este sitio."
                        )
                        404, 410 -> Triple(
                            ExtractionErrorType.HTTP_NOT_FOUND,
                            "Página no encontrada (HTTP $code)",
                            "El enlace devolvió un error de página inexistente."
                        )
                        429 -> Triple(
                            ExtractionErrorType.HTTP_BLOCKED,
                            "Límite de peticiones (HTTP 429)",
                            "El servidor bloqueó temporalmente por exceso de solicitudes."
                        )
                        else -> Triple(
                            ExtractionErrorType.HTTP_ERROR,
                            "Error HTTP $code",
                            "No fue posible descargar el documento desde el servidor."
                        )
                    }
                    return@withContext ExtractionResult.Failure(type, title, detail, code)
                }

                val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                if (contentType.contains("application/pdf")) {
                    return@withContext ExtractionResult.Failure(
                        type = ExtractionErrorType.DIRECT_PDF,
                        title = "El enlace apunta a un PDF directo",
                        detail = "Abre o descarga ese PDF directamente desde tu navegador."
                    )
                }

                val body = response.body ?: return@withContext ExtractionResult.Failure(
                    type = ExtractionErrorType.PAYWALL_OR_EMPTY,
                    title = "Respuesta vacía",
                    detail = "El servidor no devolvió contenido."
                )

                val bytes = body.byteStream().use { stream ->
                    val buffer = ByteArray(16 * 1024)
                    val out = ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > MAX_BYTES) break
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray()
                }

                if (contentType.startsWith("text/plain")) {
                    val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
                    val plain = String(bytes, charset)
                    val paras = plain.split(Regex("\\r?\\n\\s*\\r?\\n"))
                        .map { UrlUtils.cleanWhitespaceKeepNewlines(it) }
                        .filter { it.isNotBlank() }
                        .map { DocumentBlock(BlockType.PARAGRAPH, it) }
                    if (paras.isEmpty()) {
                        return@withContext ExtractionResult.Failure(
                            ExtractionErrorType.PAYWALL_OR_EMPTY,
                            "Archivo de texto vacío",
                            "No se encontró contenido legible."
                        )
                    }
                    return@withContext ExtractionResult.Success(
                        ExtractedArticle(
                            id = UUID.randomUUID().toString(),
                            url = url,
                            finalUrl = finalUrl,
                            domain = UrlUtils.extractDomain(finalUrl),
                            title = paras.first().text.take(90),
                            byline = "",
                            siteName = UrlUtils.extractDomain(finalUrl),
                            engineUsed = "OkHttp Texto Plano",
                            extractedAtMillis = System.currentTimeMillis(),
                            blocks = paras
                        )
                    )
                }

                if (contentType.isNotEmpty() &&
                    !contentType.contains("html") &&
                    !contentType.contains("xml")
                ) {
                    return@withContext ExtractionResult.Failure(
                        type = ExtractionErrorType.UNSUPPORTED_CONTENT,
                        title = "Tipo de archivo no compatible",
                        detail = "El enlace devolvió '$contentType' en lugar de una página web."
                    )
                }

                onStatus("Analizando estructura HTML con Jsoup...")
                val charsetName = body.contentType()?.charset()?.name()
                val doc = Jsoup.parse(ByteArrayInputStream(bytes), charsetName, finalUrl)
                val bodyTextSample = doc.body()?.text()?.take(4500).orEmpty()
                val docTitle = doc.title().trim()

                if (UrlUtils.detectAntiBotOrCaptcha(docTitle, bodyTextSample)) {
                    return@withContext ExtractionResult.Failure(
                        type = ExtractionErrorType.CAPTCHA_OR_BOT_CHECK,
                        title = "Sitio protegido por verificación anti-bots",
                        detail = "Se detectó un filtro Cloudflare/CAPTCHA. Prueba cambiar a 'WebView JS' o 'Escritorio'."
                    )
                }

                val h1Text = doc.selectFirst("h1")?.text()?.trim().orEmpty()
                val title = h1Text.ifBlank { docTitle }.ifBlank { UrlUtils.extractDomain(finalUrl) }
                val root: Element? = doc.selectFirst("article")
                    ?: doc.selectFirst("main")
                    ?: doc.selectFirst("[role=main]")
                    ?: doc.body()

                val blocks = mutableListOf<DocumentBlock>()
                if (root != null) {
                    walkContainer(root, blocks, ArrayDeque())
                }
                if (blocks.isNotEmpty() &&
                    blocks.first().type == BlockType.HEADING &&
                    blocks.first().text.equals(title, ignoreCase = true)
                ) {
                    blocks.removeAt(0)
                }

                if (blocks.isEmpty()) {
                    return@withContext ExtractionResult.Failure(
                        type = ExtractionErrorType.PAYWALL_OR_EMPTY,
                        title = "Sin texto legible en HTML estático",
                        detail = "Es posible que la página cargue con JavaScript o requiera inicio de sesión."
                    )
                }

                val siteName = doc.selectFirst("meta[property=og:site_name]")?.attr("content")?.trim()
                    ?.ifBlank { UrlUtils.extractDomain(finalUrl) }
                    ?: UrlUtils.extractDomain(finalUrl)
                val byline = doc.selectFirst("meta[name=author]")?.attr("content")?.trim().orEmpty()

                ExtractionResult.Success(
                    ExtractedArticle(
                        id = UUID.randomUUID().toString(),
                        url = url,
                        finalUrl = finalUrl,
                        domain = UrlUtils.extractDomain(finalUrl),
                        title = title,
                        byline = byline,
                        siteName = siteName,
                        engineUsed = "OkHttp + Jsoup (HTML literal)",
                        extractedAtMillis = System.currentTimeMillis(),
                        blocks = blocks
                    )
                )
            }
        } catch (e: SSLException) {
            ExtractionResult.Failure(
                type = ExtractionErrorType.SSL_ERROR,
                title = "Error de certificado SSL",
                detail = e.message ?: "No se pudo establecer una conexión HTTPS segura."
            )
        } catch (e: SocketTimeoutException) {
            ExtractionResult.Failure(
                type = ExtractionErrorType.TIMEOUT,
                title = "Tiempo de espera agotado",
                detail = "El servidor tardó más de $timeoutSeconds segundos en responder."
            )
        } catch (e: Exception) {
            ExtractionResult.Failure(
                type = ExtractionErrorType.HTTP_ERROR,
                title = "Error de conexión",
                detail = e.message ?: "No fue posible acceder al enlace."
            )
        }
    }

    private fun cleanInline(node: Node): String = when (node) {
        is TextNode -> node.wholeText
        is Element -> {
            val tag = node.tagName().lowercase()
            if (tag in SKIP_TAGS) ""
            else if (tag == "br") "\n"
            else node.childNodes().joinToString("") { cleanInline(it) }
        }
        else -> ""
    }

    private fun hasBlockChild(el: Element): Boolean =
        el.children().any { it.tagName().lowercase() in BLOCK_TAGS }

    private data class ListState(val ordered: Boolean, var count: Int = 0)

    private fun walkContainer(
        container: Element,
        blocks: MutableList<DocumentBlock>,
        listStack: ArrayDeque<ListState>
    ) {
        val loose = StringBuilder()
        fun flushLoose() {
            val t = UrlUtils.cleanWhitespaceKeepNewlines(loose.toString())
            if (t.isNotEmpty()) blocks.add(DocumentBlock(BlockType.PARAGRAPH, t))
            loose.clear()
        }

        for (child in container.childNodes()) {
            if (child is TextNode) {
                loose.append(child.wholeText)
                continue
            }
            if (child !is Element) continue
            val tag = child.tagName().lowercase()
            if (tag in SKIP_TAGS) continue
            if (tag in INLINE_TAGS) {
                loose.append(cleanInline(child))
                continue
            }
            if (tag == "br") {
                loose.append("\n")
                continue
            }
            flushLoose()
            when {
                tag.length == 2 && tag[0] == 'h' && tag[1] in '1'..'6' -> {
                    val ht = UrlUtils.cleanWhitespaceKeepNewlines(cleanInline(child))
                    if (ht.isNotEmpty()) {
                        blocks.add(DocumentBlock(BlockType.HEADING, ht, level = tag[1] - '0'))
                    }
                }
                tag == "p" -> {
                    if (hasBlockChild(child)) {
                        walkContainer(child, blocks, listStack)
                    } else {
                        val pt = UrlUtils.cleanWhitespaceKeepNewlines(cleanInline(child))
                        if (pt.isNotEmpty()) blocks.add(DocumentBlock(BlockType.PARAGRAPH, pt))
                    }
                }
                tag == "pre" -> {
                    val pre = child.wholeText().replace("\r\n", "\n").replace("\r", "\n").trim('\n')
                    if (pre.isNotBlank()) blocks.add(DocumentBlock(BlockType.PRE, pre))
                }
                tag == "blockquote" -> {
                    if (hasBlockChild(child)) {
                        val sub = mutableListOf<DocumentBlock>()
                        walkContainer(child, sub, listStack)
                        sub.forEach { blocks.add(DocumentBlock(BlockType.QUOTE, it.text)) }
                    } else {
                        val qt = UrlUtils.cleanWhitespaceKeepNewlines(cleanInline(child))
                        if (qt.isNotEmpty()) blocks.add(DocumentBlock(BlockType.QUOTE, qt))
                    }
                }
                tag == "ul" || tag == "ol" -> {
                    listStack.addLast(ListState(ordered = tag == "ol"))
                    walkContainer(child, blocks, listStack)
                    listStack.removeLast()
                }
                tag == "li" -> {
                    val st = listStack.lastOrNull() ?: ListState(ordered = false)
                    st.count += 1
                    val marker = if (st.ordered) "${st.count}." else "•"
                    val itemText = StringBuilder()
                    val nested = mutableListOf<Element>()
                    for (cn in child.childNodes()) {
                        if (cn is Element && (cn.tagName().equals("ul", true) || cn.tagName().equals("ol", true))) {
                            nested.add(cn)
                        } else {
                            itemText.append(cleanInline(cn))
                        }
                    }
                    val lit = UrlUtils.cleanWhitespaceKeepNewlines(itemText.toString())
                    if (lit.isNotEmpty()) {
                        blocks.add(
                            DocumentBlock(
                                type = BlockType.LIST_ITEM,
                                text = lit,
                                level = (listStack.size - 1).coerceAtLeast(0),
                                marker = marker
                            )
                        )
                    }
                    nested.forEach { walkContainer(it, blocks, listStack) }
                }
                tag == "tr" -> {
                    val cells = child.children()
                        .filter { it.tagName().equals("td", true) || it.tagName().equals("th", true) }
                        .map { UrlUtils.cleanWhitespaceKeepNewlines(cleanInline(it)) }
                        .filter { it.isNotEmpty() }
                    if (cells.isNotEmpty()) {
                        blocks.add(DocumentBlock(BlockType.TABLE_ROW, cells.joinToString(" | ")))
                    }
                }
                else -> walkContainer(child, blocks, listStack)
            }
        }
        flushLoose()
    }
}
