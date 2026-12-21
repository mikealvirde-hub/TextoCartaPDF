package com.mike.textocartapdf

enum class BlockType { HEADING, PARAGRAPH, LIST_ITEM, QUOTE, PRE, TABLE_ROW }

data class DocumentBlock(
    val type: BlockType,
    val text: String,
    val level: Int = 0,
    val marker: String = ""
)

data class ExtractedArticle(
    val id: String,
    val url: String,
    val finalUrl: String,
    val domain: String,
    val title: String,
    val byline: String,
    val siteName: String,
    val engineUsed: String,
    val extractedAtMillis: Long,
    val blocks: List<DocumentBlock>
) {
    val wordCount: Int
        get() = (listOf(title) + blocks.map { it.text })
            .sumOf { s -> s.trim().split(Regex("\\s+")).count { it.isNotEmpty() } }

    fun toPlainText(): String = buildString {
        appendLine(title.trim())
        appendLine()
        blocks.forEach { block ->
            when (block.type) {
                BlockType.HEADING -> {
                    appendLine()
                    appendLine(block.text)
                }
                BlockType.LIST_ITEM -> appendLine("${block.marker.ifBlank { "•" }} ${block.text}")
                BlockType.QUOTE -> appendLine("«${block.text}»")
                BlockType.PRE -> {
                    appendLine(block.text)
                    appendLine()
                }
                BlockType.TABLE_ROW -> appendLine(block.text)
                BlockType.PARAGRAPH -> {
                    appendLine(block.text)
                    appendLine()
                }
            }
        }
    }.trim()
}

enum class EngineStrategy(val label: String) {
    AUTO("Auto (JS + HTML)"),
    WEBVIEW_ONLY("WebView JS"),
    HTTP_FAST("HTML Rápido")
}

enum class ExtractionMode(val label: String) {
    READABILITY("Readability.js"),
    DOM_LITERAL("DOM Literal")
}

enum class MarginPreset(val label: String, val points: Float) {
    STANDARD("2.54 cm", 72f),
    NORMAL("2.0 cm", 56.7f),
    COMPACT("1.5 cm", 42.5f)
}

enum class LineSpacingPreset(val label: String, val multiplier: Float) {
    TIGHT("1.15", 1.15f),
    MEDIUM("1.3", 1.3f),
    ACADEMIC("1.5", 1.5f)
}

enum class UserAgentPreset(val label: String, val value: String) {
    MOBILE(
        "Móvil",
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    ),
    DESKTOP(
        "Escritorio",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    )
}

data class PdfOptions(
    val margin: MarginPreset = MarginPreset.NORMAL,
    val lineSpacing: LineSpacingPreset = LineSpacingPreset.MEDIUM,
    val showPageNumbers: Boolean = true,
    val showSourceFooter: Boolean = false,
    val centerTitle: Boolean = false,
    val title14Pt: Boolean = false
)

enum class ExtractionErrorType {
    INVALID_URL,
    NO_NETWORK,
    HTTP_BLOCKED,
    HTTP_NOT_FOUND,
    HTTP_ERROR,
    CAPTCHA_OR_BOT_CHECK,
    PAYWALL_OR_EMPTY,
    SSL_ERROR,
    DIRECT_PDF,
    TIMEOUT,
    UNSUPPORTED_CONTENT,
    UNKNOWN
}

sealed interface ExtractionResult {
    data class Success(val article: ExtractedArticle) : ExtractionResult
    data class Failure(
        val type: ExtractionErrorType,
        val title: String,
        val detail: String,
        val httpCode: Int? = null
    ) : ExtractionResult
}

data class HistoryEntry(
    val id: String,
    val url: String,
    val domain: String,
    val title: String,
    val engineUsed: String,
    val wordCount: Int,
    val pageCount: Int,
    val extractedAtMillis: Long
)

enum class MainTab(val label: String) {
    EXTRACT("Extraer"),
    TEXT("Texto"),
    PDF("Hoja Carta"),
    HISTORY("Historial")
}
