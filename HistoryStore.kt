package com.mike.textocartapdf

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class HistoryStore(context: Context) {
    private val indexFile = File(context.filesDir, "history.json")
    private val articlesDir = File(context.filesDir, "articles").apply { mkdirs() }
    private val maxItems = 40

    fun loadAll(): List<HistoryEntry> {
        return try {
            if (!indexFile.exists()) return emptyList()
            val arr = JSONArray(indexFile.readText(Charsets.UTF_8))
            val out = mutableListOf<HistoryEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    HistoryEntry(
                        id = o.optString("id"),
                        url = o.optString("url"),
                        domain = o.optString("domain"),
                        title = o.optString("title"),
                        engineUsed = o.optString("engineUsed"),
                        wordCount = o.optInt("wordCount"),
                        pageCount = o.optInt("pageCount"),
                        extractedAtMillis = o.optLong("extractedAtMillis")
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(article: ExtractedArticle, pageCount: Int): List<HistoryEntry> {
        val current = loadAll().filterNot { it.id == article.id }.toMutableList()
        current.add(
            0,
            HistoryEntry(
                id = article.id,
                url = article.finalUrl,
                domain = article.domain,
                title = article.title,
                engineUsed = article.engineUsed,
                wordCount = article.wordCount,
                pageCount = pageCount,
                extractedAtMillis = article.extractedAtMillis
            )
        )
        while (current.size > maxItems) {
            val removed = current.removeAt(current.lastIndex)
            File(articlesDir, "${removed.id}.json").delete()
        }
        writeArticleFile(article)
        writeIndex(current)
        return current
    }

    fun loadArticle(id: String): ExtractedArticle? {
        return try {
            val f = File(articlesDir, "$id.json")
            if (!f.exists()) return null
            val o = JSONObject(f.readText(Charsets.UTF_8))
            val arr = o.optJSONArray("blocks") ?: JSONArray()
            val blocks = mutableListOf<DocumentBlock>()
            for (i in 0 until arr.length()) {
                val b = arr.optJSONObject(i) ?: continue
                blocks.add(
                    DocumentBlock(
                        type = BlockType.valueOf(b.optString("type", BlockType.PARAGRAPH.name)),
                        text = b.optString("text"),
                        level = b.optInt("level", 0),
                        marker = b.optString("marker", "")
                    )
                )
            }
            ExtractedArticle(
                id = o.getString("id"),
                url = o.optString("url"),
                finalUrl = o.optString("finalUrl"),
                domain = o.optString("domain"),
                title = o.optString("title"),
                byline = o.optString("byline"),
                siteName = o.optString("siteName"),
                engineUsed = o.optString("engineUsed"),
                extractedAtMillis = o.optLong("extractedAtMillis"),
                blocks = blocks
            )
        } catch (_: Exception) {
            null
        }
    }

    fun delete(id: String): List<HistoryEntry> {
        File(articlesDir, "$id.json").delete()
        val updated = loadAll().filterNot { it.id == id }
        writeIndex(updated)
        return updated
    }

    fun clearAll() {
        articlesDir.listFiles()?.forEach { it.delete() }
        indexFile.delete()
    }

    private fun writeArticleFile(article: ExtractedArticle) {
        val arr = JSONArray()
        article.blocks.forEach { b ->
            arr.put(
                JSONObject()
                    .put("type", b.type.name)
                    .put("text", b.text)
                    .put("level", b.level)
                    .put("marker", b.marker)
            )
        }
        val obj = JSONObject()
            .put("id", article.id)
            .put("url", article.url)
            .put("finalUrl", article.finalUrl)
            .put("domain", article.domain)
            .put("title", article.title)
            .put("byline", article.byline)
            .put("siteName", article.siteName)
            .put("engineUsed", article.engineUsed)
            .put("extractedAtMillis", article.extractedAtMillis)
            .put("blocks", arr)
        File(articlesDir, "${article.id}.json").writeText(obj.toString(), Charsets.UTF_8)
    }

    private fun writeIndex(entries: List<HistoryEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("url", e.url)
                    .put("domain", e.domain)
                    .put("title", e.title)
                    .put("engineUsed", e.engineUsed)
                    .put("wordCount", e.wordCount)
                    .put("pageCount", e.pageCount)
                    .put("extractedAtMillis", e.extractedAtMillis)
            )
        }
        indexFile.writeText(arr.toString(), Charsets.UTF_8)
    }
}
