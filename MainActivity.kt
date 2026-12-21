package com.mike.textocartapdf

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

private val BgDark = Color(0xFF0B1220)
private val SurfaceDark = Color(0xFF111B2E)
private val CardDark = Color(0xFF162238)
private val TealAccent = Color(0xFF14B8A6)
private val TealDark = Color(0xFF0D9488)
private val TextPrimary = Color(0xFFF1F5F9)
private val TextSecondary = Color(0xFF94A3B8)
private val ErrorColor = Color(0xFFF87171)

private val AppColorScheme = darkColorScheme(
    primary = TealAccent,
    onPrimary = Color(0xFF042F2E),
    secondary = TealDark,
    background = BgDark,
    surface = SurfaceDark,
    surfaceVariant = CardDark,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    error = ErrorColor
)

class MainActivity : ComponentActivity() {
    private val incomingUrlState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        captureSharedUrl(intent)
        setContent {
            MaterialTheme(colorScheme = AppColorScheme) {
                TextoCartaScreen(
                    activity = this,
                    incomingUrl = incomingUrlState.value,
                    onConsumeIncomingUrl = { incomingUrlState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureSharedUrl(intent)
    }

    private fun captureSharedUrl(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            UrlUtils.extractFirstUrl(shared)?.let { incomingUrlState.value = it }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextoCartaScreen(
    activity: ComponentActivity,
    incomingUrl: String?,
    onConsumeIncomingUrl: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val historyStore = remember { HistoryStore(activity) }
    val webExtractor = remember { WebExtractor(activity) }
    val previewRenderer = remember { PdfPreviewRenderer() }

    var hiddenWebView by remember { mutableStateOf<WebView?>(null) }
    var activeTab by remember { mutableStateOf(MainTab.EXTRACT) }
    var urlInput by remember { mutableStateOf("") }
    var strategy by remember { mutableStateOf(EngineStrategy.AUTO) }
    var extractionMode by remember { mutableStateOf(ExtractionMode.READABILITY) }
    var userAgent by remember { mutableStateOf(UserAgentPreset.MOBILE) }
    var timeoutSeconds by remember { mutableIntStateOf(25) }
    var pdfOptions by remember { mutableStateOf(PdfOptions()) }

    var isExtracting by remember { mutableStateOf(false) }
    var extractJob by remember { mutableStateOf<Job?>(null) }
    val statusLog = remember { mutableStateListOf<String>() }
    var currentStatus by remember { mutableStateOf("") }
    var lastError by remember { mutableStateOf<ExtractionResult.Failure?>(null) }

    var currentArticle by remember { mutableStateOf<ExtractedArticle?>(null) }
    var currentPdfFile by remember { mutableStateOf<File?>(null) }
    var pdfPageCount by remember { mutableIntStateOf(0) }
    var previewPageIndex by remember { mutableIntStateOf(0) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isBuildingPdf by remember { mutableStateOf(false) }
    var previewZoomed by remember { mutableStateOf(false) }

    var textSearch by remember { mutableStateOf("") }
    var history by remember { mutableStateOf(historyStore.loadAll()) }
    var showSettings by remember { mutableStateOf(false) }

    fun pushStatus(msg: String) {
        currentStatus = msg
        if (statusLog.lastOrNull() != msg) statusLog.add(msg)
    }

    suspend fun rebuildPdf(article: ExtractedArticle, opts: PdfOptions, saveToHistory: Boolean): Int {
        isBuildingPdf = true
        return try {
            val result = PdfGenerator.generateToCache(activity, article, opts)
            currentPdfFile = result.file
            val count = previewRenderer.open(result.file)
            pdfPageCount = count
            val safeIdx = previewPageIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
            previewPageIndex = safeIdx
            previewBitmap = previewRenderer.renderPage(safeIdx, 1080)
            if (saveToHistory) {
                history = historyStore.save(article, count)
            }
            count
        } catch (e: Exception) {
            Toast.makeText(activity, "Error generando PDF: ${e.message}", Toast.LENGTH_LONG).show()
            0
        } finally {
            isBuildingPdf = false
        }
    }

    fun startExtraction(targetRaw: String = urlInput) {
        val normalized = UrlUtils.normalizeAndValidate(targetRaw)
        if (normalized == null) {
            lastError = ExtractionResult.Failure(
                ExtractionErrorType.INVALID_URL,
                "Enlace inválido",
                "Pega una URL válida que inicie con http:// o https://."
            )
            return
        }
        if (UrlUtils.looksLikePdfUrl(normalized)) {
            lastError = ExtractionResult.Failure(
                ExtractionErrorType.DIRECT_PDF,
                "Enlace a PDF directo",
                "Esta URL apunta directamente a un archivo PDF. Ábrelo desde el navegador."
            )
            return
        }
        if (!UrlUtils.hasActiveNetwork(activity)) {
            lastError = ExtractionResult.Failure(
                ExtractionErrorType.NO_NETWORK,
                "Sin conexión a internet",
                "Verifica tu Wi-Fi o datos móviles e inténtalo de nuevo."
            )
            return
        }

        urlInput = normalized
        extractJob?.cancel()
        lastError = null
        statusLog.clear()
        isExtracting = true

        extractJob = scope.launch {
            try {
                val res = when (strategy) {
                    EngineStrategy.HTTP_FAST -> HttpFallbackExtractor.extract(
                        url = normalized,
                        userAgent = userAgent,
                        timeoutSeconds = timeoutSeconds,
                        onStatus = ::pushStatus
                    )
                    EngineStrategy.WEBVIEW_ONLY -> {
                        val wv = hiddenWebView
                        if (wv == null) {
                            ExtractionResult.Failure(
                                ExtractionErrorType.UNKNOWN,
                                "WebView no inicializado",
                                "Intenta nuevamente en un segundo o usa HTML Rápido."
                            )
                        } else {
                            webExtractor.extract(wv, normalized, extractionMode, userAgent, timeoutSeconds, ::pushStatus)
                        }
                    }
                    EngineStrategy.AUTO -> {
                        val wv = hiddenWebView
                        val first = if (wv != null) {
                            webExtractor.extract(wv, normalized, extractionMode, userAgent, timeoutSeconds, ::pushStatus)
                        } else {
                            HttpFallbackExtractor.extract(normalized, userAgent, timeoutSeconds, ::pushStatus)
                        }
                        if (first is ExtractionResult.Failure &&
                            first.type != ExtractionErrorType.HTTP_NOT_FOUND &&
                            first.type != ExtractionErrorType.DIRECT_PDF &&
                            first.type != ExtractionErrorType.SSL_ERROR
                        ) {
                            pushStatus("Intentando respaldo HTML directo (OkHttp + Jsoup)...")
                            val fallback = HttpFallbackExtractor.extract(
                                normalized, userAgent, timeoutSeconds, ::pushStatus
                            )
                            if (fallback is ExtractionResult.Success) fallback else first
                        } else {
                            first
                        }
                    }
                }

                when (res) {
                    is ExtractionResult.Success -> {
                        pushStatus("Generando PDF tamaño Carta (Arial 12 justificado)...")
                        currentArticle = res.article
                        previewPageIndex = 0
                        val pages = rebuildPdf(res.article, pdfOptions, saveToHistory = true)
                        if (pages > 0) {
                            pushStatus("Listo: ${res.article.wordCount} palabras · $pages hojas Carta.")
                            activeTab = MainTab.PDF
                        }
                    }
                    is ExtractionResult.Failure -> {
                        lastError = res
                        pushStatus(res.title)
                    }
                }
            } finally {
                isExtracting = false
            }
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        val file = currentPdfFile ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val ok = PdfGenerator.copyFileToUri(activity, file, uri)
                Toast.makeText(
                    activity,
                    if (ok) "PDF guardado correctamente" else "No se pudo guardar el PDF",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun sharePdf() {
        val file = currentPdfFile ?: return
        try {
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(Intent.createChooser(intent, "Compartir PDF"))
        } catch (e: Exception) {
            Toast.makeText(activity, "No se pudo compartir: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun openPdfExternal() {
        val file = currentPdfFile ?: return
        try {
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(activity, "Instala un visor de PDF para abrirlo", Toast.LENGTH_SHORT).show()
        }
    }

    fun openUrlInBrowser(url: String) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(incomingUrl) {
        if (!incomingUrl.isNullOrBlank()) {
            urlInput = incomingUrl
            onConsumeIncomingUrl()
            startExtraction(incomingUrl)
        }
    }

    LaunchedEffect(previewPageIndex) {
        if (currentPdfFile != null && pdfPageCount > 0 && !isBuildingPdf) {
            previewBitmap = previewRenderer.renderPage(previewPageIndex, 1080)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            extractJob?.cancel()
            previewRenderer.close()
            hiddenWebView?.destroy()
            hiddenWebView = null
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(BgDark)) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    visibility = View.INVISIBLE
                    hiddenWebView = this
                }
            },
            modifier = Modifier.fillMaxSize().alpha(0f)
        )

        Scaffold(
            containerColor = BgDark,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                contentDescription = "TextoCarta PDF",
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF0D1B2A))
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("TextoCarta PDF", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                Text("Enlace a Carta · Arial 12 justificado", fontSize = 11.sp, color = TextSecondary)
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Ajustes", tint = TextPrimary)
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar(containerColor = SurfaceDark) {
                    MainTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            MainTab.EXTRACT -> Icons.Rounded.Link
                            MainTab.TEXT -> Icons.Rounded.Description
                            MainTab.PDF -> Icons.Rounded.PictureAsPdf
                            MainTab.HISTORY -> Icons.Rounded.History
                        }
                        NavigationBarItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TealAccent,
                                selectedTextColor = TealAccent,
                                indicatorColor = TealDark.copy(alpha = 0.2f),
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            )
                        )
                    }
                }
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                when (activeTab) {
                    MainTab.EXTRACT -> ExtractTab(
                        urlInput = urlInput,
                        onUrlChange = { urlInput = it },
                        onPaste = {
                            val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                            urlInput = UrlUtils.extractFirstUrl(clip) ?: clip.trim()
                        },
                        strategy = strategy,
                        onStrategyChange = { strategy = it },
                        mode = extractionMode,
                        onModeChange = { extractionMode = it },
                        isExtracting = isExtracting,
                        currentStatus = currentStatus,
                        statusLog = statusLog,
                        lastError = lastError,
                        onExtract = { startExtraction() },
                        onCancel = {
                            extractJob?.cancel()
                            isExtracting = false
                            pushStatus("Extracción cancelada.")
                        },
                        onRetryDesktop = {
                            userAgent = UserAgentPreset.DESKTOP
                            startExtraction()
                        },
                        onRetryHttp = {
                            strategy = EngineStrategy.HTTP_FAST
                            startExtraction()
                        },
                        onOpenBrowser = {
                            UrlUtils.normalizeAndValidate(urlInput)?.let(::openUrlInBrowser)
                        }
                    )

                    MainTab.TEXT -> TextTab(
                        article = currentArticle,
                        searchQuery = textSearch,
                        onSearchChange = { textSearch = it },
                        onCopyAll = {
                            val art = currentArticle ?: return@TextTab
                            val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText(art.title, art.toPlainText()))
                            Toast.makeText(activity, "Texto copiado sin modificaciones", Toast.LENGTH_SHORT).show()
                        },
                        onGoPdf = { activeTab = MainTab.PDF }
                    )

                    MainTab.PDF -> PdfPreviewTab(
                        article = currentArticle,
                        hasPdfFile = currentPdfFile != null,
                        pdfOptions = pdfOptions,
                        onOptionsChange = { newOpts ->
                            pdfOptions = newOpts
                            currentArticle?.let { art ->
                                scope.launch { rebuildPdf(art, newOpts, saveToHistory = false) }
                            }
                        },
                        pageCount = pdfPageCount,
                        pageIndex = previewPageIndex,
                        onPageChange = { previewPageIndex = it },
                        bitmap = previewBitmap,
                        isBuilding = isBuildingPdf,
                        zoomed = previewZoomed,
                        onToggleZoom = { previewZoomed = !previewZoomed },
                        onSave = {
                            val art = currentArticle ?: return@PdfPreviewTab
                            saveLauncher.launch(UrlUtils.sanitizeFileName(art.title))
                        },
                        onShare = ::sharePdf,
                        onOpen = ::openPdfExternal
                    )

                    MainTab.HISTORY -> HistoryTab(
                        entries = history,
                        onOpenEntry = { entry ->
                            val loaded = historyStore.loadArticle(entry.id)
                            if (loaded != null) {
                                currentArticle = loaded
                                previewPageIndex = 0
                                scope.launch {
                                    rebuildPdf(loaded, pdfOptions, saveToHistory = false)
                                    activeTab = MainTab.PDF
                                }
                            } else {
                                Toast.makeText(activity, "Archivo local no disponible", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onDeleteEntry = { id -> history = historyStore.delete(id) },
                        onClearAll = {
                            historyStore.clearAll()
                            history = emptyList()
                        }
                    )
                }
            }
        }

        if (showSettings) {
            ModalBottomSheet(
                onDismissRequest = { showSettings = false },
                containerColor = SurfaceDark
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Ajustes del extractor", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
                    Text("Identificación de navegador (User-Agent)", fontSize = 13.sp, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UserAgentPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = userAgent == preset,
                                onClick = { userAgent = preset },
                                label = { Text(preset.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TealDark.copy(alpha = 0.35f),
                                    selectedLabelColor = TextPrimary
                                )
                            )
                        }
                    }
                    Text("Tiempo máximo de espera", fontSize = 13.sp, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 25, 40).forEach { sec ->
                            FilterChip(
                                selected = timeoutSeconds == sec,
                                onClick = { timeoutSeconds = sec },
                                label = { Text("$sec s") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TealDark.copy(alpha = 0.35f),
                                    selectedLabelColor = TextPrimary
                                )
                            )
                        }
                    }
                    HorizontalDivider(color = Color(0xFF26344D))
                    Text("Especificaciones técnicas reales", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = TealAccent)
                    Text(
                        "• Motores: WebView + Mozilla Readability.js 0.6.0 y respaldo OkHttp 4.12.0 + Jsoup 1.18.3\n" +
                            "• Tipografía: Liberation Sans (métrica idéntica a Arial) a 12 pt\n" +
                            "• Formato PDF: Carta (612 × 792 pt), justificado sin guiones, multipágina ilimitado\n" +
                            "• Previsualización: Android PdfRenderer real del archivo generado\n" +
                            "• Creador: Mike \uD83D\uDC3B",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        lineHeight = 18.sp
                    )
                    OutlinedButton(
                        onClick = {
                            File(activity.cacheDir, "pdfs").deleteRecursively()
                            Toast.makeText(activity, "Caché temporal de PDFs limpiada", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Limpiar caché de PDFs")
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }
}

@Composable
private fun ExtractTab(
    urlInput: String,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    strategy: EngineStrategy,
    onStrategyChange: (EngineStrategy) -> Unit,
    mode: ExtractionMode,
    onModeChange: (ExtractionMode) -> Unit,
    isExtracting: Boolean,
    currentStatus: String,
    statusLog: List<String>,
    lastError: ExtractionResult.Failure?,
    onExtract: () -> Unit,
    onCancel: () -> Unit,
    onRetryDesktop: () -> Unit,
    onRetryHttp: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = CardDark), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pega el enlace público", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = TextPrimary)
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = onUrlChange,
                    placeholder = { Text("https://ejemplo.edu/articulo", color = TextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TealAccent,
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    trailingIcon = {
                        Row {
                            if (urlInput.isNotEmpty()) {
                                IconButton(onClick = { onUrlChange("") }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = "Limpiar", tint = TextSecondary)
                                }
                            }
                            IconButton(onClick = onPaste) {
                                Icon(Icons.Rounded.ContentPaste, contentDescription = "Pegar", tint = TealAccent)
                            }
                        }
                    }
                )

                Text("Motor de descarga", fontSize = 12.sp, color = TextSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EngineStrategy.entries.forEach { st ->
                        FilterChip(
                            selected = strategy == st,
                            onClick = { onStrategyChange(st) },
                            label = { Text(st.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TealDark.copy(alpha = 0.35f),
                                selectedLabelColor = TextPrimary
                            )
                        )
                    }
                }

                Text("Modo de extracción literal", fontSize = 12.sp, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExtractionMode.entries.forEach { em ->
                        FilterChip(
                            selected = mode == em,
                            onClick = { onModeChange(em) },
                            label = { Text(em.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TealDark.copy(alpha = 0.35f),
                                selectedLabelColor = TextPrimary
                            )
                        )
                    }
                }

                if (isExtracting) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cancelar extracción")
                    }
                } else {
                    Button(
                        onClick = onExtract,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TealAccent,
                            contentColor = Color(0xFF042F2E)
                        )
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Extraer texto y generar PDF", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (isExtracting || statusLog.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = SurfaceDark), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isExtracting) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = TealAccent)
                        Spacer(Modifier.height(4.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (isExtracting) Icons.Rounded.Refresh else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (lastError != null && !isExtracting) ErrorColor else TealAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(currentStatus, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                    }
                    statusLog.forEach { line ->
                        Text("• $line", fontSize = 11.sp, color = TextSecondary)
                    }
                }
            }
        }

        if (lastError != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2B161C)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.border(1.dp, ErrorColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (lastError.type == ExtractionErrorType.CAPTCHA_OR_BOT_CHECK ||
                                lastError.type == ExtractionErrorType.HTTP_BLOCKED
                            ) Icons.Rounded.Lock else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = ErrorColor
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(lastError.title, fontWeight = FontWeight.Bold, color = ErrorColor, fontSize = 14.sp)
                    }
                    Text(lastError.detail, color = TextPrimary, fontSize = 13.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = onRetryDesktop) { Text("Probar Escritorio", fontSize = 12.sp) }
                        OutlinedButton(onClick = onRetryHttp) { Text("Probar HTML Rápido", fontSize = 12.sp) }
                        OutlinedButton(onClick = onOpenBrowser) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Abrir", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextTab(
    article: ExtractedArticle?,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onCopyAll: () -> Unit,
    onGoPdf: () -> Unit
) {
    if (article == null) {
        EmptyState(Icons.Rounded.Description, "Aún no hay texto extraído", "Pega un enlace en la pestaña Extraer para ver el contenido literal aquí.")
        return
    }
    val filteredBlocks = remember(article, searchQuery) {
        if (searchQuery.isBlank()) article.blocks
        else article.blocks.filter { it.text.contains(searchQuery, ignoreCase = true) }
    }
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = CardDark), shape = RoundedCornerShape(14.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(article.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
                Text(
                    "${article.domain} · ${article.wordCount} palabras · ${article.blocks.size} bloques · ${article.engineUsed}",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCopyAll) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copiar literal", fontSize = 12.sp)
                    }
                    Button(
                        onClick = onGoPdf,
                        colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color(0xFF042F2E))
                    ) {
                        Text("Ver hoja Carta", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Buscar dentro del texto...", color = TextSecondary) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Limpiar búsqueda", tint = TextSecondary)
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = TealAccent,
                unfocusedBorderColor = Color(0xFF334155),
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            )
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(filteredBlocks) { block ->
                when (block.type) {
                    BlockType.HEADING -> Text(
                        block.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TealAccent,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    BlockType.LIST_ITEM -> Text(
                        "${block.marker.ifBlank { "•" }} ${block.text}",
                        fontSize = 13.sp,
                        color = TextPrimary,
                        modifier = Modifier.padding(start = (12 + block.level * 10).dp)
                    )
                    BlockType.QUOTE -> Text(
                        block.text,
                        fontSize = 13.sp,
                        fontStyle = FontStyle.Italic,
                        color = TextSecondary,
                        modifier = Modifier
                            .border(2.dp, TealDark, RoundedCornerShape(2.dp))
                            .padding(start = 10.dp, top = 2.dp, bottom = 2.dp)
                    )
                    BlockType.PRE -> Text(
                        block.text,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TextPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceDark, RoundedCornerShape(6.dp))
                            .padding(8.dp)
                    )
                    else -> Text(block.text, fontSize = 13.sp, color = TextPrimary, lineHeight = 19.sp)
                }
            }
        }
    }
}

@Composable
private fun PdfPreviewTab(
    article: ExtractedArticle?,
    hasPdfFile: Boolean,
    pdfOptions: PdfOptions,
    onOptionsChange: (PdfOptions) -> Unit,
    pageCount: Int,
    pageIndex: Int,
    onPageChange: (Int) -> Unit,
    bitmap: Bitmap?,
    isBuilding: Boolean,
    zoomed: Boolean,
    onToggleZoom: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit
) {
    if (article == null) {
        EmptyState(Icons.Rounded.PictureAsPdf, "Sin documento Carta", "Extrae un enlace primero para previsualizar el PDF real en Arial 12 justificado.")
        return
    }
    val actionsEnabled = hasPdfFile && !isBuilding
    val zoomVerticalScroll = rememberScrollState()
    val zoomHorizontalScroll = rememberScrollState()
    Column(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onSave,
                enabled = actionsEnabled,
                modifier = Modifier.weight(1.3f),
                colors = ButtonDefaults.buttonColors(containerColor = TealAccent, contentColor = Color(0xFF042F2E))
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Guardar PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(onClick = onShare, enabled = actionsEnabled, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Enviar", fontSize = 12.sp)
            }
            OutlinedButton(onClick = onOpen, enabled = actionsEnabled, modifier = Modifier.weight(0.9f)) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Abrir", fontSize = 12.sp)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = CardDark), shape = RoundedCornerShape(12.dp)) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Margen:", fontSize = 11.sp, color = TextSecondary)
                    MarginPreset.entries.forEach { mp ->
                        FilterChip(
                            selected = pdfOptions.margin == mp,
                            onClick = { onOptionsChange(pdfOptions.copy(margin = mp)) },
                            label = { Text(mp.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TealDark.copy(alpha = 0.35f), selectedLabelColor = TextPrimary)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Interlin.:", fontSize = 11.sp, color = TextSecondary)
                    LineSpacingPreset.entries.forEach { ls ->
                        FilterChip(
                            selected = pdfOptions.lineSpacing == ls,
                            onClick = { onOptionsChange(pdfOptions.copy(lineSpacing = ls)) },
                            label = { Text(ls.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TealDark.copy(alpha = 0.35f), selectedLabelColor = TextPrimary)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ToggleMini("Numerar págs.", pdfOptions.showPageNumbers) {
                        onOptionsChange(pdfOptions.copy(showPageNumbers = it))
                    }
                    ToggleMini("URL pie", pdfOptions.showSourceFooter) {
                        onOptionsChange(pdfOptions.copy(showSourceFooter = it))
                    }
                    ToggleMini("Centrar título", pdfOptions.centerTitle) {
                        onOptionsChange(pdfOptions.copy(centerTitle = it))
                    }
                    ToggleMini("Título 14pt", pdfOptions.title14Pt) {
                        onOptionsChange(pdfOptions.copy(title14Pt = it))
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF0A0F1A), RoundedCornerShape(12.dp))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp))
                .let { mod ->
                    if (zoomed) mod.verticalScroll(zoomVerticalScroll).horizontalScroll(zoomHorizontalScroll)
                    else mod
                },
            contentAlignment = Alignment.Center
        ) {
            if (isBuilding || bitmap == null) {
                CircularProgressIndicator(color = TealAccent)
            } else {
                Surface(
                    shadowElevation = 6.dp,
                    color = Color.White,
                    modifier = Modifier
                        .padding(10.dp)
                        .let { if (zoomed) it.width(720.dp) else it.fillMaxWidth(0.94f) }
                        .aspectRatio(612f / 792f)
                        .clickable { onToggleZoom() }
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Hoja Carta ${pageIndex + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { onPageChange((pageIndex - 1).coerceAtLeast(0)) },
                enabled = pageIndex > 0
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Anterior")
            }
            Text(
                "Hoja ${if (pageCount == 0) 0 else pageIndex + 1} de $pageCount · Carta (Arial 12)",
                fontSize = 12.sp,
                color = TextPrimary,
                fontWeight = FontWeight.Medium
            )
            Row {
                IconButton(onClick = onToggleZoom) {
                    Icon(
                        if (zoomed) Icons.Rounded.ZoomOut else Icons.Rounded.ZoomIn,
                        contentDescription = "Zoom"
                    )
                }
                IconButton(
                    onClick = { onPageChange((pageIndex + 1).coerceAtMost((pageCount - 1).coerceAtLeast(0))) },
                    enabled = pageIndex < pageCount - 1
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Siguiente")
                }
            }
        }
    }
}

@Composable
private fun ToggleMini(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 11.sp, color = TextSecondary)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun HistoryTab(
    entries: List<HistoryEntry>,
    onOpenEntry: (HistoryEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onClearAll: () -> Unit
) {
    if (entries.isEmpty()) {
        EmptyState(Icons.Rounded.History, "Historial vacío", "Las páginas que extraigas se guardarán aquí para reabrirlas sin conexión.")
        return
    }
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${entries.size} documentos guardados", fontSize = 13.sp, color = TextSecondary)
            OutlinedButton(onClick = onClearAll) { Text("Borrar todo", fontSize = 11.sp) }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.id }) { entry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenEntry(entry) }
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                entry.title,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text("${entry.domain} · ${entry.pageCount} págs · ${entry.wordCount} pal.", fontSize = 11.sp, color = TealAccent)
                            Text(UrlUtils.formatDate(entry.extractedAtMillis), fontSize = 10.sp, color = TextSecondary)
                        }
                        IconButton(onClick = { onDeleteEntry(entry.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(icon: ImageVector, title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = TealAccent.copy(alpha = 0.6f), modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, fontSize = 13.sp, color = TextSecondary, textAlign = TextAlign.Center)
    }
}
