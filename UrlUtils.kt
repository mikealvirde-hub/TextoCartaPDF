package com.mike.textocartapdf

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.URI
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object UrlUtils {
    private val URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    fun extractFirstUrl(sharedText: String): String? =
        URL_REGEX.find(sharedText)?.value?.trimEnd('.', ',', ';', ')', ']')

    fun normalizeAndValidate(raw: String): String? {
        var trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.contains("://")) {
            trimmed = "https://$trimmed"
        }
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
            if (scheme != "http" && scheme != "https") return null
            if (uri.host.isNullOrBlank()) return null
            uri.toASCIIString()
        } catch (_: Exception) {
            null
        }
    }

    fun extractDomain(url: String): String = try {
        URI(url).host?.removePrefix("www.") ?: url
    } catch (_: Exception) {
        url
    }

    fun looksLikePdfUrl(url: String): Boolean {
        val path = try {
            URI(url).path?.lowercase(Locale.ROOT).orEmpty()
        } catch (_: Exception) {
            url.lowercase(Locale.ROOT)
        }
        return path.endsWith(".pdf")
    }

    fun sanitizeFileName(title: String): String {
        val normalized = Normalizer.normalize(title, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_', '.')
            .take(64)
        return (if (normalized.isBlank()) "documento_carta" else normalized) + ".pdf"
    }

    fun hasActiveNetwork(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun detectAntiBotOrCaptcha(title: String, bodySample: String): Boolean {
        val combined = "$title ${bodySample.take(2500)}".lowercase(Locale.ROOT)
        val markers = listOf(
            "just a moment...",
            "checking your browser before accessing",
            "attention required! | cloudflare",
            "cf-browser-verification",
            "enable javascript and cookies to continue",
            "verify you are human",
            "are you a robot",
            "unusual traffic from your computer network",
            "access denied",
            "pardon our interruption",
            "ddos protection by cloudflare"
        )
        return markers.any { combined.contains(it) } && bodySample.length < 4000
    }

    fun formatDate(millis: Long): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-MX"))
        return sdf.format(Date(millis))
    }

    fun cleanWhitespaceKeepNewlines(input: String): String =
        input.replace("\r\n", "\n")
            .replace("\r", "\n")
            .split("\n")
            .joinToString("\n") { line -> line.replace(Regex("[ \\t\\u00A0]+"), " ").trim() }
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
}
