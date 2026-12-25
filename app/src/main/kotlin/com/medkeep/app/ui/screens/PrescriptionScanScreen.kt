package com.medkeep.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.medkeep.app.data.DocumentStorage
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.TreatmentType
import com.medkeep.app.scanner.ConfidenceLevel
import com.medkeep.app.scanner.DuplicateResolution
import com.medkeep.app.scanner.ExtractedField
import com.medkeep.app.scanner.ExtractedMedicineDraft
import com.medkeep.app.scanner.ExtractedPrescriptionDraft
import com.medkeep.app.scanner.ImageQualityAnalyzer
import com.medkeep.app.scanner.NormalizedCropRect
import com.medkeep.app.scanner.PrescriptionOcrEngine
import com.medkeep.app.scanner.PrescriptionParser
import com.medkeep.app.scanner.ScannedSourcePage
import com.medkeep.app.scanner.VerificationStatus
import com.medkeep.app.ui.components.MedIcons
import com.medkeep.app.ui.theme.AmberWarning
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.RedAlert
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceCanvas
import com.medkeep.app.ui.theme.SurfaceCard
import com.medkeep.app.ui.theme.TealContainer
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.UUID

private enum class ScanStage {
    UPLOAD,
    PROCESSING,
    REVIEW
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrescriptionScanScreen(
    member: FamilyMember,
    existingMedicines: List<Medicine>,
    onBack: () -> Unit,
    onSaveApproved: (
        pages: List<ScannedSourcePage>,
        draft: ExtractedPrescriptionDraft,
        createMedicinesAndReminders: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var stage by remember { mutableStateOf(ScanStage.UPLOAD) }
    var pages by remember { mutableStateOf<List<ScannedSourcePage>>(emptyList()) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    var processingLabel by remember { mutableStateOf("Preparing document…") }
    var processingProgress by remember { mutableFloatStateOf(0f) }
    var extractionError by remember { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    var draft by remember { mutableStateOf<ExtractedPrescriptionDraft?>(null) }
    var showOriginalPreviewDialog by remember { mutableStateOf(false) }
    var showRawOcrDialog by remember { mutableStateOf(false) }
    var cropEditingPage by remember { mutableStateOf<ScannedSourcePage?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    BackHandler {
        when (stage) {
            ScanStage.PROCESSING -> {
                activeJob?.cancel()
                activeJob = null
                stage = ScanStage.UPLOAD
            }
            ScanStage.REVIEW -> stage = ScanStage.UPLOAD
            ScanStage.UPLOAD -> onBack()
        }
    }

    fun importDocumentUri(uri: Uri, forcePdf: Boolean = false) {
        scope.launch {
            val imported = withContext(Dispatchers.IO) {
                val stored = DocumentStorage.importFromUri(context, uri) ?: return@withContext null
                val isPdf = forcePdf || stored.displayName.endsWith(".pdf", true) || stored.path.endsWith(".pdf", true)
                var pageCount = 1
                var quality = null as com.medkeep.app.scanner.ImageQualityReport?
                if (isPdf) {
                    runCatching {
                        ParcelFileDescriptor.open(File(stored.path), ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                            PdfRenderer(pfd).use { renderer -> pageCount = renderer.pageCount.coerceAtLeast(1) }
                        }
                    }
                } else {
                    val bmp = ImageQualityAnalyzer.loadBitmapForOcr(stored.path, maxDimension = 1024)
                    if (bmp != null) {
                        quality = ImageQualityAnalyzer.analyzeBitmap(bmp)
                        bmp.recycle()
                    }
                }
                ScannedSourcePage(
                    displayName = stored.displayName,
                    localFilePath = stored.path,
                    isPdf = isPdf,
                    pageCount = pageCount,
                    qualityReport = quality
                )
            }
            if (imported != null) {
                pages = pages + imported
                extractionError = null
            } else {
                extractionError = "Could not read the selected file."
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            val uri = Uri.fromFile(file)
            importDocumentUri(uri, forcePdf = false)
        }
        pendingCameraFile = null
        pendingCameraUri = null
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { uri -> importDocumentUri(uri, forcePdf = false) }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importDocumentUri(uri, forcePdf = true)
    }

    fun startExtraction() {
        if (pages.isEmpty()) return
        extractionError = null
        stage = ScanStage.PROCESSING
        processingProgress = 0.05f
        processingLabel = "Starting on-device OCR…"
        val currentPages = pages
        activeJob = scope.launch {
            try {
                val ocr = PrescriptionOcrEngine.extractFromPages(currentPages) { label, progress ->
                    processingLabel = label
                    processingProgress = progress
                }
                val parsed = withContext(Dispatchers.Default) {
                    val initial = PrescriptionParser.parse(
                        rawText = ocr.combinedText,
                        pageTexts = ocr.pageTexts,
                        imageWarnings = ocr.qualityWarnings
                    )
                    initial.copy(
                        medicines = PrescriptionParser.detectDuplicates(
                            drafts = initial.medicines,
                            existingMedicines = existingMedicines
                        )
                    )
                }
                draft = parsed
                stage = ScanStage.REVIEW
            } catch (_: CancellationException) {
                stage = ScanStage.UPLOAD
            } catch (t: Throwable) {
                extractionError = t.message ?: "Failed to process prescription. Your uploaded files are safe."
                stage = ScanStage.UPLOAD
            } finally {
                activeJob = null
            }
        }
    }

    fun openManualReviewWithAttachments() {
        val emptyField = com.medkeep.app.scanner.ExtractedField(
            value = "",
            confidence = ConfidenceLevel.LOW,
            sourceText = "",
            verificationStatus = VerificationStatus.NEEDS_VERIFICATION,
            isMissing = true
        )
        draft = ExtractedPrescriptionDraft(
            patientName = emptyField,
            doctorName = emptyField,
            doctorRegNo = emptyField,
            clinicName = emptyField,
            prescriptionDateIso = emptyField.copy(value = LocalDate.now().toString(), isMissing = false),
            diagnosis = emptyField,
            followUpDateIso = emptyField,
            additionalInstructions = emptyField,
            medicines = emptyList(),
            rawOcrText = "",
            overallConfidence = ConfidenceLevel.LOW,
            warnings = listOf("Manual entry mode — original attachment preserved.")
        )
        stage = ScanStage.REVIEW
    }

    Scaffold(
        containerColor = SurfaceCanvas,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = when (stage) {
                                ScanStage.UPLOAD -> "Scan Prescription"
                                ScanStage.PROCESSING -> "Processing Prescription"
                                ScanStage.REVIEW -> "Review Extracted Details"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = SlateInk
                        )
                        Text(
                            text = "For ${member.name} • On-device private OCR",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        when (stage) {
                            ScanStage.PROCESSING -> {
                                activeJob?.cancel()
                                activeJob = null
                                stage = ScanStage.UPLOAD
                            }
                            ScanStage.REVIEW -> stage = ScanStage.UPLOAD
                            ScanStage.UPLOAD -> onBack()
                        }
                    }) {
                        Icon(MedIcons.Cross, contentDescription = "Back", tint = SlateInk)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceCard)
            )
        }
    ) { innerPadding ->
        when (stage) {
            ScanStage.UPLOAD -> {
                UploadStageContent(
                    modifier = Modifier.padding(innerPadding),
                    pages = pages,
                    error = extractionError,
                    onCameraClick = {
                        val dir = File(context.cacheDir, "scan_captures").apply { mkdirs() }
                        val photoFile = File(dir, "rx_${UUID.randomUUID()}.jpg")
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
                        pendingCameraFile = photoFile
                        pendingCameraUri = uri
                        cameraLauncher.launch(uri)
                    },
                    onGalleryClick = { galleryLauncher.launch(arrayOf("image/*")) },
                    onPdfClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                    onRotatePage = { pageId ->
                        pages = pages.map {
                            if (it.id == pageId) it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) else it
                        }
                    },
                    onCropPage = { cropEditingPage = it },
                    onRemovePage = { pageId ->
                        pages = pages.filterNot { it.id == pageId }
                    },
                    onExtractClick = { startExtraction() },
                    onManualWithAttachmentClick = { openManualReviewWithAttachments() }
                )
            }

            ScanStage.PROCESSING -> {
                ProcessingStageContent(
                    modifier = Modifier.padding(innerPadding),
                    label = processingLabel,
                    progress = processingProgress,
                    onCancel = {
                        activeJob?.cancel()
                        activeJob = null
                        stage = ScanStage.UPLOAD
                    }
                )
            }

            ScanStage.REVIEW -> {
                val currentDraft = draft
                if (currentDraft != null) {
                    ReviewStageContent(
                        modifier = Modifier.padding(innerPadding),
                        member = member,
                        pages = pages,
                        draft = currentDraft,
                        validationError = validationError,
                        onUpdateDraft = { updated ->
                            validationError = null
                            draft = updated.copy(
                                medicines = PrescriptionParser.detectDuplicates(updated.medicines, existingMedicines)
                            )
                        },
                        onViewOriginal = { showOriginalPreviewDialog = true },
                        onViewRawOcr = { showRawOcrDialog = true },
                        onSaveRxOnly = {
                            if (currentDraft.doctorName.value.isBlank()) {
                                validationError = "Please enter the doctor name before saving."
                                return@ReviewStageContent
                            }
                            onSaveApproved(pages, currentDraft, false)
                        },
                        onApproveAndCreate = {
                            if (currentDraft.doctorName.value.isBlank()) {
                                validationError = "Please enter the doctor name before saving."
                                return@ReviewStageContent
                            }
                            val includedMeds = currentDraft.medicines.filter { it.included }
                            val unnamed = includedMeds.firstOrNull {
                                it.name.value.isBlank() || it.name.value.equals("Needs verification", ignoreCase = true)
                            }
                            if (unnamed != null) {
                                validationError = "Please verify or remove medicines marked \"Needs verification\"."
                                return@ReviewStageContent
                            }
                            val unresolvedDup = includedMeds.firstOrNull {
                                it.duplicateMatch != null && it.duplicateResolution == DuplicateResolution.ASK
                            }
                            if (unresolvedDup != null) {
                                validationError = "Please choose \"Update Existing\" or \"Create Separate\" for ${unresolvedDup.name.value}."
                                return@ReviewStageContent
                            }
                            onSaveApproved(pages, currentDraft, true)
                        }
                    )
                }
            }
        }
    }

    cropEditingPage?.let { editing ->
        CropAdjustDialog(
            page = editing,
            onDismiss = { cropEditingPage = null },
            onApply = { newCrop ->
                pages = pages.map { if (it.id == editing.id) it.copy(cropRect = newCrop) else it }
                cropEditingPage = null
            }
        )
    }

    if (showOriginalPreviewDialog) {
        OriginalDocumentsPreviewDialog(
            pages = pages,
            onDismiss = { showOriginalPreviewDialog = false }
        )
    }

    if (showRawOcrDialog && draft != null) {
        AlertDialog(
            onDismissRequest = { showRawOcrDialog = false },
            title = { Text("Original OCR Text") },
            text = {
                Column(modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        text = draft!!.rawOcrText.ifBlank { "No text was extracted by OCR." },
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateInk
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showRawOcrDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun UploadStageContent(
    modifier: Modifier = Modifier,
    pages: List<ScannedSourcePage>,
    error: String?,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onPdfClick: () -> Unit,
    onRotatePage: (String) -> Unit,
    onCropPage: (ScannedSourcePage) -> Unit,
    onRemovePage: (String) -> Unit,
    onExtractClick: () -> Unit,
    onManualWithAttachmentClick: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = TealSoft,
                border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("On-Device Private Prescription Scanner", style = MaterialTheme.typography.titleSmall, color = TealDark)
                    Text(
                        "Capture or upload a prescription photo or PDF (multi-page supported). Everything is scanned locally on your phone, and you review every field before saving.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateInk
                    )
                }
            }
        }

        if (error != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RedAlert.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = RedAlert,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCameraClick,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 8.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(MedIcons.Plus, contentDescription = null, tint = TealPrimary)
                        Text("Camera", maxLines = 1, softWrap = false)
                    }
                }
                OutlinedButton(
                    onClick = onGalleryClick,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 8.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(MedIcons.Folder, contentDescription = null, tint = TealPrimary)
                        Text("Gallery", maxLines = 1, softWrap = false)
                    }
                }
                OutlinedButton(
                    onClick = onPdfClick,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 8.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(MedIcons.Folder, contentDescription = null, tint = TealPrimary)
                        Text("PDF", maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        if (pages.isNotEmpty()) {
            item {
                Text(
                    text = "Uploaded Pages (${pages.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = SlateInk
                )
            }
            itemsIndexed(pages, key = { _, p -> p.id }) { index, page ->
                PagePreviewCard(
                    index = index,
                    page = page,
                    onRotate = { onRotatePage(page.id) },
                    onCrop = { onCropPage(page) },
                    onRemove = { onRemovePage(page.id) }
                )
            }
            item {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onExtractClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary)
                ) {
                    Text("Scan & Extract Details", modifier = Modifier.padding(vertical = 4.dp))
                }
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onManualWithAttachmentClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Skip OCR & Enter Details Manually")
                }
            }
        }
    }
}

