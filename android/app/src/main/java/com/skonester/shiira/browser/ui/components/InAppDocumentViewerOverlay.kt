package com.skonester.shiira.browser.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.text.HtmlCompat
import com.skonester.shiira.browser.data.InAppDocumentItem
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun resolveLocalDocumentFile(localPath: String): File {
    val cleanPath = if (localPath.startsWith("file://", ignoreCase = true)) {
        Uri.parse(localPath).path ?: localPath.removePrefix("file://")
    } else {
        localPath
    }
    return File(cleanPath)
}

/**
 * Built-in Shiira PDF Viewer & Offline Page Archive Viewer (`.pdf`, `.mht`, `.mhtml`, `.html`).
 * Renders PDF documents natively in-browser via [PdfRenderer] with zoom controls and page count,
 * and renders saved offline web archives (`.mht` / `.html`) directly inside a pure Kotlin
 * sandboxed reader with zero network access or external app dependencies.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InAppDocumentViewerOverlay(
    document: InAppDocumentItem,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var zoomFactor by remember { mutableFloatStateOf(1.0f) }

    BackHandler { onClose() }

    fun shareDocument() {
        runCatching {
            val uri = if (document.localPath.startsWith("content://")) {
                Uri.parse(document.localPath)
            } else {
                val file = resolveLocalDocumentFile(document.localPath)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = document.mimeType.ifBlank { if (document.isPdf) "application/pdf" else "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(intent, document.title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openExternally() {
        runCatching {
            val uri = if (document.localPath.startsWith("content://")) {
                Uri.parse(document.localPath)
            } else {
                val file = resolveLocalDocumentFile(document.localPath)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            val resolvedMime = if (document.isPdf) {
                "application/pdf"
            } else {
                document.mimeType.ifBlank { "*/*" }
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, resolvedMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    Scaffold(
        containerColor = expressiveCanvasColor(),
        topBar = {
            Surface(
                color = ShiiraTokens.surfaceContainer(),
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            ShiiraFeedback.click()
                            onClose()
                        },
                        modifier = Modifier.testTag("in_app_doc_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Icon(
                        imageVector = if (document.isPdf) Icons.Outlined.Description else Icons.Outlined.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = document.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (document.isPdf) "Shiira Built-in PDF Viewer" else "Offline Page Archive",
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (document.isPdf) {
                        IconButton(
                            onClick = {
                                ShiiraFeedback.click()
                                zoomFactor = (zoomFactor - 0.25f).coerceAtLeast(1.0f)
                            },
                            enabled = zoomFactor > 1.0f
                        ) {
                            Icon(Icons.Outlined.ZoomOut, contentDescription = "Zoom out")
                        }
                        IconButton(
                            onClick = {
                                ShiiraFeedback.click()
                                zoomFactor = (zoomFactor + 0.25f).coerceAtMost(2.5f)
                            },
                            enabled = zoomFactor < 2.5f
                        ) {
                            Icon(Icons.Outlined.ZoomIn, contentDescription = "Zoom in")
                        }
                    }
                    IconButton(onClick = { ShiiraFeedback.click(); shareDocument() }) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share")
                    }
                    IconButton(onClick = { ShiiraFeedback.click(); openExternally() }) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = "Open externally")
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("in_app_document_viewer_overlay")
        ) {
            if (document.isPdf) {
                InAppPdfRendererView(
                    localPath = document.localPath,
                    zoomFactor = zoomFactor
                )
            } else {
                InAppOfflineArchiveReaderView(
                    localPath = document.localPath
                )
            }
        }
    }
}

