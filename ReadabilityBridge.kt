package com.mike.textocartapdf

import android.content.Context
import org.json.JSONObject
import org.json.JSONTokener
import java.util.UUID

object ReadabilityBridge {

    fun loadReadabilityAsset(context: Context): String? = try {
        context.assets.open("Readability.js").bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (_: Exception) {
        null
    }

    fun buildInjectionWrapper(readabilitySource: String): String = buildString {
        append("(function(){")
        append("if(typeof window.Readability==='function'){return 'OK';}")
        append("var module=undefined;var exports=undefined;var define=undefined;")
        append("try{\n")
        append(readabilitySource)
        append("\n;if(typeof Readability==='function'){window.Readability=Readability;return 'OK';}")
        append("return 'MISSING';")
        append("}catch(e){return 'ERR:'+String(e&&e.message?e.message:e);}")
        append("})();")
    }

    val EXTRACT_SCRIPT: String = """
(function(useReadability) {
  function isSkippedTag(tag) {
    return /^(SCRIPT|STYLE|NOSCRIPT|SVG|TEMPLATE|IFRAME|OBJECT|EMBED|CANVAS|AUDIO|VIDEO|SOURCE|NAV|FOOTER|ASIDE|FORM|BUTTON|INPUT|SELECT|TEXTAREA|DIALOG)$/i.test(tag);
  }
  function cleanInline(node) {
    if (!node) return '';
    if (node.nodeType === 3) return node.nodeValue || '';
    if (node.nodeType !== 1) return '';
    if (isSkippedTag(node.tagName)) return '';
    if (node.tagName === 'BR') return '\n';
    var out = '';
    for (var i = 0; i < node.childNodes.length; i++) {
      out += cleanInline(node.childNodes[i]);
    }
    return out;
  }
  function normalizeText(s, preservePre) {
    if (!s) return '';
    if (preservePre) return s.replace(/\r\n/g, '\n').replace(/\r/g, '\n').replace(/^\n+|\n+$/g, '');
    return s.replace(/\r\n/g, '\n').replace(/\r/g, '\n')
      .split('\n')
      .map(function(l) { return l.replace(/[ \t\u00A0]+/g, ' ').trim(); })
      .join('\n')
      .replace(/\n{3,}/g, '\n\n')
      .trim();
  }
  function hasBlockChild(el) {
    for (var i = 0; i < el.children.length; i++) {
      var t = el.children[i].tagName;
      if (/^(P|DIV|SECTION|ARTICLE|MAIN|H[1-6]|UL|OL|LI|BLOCKQUOTE|PRE|TABLE|TR)$/i.test(t)) return true;
    }
    return false;
  }
  function walkContainer(container, blocks, listStack) {
    var loose = '';
    function flushLoose() {
      var t = normalizeText(loose, false);
      if (t.length > 0) blocks.push({ type: 'p', text: t, level: 0, marker: '' });
      loose = '';
    }
    for (var i = 0; i < container.childNodes.length; i++) {
      var child = container.childNodes[i];
      if (child.nodeType === 3) {
        loose += child.nodeValue || '';
        continue;
      }
      if (child.nodeType !== 1) continue;
      var tag = child.tagName.toUpperCase();
      if (isSkippedTag(tag)) continue;
      if (/^(SPAN|A|STRONG|B|EM|I|U|MARK|CODE|SMALL|SUB|SUP|ABBR|TIME|CITE|Q|KBD|S|DEL|INS|FONT|LABEL)$/i.test(tag)) {
        loose += cleanInline(child);
        continue;
      }
      if (tag === 'BR') { loose += '\n'; continue; }
      flushLoose();
      if (/^H[1-6]$/.test(tag)) {
        var ht = normalizeText(cleanInline(child), false);
        if (ht) blocks.push({ type: 'h', text: ht, level: parseInt(tag.charAt(1), 10), marker: '' });
      } else if (tag === 'P') {
        if (hasBlockChild(child)) {
          walkContainer(child, blocks, listStack);
        } else {
          var pt = normalizeText(cleanInline(child), false);
          if (pt) blocks.push({ type: 'p', text: pt, level: 0, marker: '' });
        }
      } else if (tag === 'PRE') {
        var pre = normalizeText(child.textContent || '', true);
        if (pre) blocks.push({ type: 'pre', text: pre, level: 0, marker: '' });
      } else if (tag === 'BLOCKQUOTE') {
        if (hasBlockChild(child)) {
          var qBlocks = [];
          walkContainer(child, qBlocks, listStack);
          for (var qi = 0; qi < qBlocks.length; qi++) {
            blocks.push({ type: 'quote', text: qBlocks[qi].text, level: 0, marker: '' });
          }
        } else {
          var qt = normalizeText(cleanInline(child), false);
          if (qt) blocks.push({ type: 'quote', text: qt, level: 0, marker: '' });
        }
      } else if (tag === 'UL' || tag === 'OL') {
        listStack.push({ ordered: tag === 'OL', count: 0 });
        walkContainer(child, blocks, listStack);
        listStack.pop();
      } else if (tag === 'LI') {
        var st = listStack.length > 0 ? listStack[listStack.length - 1] : { ordered: false, count: 0 };
        st.count += 1;
        var marker = st.ordered ? (st.count + '.') : '•';
        var itemText = '';
        var nestedLists = [];
        for (var j = 0; j < child.childNodes.length; j++) {
          var cn = child.childNodes[j];
          if (cn.nodeType === 1 && (cn.tagName === 'UL' || cn.tagName === 'OL')) {
            nestedLists.push(cn);
          } else {
            itemText += cleanInline(cn);
          }
        }
        var lit = normalizeText(itemText, false);
        if (lit) blocks.push({ type: 'li', text: lit, level: Math.max(0, listStack.length - 1), marker: marker });
        for (var nli = 0; nli < nestedLists.length; nli++) {
          walkContainer(nestedLists[nli], blocks, listStack);
        }
      } else if (tag === 'TR') {
        var cells = [];
        for (var c = 0; c < child.children.length; c++) {
          var cell = child.children[c];
          if (cell.tagName === 'TD' || cell.tagName === 'TH') {
            var ct = normalizeText(cleanInline(cell), false);
            if (ct) cells.push(ct);
          }
        }
        if (cells.length > 0) {
          blocks.push({ type: 'row', text: cells.join(' | '), level: 0, marker: '' });
        }
      } else {
        walkContainer(child, blocks, listStack);
      }
    }
    flushLoose();
  }
  function dedupeTitle(title, blocks) {
    var normTitle = normalizeText(title, false).toLowerCase();
    if (blocks.length > 0 && blocks[0].type === 'h' && normalizeText(blocks[0].text, false).toLowerCase() === normTitle) {
      blocks.shift();
    }
  }
  function extractLiteralDom() {
    var root = document.querySelector('article') || document.querySelector('main') || document.querySelector('[role="main"]') || document.body;
    var h1 = document.querySelector('h1');
    var title = normalizeText((h1 && h1.innerText) ? h1.innerText : (document.title || ''), false);
    var blocks = [];
    if (root) walkContainer(root, blocks, []);
    dedupeTitle(title, blocks);
    return {
      ok: true,
      engine: 'DOM Literal (WebView)',
      url: String(location.href || ''),
      title: title || document.title || 'Sin título',
      byline: '',
      siteName: String(location.hostname || ''),
      bodySample: (document.body ? (document.body.innerText || '').slice(0, 4500) : ''),
      blocks: blocks
    };
  }
  try {
    var bodySample = document.body ? (document.body.innerText || '').slice(0, 4500) : '';
    if (useReadability && typeof window.Readability === 'function') {
      var clone = document.cloneNode(true);
      var parsed = new window.Readability(clone, { charThreshold: 100, keepClasses: false }).parse();
      if (parsed && parsed.content) {
        var holder = document.createElement('div');
        holder.innerHTML = parsed.content;
        var blocks = [];
        walkContainer(holder, blocks, []);
        var title = normalizeText(parsed.title || document.title || '', false) || 'Sin título';
        dedupeTitle(title, blocks);
        if (blocks.length > 0) {
          return JSON.stringify({
            ok: true,
            engine: 'Mozilla Readability.js (WebView)',
            url: String(location.href || ''),
            title: title,
            byline: normalizeText(parsed.byline || '', false),
            siteName: normalizeText(parsed.siteName || location.hostname || '', false),
            bodySample: bodySample,
            blocks: blocks
          });
        }
      }
    }
    return JSON.stringify(extractLiteralDom());
  } catch (err) {
    var fallback = extractLiteralDom();
    fallback.engine = 'DOM Literal (Respaldo: ' + String(err && err.message ? err.message : err) + ')';
    return JSON.stringify(fallback);
  }
})
""".trimIndent()

    fun decodeEvaluateResult(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return try {
            JSONTokener(raw).nextValue() as? String
        } catch (_: Exception) {
            null
        }
    }

    fun parseExtractedJson(requestedUrl: String, decodedJson: String): ExtractionResult {
        return try {
            val obj = JSONObject(decodedJson)
            val finalUrl = obj.optString("url", requestedUrl).ifBlank { requestedUrl }
            val title = obj.optString("title", "").trim().ifBlank { UrlUtils.extractDomain(finalUrl) }
            val byline = obj.optString("byline", "").trim()
            val siteName = obj.optString("siteName", "").trim().ifBlank { UrlUtils.extractDomain(finalUrl) }
            val engine = obj.optString("engine", "WebView JS")
            val bodySample = obj.optString("bodySample", "")

            if (UrlUtils.detectAntiBotOrCaptcha(title, bodySample)) {
                return ExtractionResult.Failure(
                    type = ExtractionErrorType.CAPTCHA_OR_BOT_CHECK,
                    title = "Sitio protegido por verificación anti-bots",
                    detail = "La página mostró un filtro CAPTCHA, Cloudflare o bloqueo de acceso automático."
                )
            }

            val arr = obj.optJSONArray("blocks")
            val blocks = mutableListOf<DocumentBlock>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val text = item.optString("text", "")
                    if (text.isBlank()) continue
                    val type = when (item.optString("type")) {
                        "h" -> BlockType.HEADING
                        "li" -> BlockType.LIST_ITEM
                        "quote" -> BlockType.QUOTE
                        "pre" -> BlockType.PRE
                        "row" -> BlockType.TABLE_ROW
                        else -> BlockType.PARAGRAPH
                    }
                    blocks.add(
                        DocumentBlock(
                            type = type,
                            text = text,
                            level = item.optInt("level", 0),
                            marker = item.optString("marker", "")
                        )
                    )
                }
            }

            if (blocks.isEmpty()) {
                return ExtractionResult.Failure(
                    type = ExtractionErrorType.PAYWALL_OR_EMPTY,
                    title = "No se encontró texto legible",
                    detail = "El sitio devolvió un documento vacío, requiere inicio de sesión o bloquea la lectura."
                )
            }

            ExtractionResult.Success(
                ExtractedArticle(
                    id = UUID.randomUUID().toString(),
                    url = requestedUrl,
                    finalUrl = finalUrl,
                    domain = UrlUtils.extractDomain(finalUrl),
                    title = title,
                    byline = byline,
                    siteName = siteName,
                    engineUsed = engine,
                    extractedAtMillis = System.currentTimeMillis(),
                    blocks = blocks
                )
            )
        } catch (e: Exception) {
            ExtractionResult.Failure(
                type = ExtractionErrorType.UNKNOWN,
                title = "Error al leer los datos extraídos",
                detail = e.message ?: "Formato JSON inesperado."
            )
        }
    }
}