@Composable
private fun PagePreviewCard(
    index: Int,
    page: ScannedSourcePage,
    onRotate: () -> Unit,
    onCrop: () -> Unit,
    onRemove: () -> Unit
) {
    val thumb by produceState<ImageBitmap?>(initialValue = null, page.localFilePath, page.rotationDegrees, page.cropRect) {
        value = withContext(Dispatchers.IO) {
            renderPageThumbnail(page)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!,
                        contentDescription = page.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(TealSoft)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(TealSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(MedIcons.Folder, contentDescription = null, tint = TealDark)
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${index + 1}. ${page.displayName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = SlateInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (page.isPdf) "PDF • ${page.pageCount} page(s)" else "Image • Rotated ${page.rotationDegrees}°",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    val qr = page.qualityReport
                    if (qr != null) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (qr.hasIssues) AmberWarning.copy(alpha = 0.14f) else GreenOk.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = if (qr.hasIssues) qr.warnings.first() else "Good clarity (${qr.width}×${qr.height})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (qr.hasIssues) AmberWarning else GreenOk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!page.isPdf) {
                    TextButton(onClick = onRotate) { Text("Rotate 90°") }
                    TextButton(onClick = onCrop) { Text(if (page.cropRect.isFullImage) "Crop" else "Crop (Active)") }
                }
                TextButton(onClick = onRemove) { Text("Remove", color = RedAlert) }
            }
        }
    }
}

