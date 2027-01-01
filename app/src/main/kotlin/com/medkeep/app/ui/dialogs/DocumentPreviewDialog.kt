package com.medkeep.app.ui.dialogs

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.medkeep.app.data.DocumentStorage
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.theme.TealPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class PreviewDocumentRequest(
    val title: String,
    val subtitle: String = "",
    val paths: List<String>,
    val displayName: String = ""
)

enum class PreviewKind { IMAGE, PDF, UNKNOWN }

object DocumentPreviewHelper {
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif")

    fun resolvePaths(attachmentPathsCsv: String, attachmentPath: String): List<String> {
        val fromCsv = attachmentPathsCsv.split("|").map { it.trim() }.filter { it.isNotBlank() }
        return if (fromCsv.isNotEmpty()) fromCsv
        else listOfNotNull(attachmentPath.trim().takeIf { it.isNotBlank() })
    }

    fun detectKind(path: String, displayName: String = ""): PreviewKind {
        val ext = path.substringAfterLast('.', "").lowercase()
            .ifBlank { displayName.substringAfterLast('.', "").lowercase() }
        return when {
            ext == "pdf" -> PreviewKind.PDF
            ext in imageExtensions -> PreviewKind.IMAGE
            else -> PreviewKind.UNKNOWN
        }
    }

    fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int = 2048): Int {
        var sample = 1
        if (width <= 0 || height <= 0) return 1
        while (width / sample > maxEdge || height / sample > maxEdge) {
            sample *= 2
        }
        return sample
    }
}

private fun decodeOrientedBitmap(file: File, maxEdge: Int = 2048): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    val sample = DocumentPreviewHelper.calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
    val decoded = BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sample }
    ) ?: return null

    val degrees = runCatching {
        when (ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)

    if (degrees == 0f) return decoded
    val matrix = Matrix().apply { postRotate(degrees) }
    return runCatching {
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()
        rotated
    }.getOrDefault(decoded)
}

