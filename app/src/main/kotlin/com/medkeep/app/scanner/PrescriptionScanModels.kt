package com.medkeep.app.scanner

import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.TreatmentType
import java.util.UUID

enum class ConfidenceLevel(val label: String) {
    HIGH("High confidence"),
    MEDIUM("Medium confidence"),
    LOW("Low confidence")
}

enum class VerificationStatus(val label: String) {
    VERIFIED("Verified"),
    NEEDS_VERIFICATION("Needs verification"),
    USER_EDITED("Edited")
}

data class ExtractedField<T>(
    val value: T,
    val confidence: ConfidenceLevel,
    val sourceText: String = "",
    val verificationStatus: VerificationStatus = VerificationStatus.NEEDS_VERIFICATION,
    val isMissing: Boolean = false
) {
    fun withUserEdit(newValue: T): ExtractedField<T> = copy(
        value = newValue,
        confidence = ConfidenceLevel.HIGH,
        verificationStatus = VerificationStatus.USER_EDITED,
        isMissing = when (newValue) {
            is String -> newValue.isBlank()
            is Collection<*> -> newValue.isEmpty()
            else -> false
        }
    )

    val needsAttention: Boolean
        get() = verificationStatus == VerificationStatus.NEEDS_VERIFICATION ||
            confidence == ConfidenceLevel.LOW ||
            isMissing
}

enum class DuplicateResolution {
    ASK,
    CREATE_NEW,
    UPDATE_EXISTING
}

data class DuplicateMedicineMatch(
    val existingMedicine: Medicine,
    val reason: String
)

data class ExtractedMedicineDraft(
    val localId: String = UUID.randomUUID().toString(),
    val name: ExtractedField<String>,
    val strength: ExtractedField<String>,
    val form: ExtractedField<String>,
    val doseAmount: ExtractedField<String>,
    val doseUnit: ExtractedField<String>,
    val frequencyText: ExtractedField<String>,
    val timeSlots: ExtractedField<List<DoseSlot>>,
    val foodInstruction: ExtractedField<String>,
    val durationDays: ExtractedField<String>,
    val startDateIso: ExtractedField<String>,
    val endDateIso: ExtractedField<String>,
    val quantity: ExtractedField<String>,
    val additionalInstructions: ExtractedField<String>,
    val treatmentType: TreatmentType = TreatmentType.REGULAR,
    val rawLineText: String = "",
    val included: Boolean = true,
    val duplicateMatch: DuplicateMedicineMatch? = null,
    val productJson: String = "",
    val duplicateResolution: DuplicateResolution = DuplicateResolution.ASK
) {
    val hasLowConfidence: Boolean
        get() = name.needsAttention ||
            doseAmount.confidence == ConfidenceLevel.LOW ||
            timeSlots.needsAttention ||
            name.value.equals("Needs verification", ignoreCase = true)
}

data class ExtractedPrescriptionDraft(
    val patientName: ExtractedField<String>,
    val doctorName: ExtractedField<String>,
    val doctorRegNo: ExtractedField<String>,
    val clinicName: ExtractedField<String>,
    val prescriptionDateIso: ExtractedField<String>,
    val diagnosis: ExtractedField<String>,
    val followUpDateIso: ExtractedField<String>,
    val additionalInstructions: ExtractedField<String>,
    val medicines: List<ExtractedMedicineDraft>,
    val rawOcrText: String,
    val pageTexts: List<String> = emptyList(),
    val overallConfidence: ConfidenceLevel = ConfidenceLevel.MEDIUM,
    val warnings: List<String> = emptyList(),
    val isHandwrittenSuspected: Boolean = false
)

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val isFullImage: Boolean
        get() = left <= 0.01f && top <= 0.01f && right >= 0.99f && bottom >= 0.99f
}

data class ImageQualityReport(
    val width: Int,
    val height: Int,
    val brightnessMean: Double,
    val sharpnessScore: Double,
    val isLowResolution: Boolean,
    val isTooDark: Boolean,
    val isTooBright: Boolean,
    val isBlurry: Boolean,
    val warnings: List<String>
) {
    val hasIssues: Boolean
        get() = isLowResolution || isTooDark || isTooBright || isBlurry
}

data class ScannedSourcePage(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val localFilePath: String,
    val isPdf: Boolean,
    val pageCount: Int = 1,
    val rotationDegrees: Int = 0,
    val cropRect: NormalizedCropRect = NormalizedCropRect(),
    val qualityReport: ImageQualityReport? = null
)