@Composable
private fun ProcessingStageContent(
    modifier: Modifier = Modifier,
    label: String,
    progress: Float,
    onCancel: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Analyzing Prescription On-Device", style = MaterialTheme.typography.titleMedium, color = SlateInk)
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
            color = TealPrimary,
            trackColor = TealSoft
        )
        Spacer(Modifier.height(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = SlateMuted)
        Spacer(Modifier.height(6.dp))
        Text(
            "Your prescription images and text never leave this device.",
            style = MaterialTheme.typography.bodySmall,
            color = SlateMuted
        )
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = onCancel) {
            Text("Cancel Scan")
        }
    }
}

@Composable
private fun ReviewStageContent(
    modifier: Modifier = Modifier,
    member: FamilyMember,
    pages: List<ScannedSourcePage>,
    draft: ExtractedPrescriptionDraft,
    validationError: String?,
    onUpdateDraft: (ExtractedPrescriptionDraft) -> Unit,
    onViewOriginal: () -> Unit,
    onViewRawOcr: () -> Unit,
    onSaveRxOnly: () -> Unit,
    onApproveAndCreate: () -> Unit
) {
    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Review & Verify Before Saving", style = MaterialTheme.typography.titleSmall, color = SlateInk)
                            ConfidenceBadge(draft.overallConfidence)
                        }
                        if (draft.warnings.isNotEmpty()) {
                            draft.warnings.forEach { warning ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = AmberWarning.copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = warning,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SlateInk,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (pages.isNotEmpty()) {
                                OutlinedButton(onClick = onViewOriginal, modifier = Modifier.weight(1f)) {
                                    Text("Original (${pages.size})", maxLines = 1)
                                }
                            }
                            OutlinedButton(onClick = onViewRawOcr, modifier = Modifier.weight(1f)) {
                                Text("Raw OCR Text", maxLines = 1)
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceCard),
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Prescription & Doctor Details", style = MaterialTheme.typography.titleSmall, color = TealDark)
                        if (draft.patientName.value.isNotBlank() &&
                            !draft.patientName.value.equals(member.name, ignoreCase = true)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AmberWarning.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Extracted patient \"${draft.patientName.value}\" differs from selected member \"${member.name}\". Saving under ${member.name}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateInk,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                        ConfidenceTextField(
                            label = "Patient Name (detected)",
                            field = draft.patientName,
                            onValueChange = { onUpdateDraft(draft.copy(patientName = draft.patientName.withUserEdit(it))) }
                        )
                        ConfidenceTextField(
                            label = "Doctor Name *",
                            field = draft.doctorName,
                            onValueChange = { onUpdateDraft(draft.copy(doctorName = draft.doctorName.withUserEdit(it))) }
                        )
                        ConfidenceTextField(
                            label = "Doctor Reg. No.",
                            field = draft.doctorRegNo,
                            onValueChange = { onUpdateDraft(draft.copy(doctorRegNo = draft.doctorRegNo.withUserEdit(it))) }
                        )
                        ConfidenceTextField(
                            label = "Clinic / Hospital",
                            field = draft.clinicName,
                            onValueChange = { onUpdateDraft(draft.copy(clinicName = draft.clinicName.withUserEdit(it))) }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ConfidenceTextField(
                                label = "Date (YYYY-MM-DD)",
                                field = draft.prescriptionDateIso,
                                onValueChange = { onUpdateDraft(draft.copy(prescriptionDateIso = draft.prescriptionDateIso.withUserEdit(it))) },
                                modifier = Modifier.weight(1f)
                            )
                            ConfidenceTextField(
                                label = "Follow-up Date",
                                field = draft.followUpDateIso,
                                onValueChange = { onUpdateDraft(draft.copy(followUpDateIso = draft.followUpDateIso.withUserEdit(it))) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        ConfidenceTextField(
                            label = "Diagnosis / Reason",
                            field = draft.diagnosis,
                            onValueChange = { onUpdateDraft(draft.copy(diagnosis = draft.diagnosis.withUserEdit(it))) }
                        )
                        ConfidenceTextField(
                            label = "Additional Instructions",
                            field = draft.additionalInstructions,
                            onValueChange = { onUpdateDraft(draft.copy(additionalInstructions = draft.additionalInstructions.withUserEdit(it))) }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Extracted Medicines (${draft.medicines.count { it.included }}/${draft.medicines.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = SlateInk
                    )
                    TextButton(onClick = {
                        val blank = ExtractedField("", ConfidenceLevel.HIGH, "", VerificationStatus.USER_EDITED, isMissing = false)
                        val newMed = ExtractedMedicineDraft(
                            name = blank,
                            strength = blank,
                            form = blank.copy(value = "Tablet"),
                            doseAmount = blank.copy(value = "1"),
                            doseUnit = blank.copy(value = "tablets"),
                            frequencyText = blank,
                            timeSlots = ExtractedField(listOf(DoseSlot.MORNING), ConfidenceLevel.HIGH, "", VerificationStatus.USER_EDITED),
                            foodInstruction = blank.copy(value = "After food"),
                            durationDays = blank,
                            startDateIso = blank.copy(value = draft.prescriptionDateIso.value.ifBlank { LocalDate.now().toString() }),
                            endDateIso = blank,
                            quantity = blank,
                            additionalInstructions = blank
                        )
                        onUpdateDraft(draft.copy(medicines = draft.medicines + newMed))
                    }) {
                        Text("+ Add Medicine")
                    }
                }
            }

            itemsIndexed(draft.medicines, key = { _, m -> m.localId }) { idx, med ->
                EditableMedicineDraftCard(
                    index = idx,
                    med = med,
                    onUpdate = { updatedMed ->
                        onUpdateDraft(
                            draft.copy(medicines = draft.medicines.map { if (it.localId == updatedMed.localId) updatedMed else it })
                        )
                    },
                    onRemove = {
                        onUpdateDraft(draft.copy(medicines = draft.medicines.filterNot { it.localId == med.localId }))
                    }
                )
            }
        }

        Surface(
            color = SurfaceCard,
            tonalElevation = 3.dp,
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (validationError != null) {
                    Text(validationError, style = MaterialTheme.typography.bodySmall, color = RedAlert)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onSaveRxOnly,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Save Rx Only", maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = onApproveAndCreate,
                        modifier = Modifier.weight(1.3f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary)
                    ) {
                        Text("Approve & Save Meds", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun EditableMedicineDraftCard(
    index: Int,
    med: ExtractedMedicineDraft,
    onUpdate: (ExtractedMedicineDraft) -> Unit,
    onRemove: () -> Unit
) {
    val borderColor = when {
        med.duplicateMatch != null && med.duplicateResolution == DuplicateResolution.ASK -> AmberWarning
        med.hasLowConfidence -> AmberWarning.copy(alpha = 0.7f)
        else -> BorderSubtle
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCard),
        border = BorderStroke(if (med.hasLowConfidence) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = med.included,
                        onCheckedChange = { onUpdate(med.copy(included = it)) }
                    )
                    Text(
                        text = "Medicine #${index + 1}",
                        style = MaterialTheme.typography.titleSmall,
                        color = SlateInk
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ConfidenceBadge(if (med.hasLowConfidence) ConfidenceLevel.LOW else med.name.confidence)
                    IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                        Icon(MedIcons.Trash, contentDescription = "Remove medicine", tint = RedAlert, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (med.rawLineText.isNotBlank()) {
                Text(
                    text = "Source: \"${med.rawLineText}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (med.duplicateMatch != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AmberWarning.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Duplicate detected: ${med.duplicateMatch.reason}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = SlateInk
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = med.duplicateResolution == DuplicateResolution.UPDATE_EXISTING,
                                onClick = { onUpdate(med.copy(duplicateResolution = DuplicateResolution.UPDATE_EXISTING)) },
                                label = { Text("Update Existing") }
                            )
                            FilterChip(
                                selected = med.duplicateResolution == DuplicateResolution.CREATE_NEW,
                                onClick = { onUpdate(med.copy(duplicateResolution = DuplicateResolution.CREATE_NEW)) },
                                label = { Text("Create Separate") }
                            )
                        }
                    }
                }
            }

            ConfidenceTextField(
                label = "Medicine Name *",
                field = med.name,
                onValueChange = { onUpdate(med.copy(name = med.name.withUserEdit(it))) }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConfidenceTextField(
                    label = "Strength",
                    field = med.strength,
                    onValueChange = { onUpdate(med.copy(strength = med.strength.withUserEdit(it))) },
                    modifier = Modifier.weight(1f)
                )
                ConfidenceTextField(
                    label = "Form",
                    field = med.form,
                    onValueChange = { onUpdate(med.copy(form = med.form.withUserEdit(it))) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConfidenceTextField(
                    label = "Dose Amount",
                    field = med.doseAmount,
                    onValueChange = { onUpdate(med.copy(doseAmount = med.doseAmount.withUserEdit(it))) },
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier.weight(1f)
                )
                ConfidenceTextField(
                    label = "Unit",
                    field = med.doseUnit,
                    onValueChange = { onUpdate(med.copy(doseUnit = med.doseUnit.withUserEdit(it))) },
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = if (med.timeSlots.value.isEmpty()) "Time Slots (Needs verification)" else "Time Slots",
                style = MaterialTheme.typography.labelMedium,
                color = if (med.timeSlots.value.isEmpty()) AmberWarning else TealDark
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DoseSlot.entries.forEach { slot ->
                    val picked = slot in med.timeSlots.value
                    FilterChip(
                        selected = picked,
                        onClick = {
                            val updatedSlots = if (picked) med.timeSlots.value - slot else med.timeSlots.value + slot
                            onUpdate(med.copy(timeSlots = med.timeSlots.withUserEdit(updatedSlots)))
                        },
                        shape = RoundedCornerShape(999.dp),
                        label = { Text(slot.label, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TealContainer,
                            selectedLabelColor = TealDark
                        )
                    )
                }
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("After food", "Before food", "With meals", "Empty stomach").forEach { food ->
                    FilterChip(
                        selected = med.foodInstruction.value.equals(food, ignoreCase = true),
                        onClick = { onUpdate(med.copy(foodInstruction = med.foodInstruction.withUserEdit(food))) },
                        shape = RoundedCornerShape(999.dp),
                        label = { Text(food, maxLines = 1, softWrap = false) }
                    )
                }
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TreatmentType.entries.forEach { type ->
                    FilterChip(
                        selected = med.treatmentType == type,
                        onClick = { onUpdate(med.copy(treatmentType = type)) },
                        shape = RoundedCornerShape(999.dp),
                        label = { Text(type.label, maxLines = 1, softWrap = false) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConfidenceTextField(
                    label = "Duration (days)",
                    field = med.durationDays,
                    onValueChange = { days ->
                        val start = med.startDateIso.value.ifBlank { LocalDate.now().toString() }
                        val parsedDays = days.toIntOrNull()
                        val end = if (parsedDays != null && parsedDays > 0) {
                            runCatching { LocalDate.parse(start).plusDays((parsedDays - 1).toLong()).toString() }.getOrDefault(med.endDateIso.value)
                        } else med.endDateIso.value
                        onUpdate(
                            med.copy(
                                durationDays = med.durationDays.withUserEdit(days),
                                startDateIso = med.startDateIso.withUserEdit(start),
                                endDateIso = med.endDateIso.withUserEdit(end)
                            )
                        )
                    },
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
                ConfidenceTextField(
                    label = "Quantity",
                    field = med.quantity,
                    onValueChange = { onUpdate(med.copy(quantity = med.quantity.withUserEdit(it))) },
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConfidenceTextField(
                    label = "Start Date",
                    field = med.startDateIso,
                    onValueChange = { onUpdate(med.copy(startDateIso = med.startDateIso.withUserEdit(it))) },
                    modifier = Modifier.weight(1f)
                )
                ConfidenceTextField(
                    label = "End Date",
                    field = med.endDateIso,
                    onValueChange = { onUpdate(med.copy(endDateIso = med.endDateIso.withUserEdit(it))) },
                    modifier = Modifier.weight(1f)
                )
            }

            ConfidenceTextField(
                label = "Additional Instructions",
                field = med.additionalInstructions,
                onValueChange = { onUpdate(med.copy(additionalInstructions = med.additionalInstructions.withUserEdit(it))) }
            )
        }
    }
}

@Composable
private fun ConfidenceTextField(
    label: String,
    field: ExtractedField<String>,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    val highlight = field.confidence == ConfidenceLevel.LOW || field.verificationStatus == VerificationStatus.NEEDS_VERIFICATION
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        OutlinedTextField(
            value = field.value,
            onValueChange = onValueChange,
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingText = if (highlight && field.value.isNotBlank()) {
                { Text("Verify extracted value", color = AmberWarning) }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            singleLine = true,
            isError = field.value.equals("Needs verification", ignoreCase = true),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ConfidenceBadge(level: ConfidenceLevel) {
    val (bg, fg) = when (level) {
        ConfidenceLevel.HIGH -> GreenOk.copy(alpha = 0.14f) to GreenOk
        ConfidenceLevel.MEDIUM -> TealSoft to TealDark
        ConfidenceLevel.LOW -> AmberWarning.copy(alpha = 0.16f) to AmberWarning
    }
    Surface(shape = RoundedCornerShape(999.dp), color = bg) {
        Text(
            text = level.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun CropAdjustDialog(
    page: ScannedSourcePage,
    onDismiss: () -> Unit,
    onApply: (NormalizedCropRect) -> Unit
) {
    var top by remember(page) { mutableFloatStateOf(page.cropRect.top) }
    var bottom by remember(page) { mutableFloatStateOf(page.cropRect.bottom) }
    var left by remember(page) { mutableFloatStateOf(page.cropRect.left) }
    var right by remember(page) { mutableFloatStateOf(page.cropRect.right) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Crop OCR Area") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Trim borders to focus OCR on the prescription area. Original file stays intact.", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                Text("Top margin: ${(top * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                Slider(value = top, onValueChange = { top = it.coerceAtMost(bottom - 0.15f) }, valueRange = 0f..0.8f)
                Text("Bottom limit: ${(bottom * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                Slider(value = bottom, onValueChange = { bottom = it.coerceAtLeast(top + 0.15f) }, valueRange = 0.2f..1f)
                Text("Left margin: ${(left * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                Slider(value = left, onValueChange = { left = it.coerceAtMost(right - 0.15f) }, valueRange = 0f..0.8f)
                Text("Right limit: ${(right * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                Slider(value = right, onValueChange = { right = it.coerceAtLeast(left + 0.15f) }, valueRange = 0.2f..1f)
                TextButton(onClick = { top = 0f; bottom = 1f; left = 0f; right = 1f }) {
                    Text("Reset to Full Page")
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(NormalizedCropRect(left = left, top = top, right = right, bottom = bottom)) }) {
                Text("Apply Crop")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun OriginalDocumentsPreviewDialog(
    pages: List<ScannedSourcePage>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Original Prescription") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pages.forEachIndexed { idx, page ->
                    val preview by produceState<ImageBitmap?>(initialValue = null, page.localFilePath, page.rotationDegrees) {
                        value = withContext(Dispatchers.IO) { renderPageThumbnail(page, maxDim = 1200) }
                    }
                    Text("${idx + 1}. ${page.displayName}", style = MaterialTheme.typography.labelMedium, color = SlateInk)
                    if (preview != null) {
                        Image(
                            bitmap = preview!!,
                            contentDescription = page.displayName,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        )
                    } else {
                        Text("Preview unavailable", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

private fun renderPageThumbnail(page: ScannedSourcePage, maxDim: Int = 512): ImageBitmap? {
    val file = File(page.localFilePath)
    if (!file.exists()) return null
    return if (page.isPdf) {
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    renderer.openPage(0).use { pdfPage ->
                        val scale = (maxDim.toFloat() / maxOf(pdfPage.width, pdfPage.height)).coerceIn(0.4f, 2f)
                        val bmp = Bitmap.createBitmap(
                            (pdfPage.width * scale).toInt().coerceAtLeast(64),
                            (pdfPage.height * scale).toInt().coerceAtLeast(64),
                            Bitmap.Config.ARGB_8888
                        )
                        bmp.eraseColor(AndroidColor.WHITE)
                        pdfPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp.asImageBitmap()
                    }
                }
            }
        }.getOrNull()
    } else {
        ImageQualityAnalyzer.loadBitmapForOcr(
            filePath = file.absolutePath,
            userRotationDegrees = page.rotationDegrees,
            cropRect = page.cropRect,
            maxDimension = maxDim
        )?.asImageBitmap()
    }
}