private class SafePdfRendererHolder(
    val pfd: ParcelFileDescriptor,
    val renderer: PdfRenderer
) {
    val lock = Any()
    @Volatile
    var closed: Boolean = false

    fun closeSafely() {
        synchronized(lock) {
            if (closed) return
            closed = true
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }
}

@Composable
private fun InAppPdfRendererView(
    localPath: String,
    zoomFactor: Float
) {
    val context = LocalContext.current
    var pageCount by remember(localPath) { mutableIntStateOf(0) }
    var errorMessage by remember(localPath) { mutableStateOf<String?>(null) }
    var rendererHolder by remember(localPath) {
        mutableStateOf<SafePdfRendererHolder?>(null)
    }

    LaunchedEffect(localPath) {
        errorMessage = null
        val previousHolder = rendererHolder
        rendererHolder = null
        if (previousHolder != null) {
            withContext(Dispatchers.IO) { previousHolder.closeSafely() }
        }
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = if (localPath.startsWith("content://")) {
                    context.contentResolver.openFileDescriptor(Uri.parse(localPath), "r")
                } else {
                    ParcelFileDescriptor.open(resolveLocalDocumentFile(localPath), ParcelFileDescriptor.MODE_READ_ONLY)
                } ?: throw IllegalStateException("Could not open PDF file descriptor")
                val pdfRenderer = PdfRenderer(pfd)
                SafePdfRendererHolder(pfd, pdfRenderer)
            }
        }
        opened.onSuccess { holder ->
            rendererHolder = holder
            pageCount = synchronized(holder.lock) {
                if (holder.closed) 0 else holder.renderer.pageCount
            }
        }.onFailure { t ->
            errorMessage = t.message ?: "Unable to render PDF document."
        }
    }

    DisposableEffect(rendererHolder) {
        val current = rendererHolder
        onDispose {
            if (current != null) {
                CoroutineScope(Dispatchers.IO).launch {
                    current.closeSafely()
                }
            }
        }
    }

    val activeHolder = rendererHolder
    when {
        errorMessage != null -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = errorMessage ?: "Failed to load PDF",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(24.dp)
                )
            }
        }
        activeHolder == null -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        else -> {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(pageCount, key = { it }) { pageIndex ->
                    PdfPageCard(
                        holder = activeHolder,
                        pageIndex = pageIndex,
                        totalPages = pageCount,
                        zoomFactor = zoomFactor
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfPageCard(
    holder: SafePdfRendererHolder,
    pageIndex: Int,
    totalPages: Int,
    zoomFactor: Float
) {
    var bitmap by remember(holder, pageIndex, zoomFactor) { mutableStateOf<Bitmap?>(null) }
    var aspectRatio by remember(holder, pageIndex) { mutableFloatStateOf(0.707f) }

    DisposableEffect(holder, pageIndex, zoomFactor) {
        onDispose {
            bitmap = null
        }
    }

    LaunchedEffect(holder, pageIndex, zoomFactor) {
        val rendered = withContext(Dispatchers.Default) {
            synchronized(holder.lock) {
                if (holder.closed) return@synchronized null
                runCatching {
                    holder.renderer.openPage(pageIndex).use { page ->
                        val ratio = if (page.height > 0) {
                            page.width.toFloat() / page.height.toFloat()
                        } else {
                            0.707f
                        }
                        val targetWidth = (960 * zoomFactor).toInt().coerceIn(640, 1440)
                        val targetHeight = (targetWidth / ratio.coerceAtLeast(0.25f)).toInt().coerceIn(640, 2048)
                        // Render opaque PDF pages into RGB_565 to halve RAM usage per page.
                        val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.RGB_565)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        ratio to bmp
                    }
                }.getOrNull()
            }
        }
        if (rendered != null) {
            aspectRatio = rendered.first
            bitmap = rendered.second
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Page ${pageIndex + 1} of $totalPages",
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (zoomFactor > 1.0f) {
                Text(
                    text = "${(zoomFactor * 100).toInt()}%",
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        val scrollState = rememberScrollState()
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .then(if (zoomFactor > 1.0f) Modifier.horizontalScroll(scrollState) else Modifier)
        ) {
            val zoomedWidth = maxWidth * zoomFactor.coerceIn(1.0f, 2.5f)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                shadowElevation = 4.dp,
                modifier = Modifier.width(zoomedWidth)
            ) {
                val bmp = bitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "PDF page ${pageIndex + 1}",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspectRatio.coerceIn(0.3f, 3.0f))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}

private data class ParsedOfflineArchive(
    val title: String,
    val htmlContent: String,
    val paragraphs: List<String>,
    val errorMessage: String? = null
)

@Composable
private fun InAppOfflineArchiveReaderView(
    localPath: String
) {
    val context = LocalContext.current
    var parsedArchive by remember(localPath) { mutableStateOf<ParsedOfflineArchive?>(null) }
    var useVisualGecko by remember(localPath) { mutableStateOf(true) }

    LaunchedEffect(localPath) {
        parsedArchive = withContext(Dispatchers.IO) {
            runCatching {
                val rawBytes = if (localPath.startsWith("content://")) {
                    context.contentResolver.openInputStream(Uri.parse(localPath))?.use { it.readBytes() }
                } else {
                    val file = File(localPath.removePrefix("file://"))
                    if (file.exists()) file.readBytes() else null
                } ?: return@runCatching ParsedOfflineArchive(
                    title = "",
                    htmlContent = "",
                    paragraphs = emptyList(),
                    errorMessage = "Unable to open offline archive file."
                )

                val extractedHtml = extractHtmlFromArchiveBytes(rawBytes)
                val title = Regex("(?is)<title[^>]*>(.*?)</title>")
                    .find(extractedHtml)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.let { HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim() }
                    .orEmpty()

                val cleanHtml = extractedHtml
                    .replace(Regex("(?is)<(script|style|noscript|svg)[^>]*>.*?</\\1>"), " ")
                val plainText = HtmlCompat.fromHtml(cleanHtml, HtmlCompat.FROM_HTML_MODE_LEGACY)
                    .toString()
                    .replace("\uFFFC", "")
                val paragraphs = plainText
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .let { lines ->
                        if (lines.isNotEmpty()) lines else listOf("This offline archive contains no readable text content.")
                    }

                ParsedOfflineArchive(
                    title = title,
                    htmlContent = ensureUtf8MetaInHtml(extractedHtml),
                    paragraphs = paragraphs
                )
            }.getOrElse { err ->
                ParsedOfflineArchive(
                    title = "",
                    htmlContent = "",
                    paragraphs = emptyList(),
                    errorMessage = err.message ?: "Unable to read offline archive."
                )
            }
        }
    }

    val state = parsedArchive
    when {
        state == null -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        state.errorMessage != null -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = state.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(24.dp)
                )
            }
        }
        else -> {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = ShiiraTokens.surfaceContainer(),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = useVisualGecko,
                            onClick = {
                                ShiiraFeedback.click()
                                useVisualGecko = true
                            },
                            label = { Text("Full Page") },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("offline_archive_toggle_visual")
                        )
                        FilterChip(
                            selected = !useVisualGecko,
                            onClick = {
                                ShiiraFeedback.click()
                                useVisualGecko = false
                            },
                            label = { Text("Reader") },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("offline_archive_toggle_reader")
                        )
                    }
                }
                if (useVisualGecko) {
                    OfflineSandboxGeckoHtmlView(
                        htmlContent = state.htmlContent,
                        onFallbackToReader = { useVisualGecko = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                } else {
                    SelectionContainer(modifier = Modifier.weight(1f)) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("offline_archive_reader_list"),
                            contentPadding = PaddingValues(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (state.title.isNotBlank()) {
                                item(key = "archive_title") {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = ShiiraTokens.surfaceContainer(),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = state.title,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    }
                                }
                            }
                            items(state.paragraphs) { paragraph ->
                                Text(
                                    text = paragraph,
                                    fontSize = 15.sp,
                                    lineHeight = 22.sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineSandboxGeckoHtmlView(
    htmlContent: String,
    onFallbackToReader: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val runtime = remember {
        runCatching { com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider.get(context.applicationContext) }
            .getOrNull()
    }
    if (runtime == null) {
        LaunchedEffect(Unit) { onFallbackToReader() }
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val session = remember(htmlContent) {
        val sSettings = org.mozilla.geckoview.GeckoSessionSettings.Builder()
            .usePrivateMode(true)
            .useTrackingProtection(true)
            .allowJavascript(false)
            .displayMode(org.mozilla.geckoview.GeckoSessionSettings.DISPLAY_MODE_BROWSER)
            .build()
        org.mozilla.geckoview.GeckoSession(sSettings).apply {
            navigationDelegate = object : org.mozilla.geckoview.GeckoSession.NavigationDelegate {
                override fun onLoadRequest(
                    session: org.mozilla.geckoview.GeckoSession,
                    request: org.mozilla.geckoview.GeckoSession.NavigationDelegate.LoadRequest
                ): org.mozilla.geckoview.GeckoResult<org.mozilla.geckoview.AllowOrDeny>? {
                    val uri = request.uri.trim()
                    val allowed = uri.startsWith("data:", ignoreCase = true) ||
                        uri.startsWith("about:", ignoreCase = true) ||
                        uri.startsWith("blob:", ignoreCase = true)
                    return org.mozilla.geckoview.GeckoResult.fromValue(
                        if (allowed) org.mozilla.geckoview.AllowOrDeny.ALLOW else org.mozilla.geckoview.AllowOrDeny.DENY
                    )
                }

                override fun onNewSession(
                    session: org.mozilla.geckoview.GeckoSession,
                    uri: String
                ): org.mozilla.geckoview.GeckoResult<org.mozilla.geckoview.GeckoSession>? {
                    return org.mozilla.geckoview.GeckoResult.fromValue(null)
                }
            }
            open(runtime)
            setActive(true)
            load(
                org.mozilla.geckoview.GeckoSession.Loader()
                    .data(htmlContent.toByteArray(Charsets.UTF_8), "text/html")
            )
        }
    }

    DisposableEffect(session) {
        onDispose {
            runCatching { session.setActive(false) }
            runCatching { if (session.isOpen) session.close() }
        }
    }

    androidx.compose.ui.viewinterop.AndroidView(
        factory = { ctx ->
            org.mozilla.geckoview.GeckoView(ctx).apply {
                setSession(session)
            }
        },
        update = { gv ->
            if (gv.session !== session && session.isOpen) {
                gv.setSession(session)
            }
        },
        onRelease = { gv ->
            runCatching {
                if (gv.session === session) gv.releaseSession()
            }
        },
        modifier = modifier.testTag("offline_archive_gecko_view")
    )
}

private fun ensureUtf8MetaInHtml(html: String): String {
    if (html.isBlank()) return html
    if (Regex("(?is)<meta\\s+[^>]*charset\\s*=").containsMatchIn(html.take(4096))) {
        return html.replace(
            Regex("(?is)(<meta\\s+[^>]*charset\\s*=\\s*[\"']?)([A-Za-z0-9._-]+)"),
            "$1utf-8"
        )
    }
    val headMatch = Regex("(?is)<head[^>]*>").find(html)
    return if (headMatch != null) {
        val idx = headMatch.range.last + 1
        html.substring(0, idx) + "<meta charset=\"utf-8\">" + html.substring(idx)
    } else {
        "<meta charset=\"utf-8\">\n$html"
    }
}

private fun detectCharsetFromHtmlPrefix(bytes: ByteArray): java.nio.charset.Charset? {
    val sampleLen = minOf(bytes.size, 4096)
    val asciiPrefix = String(bytes, 0, sampleLen, Charsets.ISO_8859_1)
    val metaCharset = Regex("(?is)<meta[^>]+charset\\s*=\\s*[\"']?([A-Za-z0-9._-]+)[\"']?").find(asciiPrefix)
        ?.groupValues?.getOrNull(1)
        ?: Regex("(?is)content\\s*=\\s*[\"'][^\"']*charset=([A-Za-z0-9._-]+)").find(asciiPrefix)
            ?.groupValues?.getOrNull(1)
        ?: Regex("(?is)<\\?xml[^>]+encoding\\s*=\\s*[\"']([A-Za-z0-9._-]+)[\"']").find(asciiPrefix)
            ?.groupValues?.getOrNull(1)
    return metaCharset?.trim()?.let { name ->
        runCatching { java.nio.charset.Charset.forName(name) }.getOrNull()
    }
}

private fun decodeBytesWithCharset(bytes: ByteArray, explicitCharset: String? = null): String {
    if (bytes.size >= 3 &&
        bytes[0] == 0xEF.toByte() &&
        bytes[1] == 0xBB.toByte() &&
        bytes[2] == 0xBF.toByte()
    ) {
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    if (bytes.size >= 2) {
        if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
    }
    val explicit = explicitCharset?.trim()?.takeIf { it.isNotBlank() }?.let {
        runCatching { java.nio.charset.Charset.forName(it) }.getOrNull()
    }
    val resolvedCharset = explicit ?: detectCharsetFromHtmlPrefix(bytes) ?: Charsets.UTF_8
    return String(bytes, resolvedCharset)
}

private fun extractHtmlFromArchiveBytes(rawBytes: ByteArray): String {
    val asciiHeaderSample = String(rawBytes, 0, minOf(rawBytes.size, 8192), Charsets.ISO_8859_1)
    val boundaryMatch = Regex("(?im)^Content-Type:\\s*multipart/[^;\\r\\n]+;[^\\r\\n]*boundary=\"?([^\"\\r\\n;]+)\"?")
        .find(asciiHeaderSample)
    if (boundaryMatch == null) {
        return decodeBytesWithCharset(rawBytes)
    }
    val latinText = String(rawBytes, Charsets.ISO_8859_1)
    val boundary = "--" + boundaryMatch.groupValues[1]
    val parts = latinText.split(boundary)
    val htmlPart = parts.firstOrNull { part ->
        part.contains("Content-Type: text/html", ignoreCase = true)
    } ?: return decodeBytesWithCharset(rawBytes)

    val normalized = htmlPart.replace("\r\n", "\n")
    val splitIndex = normalized.indexOf("\n\n")
    if (splitIndex < 0) return decodeBytesWithCharset(rawBytes)
    val headers = normalized.substring(0, splitIndex)
    val body = normalized.substring(splitIndex + 2)
    val partCharset = Regex("(?im)^Content-Type:[^\\r\\n]*charset=\"?([^\"\\r\\n;]+)\"?")
        .find(headers)
        ?.groupValues?.getOrNull(1)

    return when {
        headers.contains("Content-Transfer-Encoding: base64", ignoreCase = true) -> {
            runCatching {
                val decoded = Base64.decode(body.replace("\\s".toRegex(), ""), Base64.DEFAULT)
                decodeBytesWithCharset(decoded, partCharset)
            }.getOrDefault(body)
        }
        headers.contains("Content-Transfer-Encoding: quoted-printable", ignoreCase = true) -> {
            val qpBytes = decodeQuotedPrintableToBytes(body)
            decodeBytesWithCharset(qpBytes, partCharset)
        }
        else -> {
            decodeBytesWithCharset(body.toByteArray(Charsets.ISO_8859_1), partCharset)
        }
    }
}

private fun decodeQuotedPrintableToBytes(input: String): ByteArray {
    val unfolded = input.replace("=\n", "")
    val bytes = java.io.ByteArrayOutputStream(unfolded.length)
    var i = 0
    while (i < unfolded.length) {
        val c = unfolded[i]
        if (c == '=' && i + 2 < unfolded.length) {
            val hex = unfolded.substring(i + 1, i + 3)
            val parsed = hex.toIntOrNull(16)
            if (parsed != null) {
                bytes.write(parsed)
                i += 3
                continue
            }
        }
        bytes.write(unfolded.substring(i, i + 1).toByteArray(Charsets.ISO_8859_1))
        i++
    }
    return bytes.toByteArray()
}
