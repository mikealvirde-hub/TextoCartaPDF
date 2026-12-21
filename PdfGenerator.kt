package com.mike.textocartapdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.text.LineBreaker
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object PdfGenerator {
    const val LETTER_WIDTH_PT = 612   // 8.5 in * 72 pt/in
    const val LETTER_HEIGHT_PT = 792  // 11.0 in * 72 pt/in

    private class FontSet(
        val regular: Typeface,
        val bold: Typeface,
        val italic: Typeface,
        val mono: Typeface
    )

    private fun loadFontSet(context: Context): FontSet {
        fun assetOrFallback(path: String, fallback: Typeface): Typeface = try {
            Typeface.createFromAsset(context.assets, path)
        } catch (_: Exception) {
            fallback
        }
        val regular = assetOrFallback("fonts/LiberationSans-Regular.ttf", Typeface.SANS_SERIF)
        val bold = assetOrFallback(
            "fonts/LiberationSans-Bold.ttf",
            Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        )
        val italic = assetOrFallback(
            "fonts/LiberationSans-Italic.ttf",
            Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        )
        return FontSet(regular, bold, italic, Typeface.MONOSPACE)
    }

    private fun makeLayout(
        text: CharSequence,
        paint: TextPaint,
        width: Int,
        justify: Boolean,
        align: Layout.Alignment,
        lineSpacingMult: Float
    ): StaticLayout {
        val safeWidth = width.coerceAtLeast(36)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(align)
            .setLineSpacing(0f, lineSpacingMult)
            .setIncludePad(false)
            .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .setJustificationMode(
                if (justify) LineBreaker.JUSTIFICATION_MODE_INTER_WORD
                else LineBreaker.JUSTIFICATION_MODE_NONE
            )
            .build()
    }

    data class GeneratedPdf(val file: File, val pageCount: Int)

    suspend fun generateToCache(
        context: Context,
        article: ExtractedArticle,
        options: PdfOptions
    ): GeneratedPdf = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        val file = File(dir, UrlUtils.sanitizeFileName(article.title))
        val totalPages = renderDocument(context, article, options, targetFile = null)
        renderDocument(context, article, options, targetFile = file, knownTotalPages = totalPages)
        GeneratedPdf(file, totalPages)
    }

    suspend fun copyFileToUri(context: Context, source: File, destUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    source.inputStream().use { input -> input.copyTo(out) }
                } != null
            } catch (_: Exception) {
                false
            }
        }

    private fun renderDocument(
        context: Context,
        article: ExtractedArticle,
        options: PdfOptions,
        targetFile: File?,
        knownTotalPages: Int = 1
    ): Int {
        val fonts = loadFontSet(context)
        val marginX = options.margin.points
        val marginTop = options.margin.points
        val marginBottom = if (options.showPageNumbers || options.showSourceFooter) {
            options.margin.points.coerceAtLeast(48f)
        } else {
            options.margin.points
        }
        val contentWidth = LETTER_WIDTH_PT - marginX * 2f
        val maxY = LETTER_HEIGHT_PT - marginBottom

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.bold
            textSize = if (options.title14Pt) 14f else 12f
            color = Color.BLACK
        }
        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.bold
            textSize = 12f
            color = Color.BLACK
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.regular
            textSize = 12f
            color = Color.BLACK
        }
        val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.italic
            textSize = 12f
            color = Color.rgb(30, 41, 59)
        }
        val prePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.mono
            textSize = 10f
            color = Color.rgb(15, 23, 42)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.regular
            textSize = 9f
            color = Color.rgb(100, 116, 139)
        }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(13, 148, 136)
            style = Paint.Style.FILL
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(203, 213, 225)
            strokeWidth = 0.75f
        }

        val pdf = if (targetFile != null) PdfDocument() else null
        var currentPage: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var pageNumber = 0
        var y = marginTop

        fun drawFooter(c: Canvas, num: Int) {
            val footerY = LETTER_HEIGHT_PT - (marginBottom * 0.48f).coerceAtLeast(20f)
            if (options.showPageNumbers) {
                val label = "Página $num de $knownTotalPages"
                val w = footerPaint.measureText(label)
                c.drawText(label, LETTER_WIDTH_PT - marginX - w, footerY, footerPaint)
            }
            if (options.showSourceFooter) {
                val src = article.domain.take(45)
                c.drawText(src, marginX, footerY, footerPaint)
            }
        }

        fun closePage() {
            val page = currentPage
            if (pdf != null && page != null) {
                canvas?.let { drawFooter(it, pageNumber) }
                pdf.finishPage(page)
                currentPage = null
                canvas = null
            }
        }

        fun newPage() {
            closePage()
            pageNumber += 1
            if (pdf != null) {
                val info = PdfDocument.PageInfo.Builder(
                    LETTER_WIDTH_PT, LETTER_HEIGHT_PT, pageNumber
                ).create()
                val started = pdf.startPage(info)
                currentPage = started
                val pageCanvas = started.canvas
                pageCanvas.drawColor(Color.WHITE)
                canvas = pageCanvas
            }
            y = marginTop
        }

        fun drawLayoutFlow(
            layout: StaticLayout,
            x: Float,
            spaceAfter: Float,
            markerText: String? = null,
            drawQuoteBar: Boolean = false
        ) {
            var startLine = 0
            val totalLines = layout.lineCount
            var isFirstChunk = true
            while (startLine < totalLines) {
                val sliceTop = layout.getLineTop(startLine).toFloat()
                val remaining = maxY - y
                val firstLineH = layout.getLineBottom(startLine).toFloat() - sliceTop
                if (firstLineH > remaining && y > marginTop + 1f) {
                    newPage()
                    continue
                }
                var endLine = startLine
                while (endLine < totalLines) {
                    val h = layout.getLineBottom(endLine).toFloat() - sliceTop
                    if (h <= remaining || endLine == startLine) {
                        endLine++
                    } else {
                        break
                    }
                }

                val sliceBottom = layout.getLineBottom(endLine - 1).toFloat()
                val sliceHeight = sliceBottom - sliceTop

                canvas?.let { c ->
                    if (isFirstChunk && !markerText.isNullOrEmpty()) {
                        val baseline = y + (layout.getLineBaseline(startLine) - sliceTop)
                        c.drawText(markerText, x - 16f, baseline, bodyPaint)
                    }
                    if (drawQuoteBar) {
                        c.drawRect(x - 10f, y, x - 7.5f, y + sliceHeight, barPaint)
                    }
                    c.save()
                    c.translate(x, y - sliceTop)
                    c.clipRect(-2f, sliceTop - 1f, layout.width + 2f, sliceBottom + 1f)
                    layout.draw(c)
                    c.restore()
                }

                y += sliceHeight
                startLine = endLine
                isFirstChunk = false
                if (startLine < totalLines) {
                    newPage()
                }
            }
            y += spaceAfter
        }

        newPage()

        val titleLayout = makeLayout(
            article.title,
            titlePaint,
            contentWidth.toInt(),
            justify = false,
            align = if (options.centerTitle) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL,
            lineSpacingMult = 1.2f
        )
        drawLayoutFlow(titleLayout, marginX, spaceAfter = 6f)

        canvas?.drawLine(marginX, y, marginX + contentWidth, y, dividerPaint)
        y += 14f

        val blocks = article.blocks
        for (i in blocks.indices) {
            val block = blocks[i]
            when (block.type) {
                BlockType.HEADING -> {
                    val hLayout = makeLayout(
                        block.text,
                        headingPaint,
                        contentWidth.toInt(),
                        justify = false,
                        align = Layout.Alignment.ALIGN_NORMAL,
                        lineSpacingMult = options.lineSpacing.multiplier
                    )
                    val needed = hLayout.height + 34f
                    if (y > marginTop + 1f && y + needed > maxY) {
                        newPage()
                    } else if (i > 0) {
                        y += 6f
                    }
                    drawLayoutFlow(hLayout, marginX, spaceAfter = 5f)
                }

                BlockType.PARAGRAPH -> {
                    val pLayout = makeLayout(
                        block.text,
                        bodyPaint,
                        contentWidth.toInt(),
                        justify = true,
                        align = Layout.Alignment.ALIGN_NORMAL,
                        lineSpacingMult = options.lineSpacing.multiplier
                    )
                    drawLayoutFlow(pLayout, marginX, spaceAfter = 8f)
                }

                BlockType.LIST_ITEM -> {
                    val indent = 18f + (block.level.coerceAtMost(3) * 14f)
                    val w = (contentWidth - indent).toInt()
                    val liLayout = makeLayout(
                        block.text,
                        bodyPaint,
                        w,
                        justify = true,
                        align = Layout.Alignment.ALIGN_NORMAL,
                        lineSpacingMult = options.lineSpacing.multiplier
                    )
                    drawLayoutFlow(
                        liLayout,
                        marginX + indent,
                        spaceAfter = 5f,
                        markerText = block.marker.ifBlank { "•" }
                    )
                }

                BlockType.QUOTE -> {
                    val indent = 16f
                    val qLayout = makeLayout(
                        block.text,
                        quotePaint,
                        (contentWidth - indent).toInt(),
                        justify = true,
                        align = Layout.Alignment.ALIGN_NORMAL,
                        lineSpacingMult = options.lineSpacing.multiplier
                    )
                    drawLayoutFlow(qLayout, marginX + indent, spaceAfter = 8f, drawQuoteBar = true)
                }

                BlockType.PRE -> {
                    val preLayout = makeLayout(
                        block.text,
                        prePaint,
                        contentWidth.toInt(),
                        justify = false,
                        align = Layout.Alignment.ALIGN_NORMAL,
                        lineSpacingMult = 1.15f
                    )
                    drawLayoutFlow(preLayout, marginX, spaceAfter = 8f)
                }

                BlockType.TABLE_ROW -> {
                    val rLayout = makeLayout(
                        block.text,
                        bodyPaint,
                        contentWidth.toInt(),
                        justify = false,
                        align = Layout.Alignment.ALIGN_NORMAL,
                        lineSpacingMult = 1.2f
                    )
                    drawLayoutFlow(rLayout, marginX, spaceAfter = 4f)
                }
            }
        }

        closePage()

        if (pdf != null && targetFile != null) {
            try {
                FileOutputStream(targetFile).use { fos ->
                    pdf.writeTo(fos)
                }
            } finally {
                pdf.close()
            }
        }

        return pageNumber.coerceAtLeast(1)
    }
}