@Composable
fun DocumentPreviewDialog(
    request: PreviewDocumentRequest,
    onDismiss: () -> Unit,
    onOpenExternal: (String) -> Unit
) {
    val context = LocalContext.current
    val paths = remember(request) { request.paths.filter { it.isNotBlank() } }
    var fileIndex by remember(request) { mutableIntStateOf(0) }
    var pdfPageIndex by remember(fileIndex, request) { mutableIntStateOf(0) }
    var pdfPageCount by remember(fileIndex, request) { mutableIntStateOf(1) }

    val activePath = paths.getOrNull(fileIndex).orEmpty()
    val activeFile = remember(activePath) { File(activePath) }
    val kind = remember(activePath, request.displayName) {
        DocumentPreviewHelper.detectKind(activePath, request.displayName)
    }

    // Hold PdfRenderer safely when viewing a PDF
    var pdfHandle by remember(activePath, kind) { mutableStateOf<Pair<ParcelFileDescriptor, PdfRenderer>?>(null) }
    var bitmap by remember(activePath, pdfPageIndex) { mutableStateOf<ImageBitmap?>(null) }
    var isLoading by remember(activePath, pdfPageIndex) { mutableStateOf(true) }
    var loadError by remember(activePath, pdfPageIndex) { mutableStateOf<String?>(null) }

    var scale by remember(activePath, pdfPageIndex) { mutableFloatStateOf(1f) }
    var offset by remember(activePath, pdfPageIndex) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    DisposableEffect(activePath, kind) {
        var opened: Pair<ParcelFileDescriptor, PdfRenderer>? = null
        if (kind == PreviewKind.PDF && activeFile.exists()) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(activeFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                opened = pfd to renderer
                pdfHandle = opened
                pdfPageCount = renderer.pageCount.coerceAtLeast(1)
            }.onFailure {
                loadError = "Unable to open this PDF inside the app."
                isLoading = false
            }
        }
        onDispose {
            opened?.let { (pfd, renderer) ->
                runCatching { renderer.close() }
                runCatching { pfd.close() }
            }
            if (pdfHandle === opened) pdfHandle = null
        }
    }

    LaunchedEffect(activePath, kind, pdfPageIndex, pdfHandle) {
        isLoading = true
        loadError = null
        bitmap = null
        if (activePath.isBlank() || !activeFile.exists()) {
            loadError = "Attachment file not found on this device."
            isLoading = false
            return@LaunchedEffect
        }
        when (kind) {
            PreviewKind.IMAGE -> {
                val img = withContext(Dispatchers.IO) {
                    runCatching { decodeOrientedBitmap(activeFile)?.asImageBitmap() }.getOrNull()
                }
                if (img != null) {
                    bitmap = img
                } else {
                    loadError = "Could not decode this image."
                }
                isLoading = false
            }
            PreviewKind.PDF -> {
                val handle = pdfHandle ?: return@LaunchedEffect
                val rendered = withContext(Dispatchers.IO) {
                    runCatching {
                        val renderer = handle.second
                        val safeIdx = pdfPageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                        renderer.openPage(safeIdx).use { page ->
                            val targetW = (page.width * 2).coerceIn(720, 1800)
                            val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW).toInt()
                                .coerceIn(720, 2600)
                            val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            Canvas(out).drawColor(AndroidColor.WHITE)
                            page.render(out, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            out.asImageBitmap()
                        }
                    }.getOrNull()
                }
                if (rendered != null) {
                    bitmap = rendered
                } else {
                    loadError = "Could not render this PDF page."
                }
                isLoading = false
            }
            PreviewKind.UNKNOWN -> {
                loadError = "Preview isn't supported for this file type."
                isLoading = false
            }
        }
    }

    val totalPages = if (kind == PreviewKind.PDF) pdfPageCount else paths.size.coerceAtLeast(1)
    val currentPageNumber = if (kind == PreviewKind.PDF) (pdfPageIndex + 1) else (fileIndex + 1)
    val canPrev = if (kind == PreviewKind.PDF) pdfPageIndex > 0 else fileIndex > 0
    val canNext = if (kind == PreviewKind.PDF) pdfPageIndex < pdfPageCount - 1 else fileIndex < paths.lastIndex

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B1220))
        ) {
            // Zoomable content canvas
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerSize = it }
                    .pointerInput(activePath, pdfPageIndex) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            }
                        )
                    }
                    .pointerInput(activePath, pdfPageIndex, containerSize) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            if (newScale <= 1.01f) {
                                offset = Offset.Zero
                            } else {
                                val maxX = (containerSize.width * (newScale - 1f)) / 2f
                                val maxY = (containerSize.height * (newScale - 1f)) / 2f
                                offset = Offset(
                                    x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                                )
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                when {
                    isLoading -> CircularProgressIndicator(color = Color.White, modifier = Modifier.size(36.dp))
                    bitmap != null -> Image(
                        bitmap = bitmap!!,
                        contentDescription = request.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 72.dp, horizontal = 8.dp)
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                    )
                    else -> Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF1E293B),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = loadError ?: "Unable to preview document.",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (activePath.isNotBlank()) {
                                Button(
                                    onClick = { onOpenExternal(activePath) },
                                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Open externally")
                                }
                            }
                        }
                    }
                }
            }

            // Top translucent toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xCC0B1220))
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(MedIcons.ArrowBack, contentDescription = "Close preview", tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = request.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildList {
                        if (request.subtitle.isNotBlank()) add(request.subtitle)
                        add(if (kind == PreviewKind.PDF) "PDF · Page $currentPageNumber/$totalPages" else if (totalPages > 1) "Page $currentPageNumber/$totalPages" else "Image")
                    }.joinToString(" · ")
                    Text(
                        text = meta,
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (activeFile.exists()) {
                    TextButton(
                        onClick = {
                            val mime = if (kind == PreviewKind.PDF) "application/pdf" else "image/*"
                            runCatching {
                                context.startActivity(
                                    DocumentStorage.createShareFileIntent(context, activeFile, mime, "Share ${request.title}")
                                )
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Share", color = Color(0xFF5EEAD4), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    TextButton(
                        onClick = { onOpenExternal(activePath) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Open", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }

            // Bottom page/zoom bar
            if (totalPages > 1 || scale > 1.15f) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xE61E293B),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (totalPages > 1) {
                            OutlinedButton(
                                onClick = {
                                    if (kind == PreviewKind.PDF) pdfPageIndex-- else fileIndex--
                                },
                                enabled = canPrev,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = if (canPrev) 0.35f else 0.12f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) { Text("Prev", color = if (canPrev) Color.White else Color.Gray, fontSize = 12.sp) }
                            Text(
                                text = "$currentPageNumber / $totalPages",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                            OutlinedButton(
                                onClick = {
                                    if (kind == PreviewKind.PDF) pdfPageIndex++ else fileIndex++
                                },
                                enabled = canNext,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = if (canNext) 0.35f else 0.12f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) { Text("Next", color = if (canNext) Color.White else Color.Gray, fontSize = 12.sp) }
                        }
                        if (scale > 1.15f) {
                            if (totalPages > 1) Spacer(Modifier.size(2.dp))
                            TextButton(
                                onClick = { scale = 1f; offset = Offset.Zero },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("Reset", color = Color(0xFF5EEAD4), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
