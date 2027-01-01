package com.medkeep.app.model

enum class Relationship(val label: String) {
    SELF("Self"),
    MOTHER("Mother"),
    FATHER("Father"),
    SPOUSE("Spouse"),
    CHILD("Child"),
    OTHER("Other");

    companion object {
        fun fromStored(value: String): Relationship =
            entries.firstOrNull { it.name == value || it.label.equals(value, ignoreCase = true) } ?: OTHER
    }
}

enum class BloodGroup(val label: String) {
    UNKNOWN("Unknown"),
    O_POS("O+"),
    O_NEG("O-"),
    A_POS("A+"),
    A_NEG("A-"),
    B_POS("B+"),
    B_NEG("B-"),
    AB_POS("AB+"),
    AB_NEG("AB-");

    companion object {
        fun fromStored(value: String): BloodGroup =
            entries.firstOrNull { it.label == value || it.name == value } ?: UNKNOWN
    }
}

enum class DoseSlot(val label: String, val timeHint: String) {
    MORNING("Morning", "7:00 – 10:00 AM"),
    AFTERNOON("Afternoon", "12:00 – 3:00 PM"),
    EVENING("Evening", "5:00 – 7:00 PM"),
    NIGHT("Night", "8:30 – 10:30 PM"),
    AS_NEEDED("As Needed", "When required");

    companion object {
        fun parseList(csv: String): List<DoseSlot> =
            csv.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .mapNotNull { token -> entries.firstOrNull { it.name == token } }

        fun toCsv(slots: Collection<DoseSlot>): String =
            entries.filter { it in slots }.joinToString(",") { it.name }
    }
}

enum class StockStatus {
    OK,
    LOW,
    CRITICAL,
    EMPTY
}

enum class VaccineStatus(val label: String) {
    COMPLETED("Completed"),
    UPCOMING("Upcoming"),
    DUE_SOON("Due Soon"),
    OVERDUE("Overdue")
}

data class FamilyMember(
    val id: Long = 0,
    val name: String,
    val relationship: Relationship = Relationship.SELF,
    val age: Int? = null,
    val bloodGroup: BloodGroup = BloodGroup.UNKNOWN,
    val allergies: String = "",
    val chronicConditions: String = "",
    val primaryDoctor: String = "",
    val doctorPhone: String = "",
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val notes: String = ""
)

data class Medicine(
    val id: Long = 0,
    val memberId: Long,
    val name: String,
    val strength: String = "",
    val form: String = "Tablet",
    val doseAmount: Double = 1.0,
    val unit: String = "tablets",
    val slots: List<DoseSlot> = listOf(DoseSlot.MORNING),
    val instructions: String = "After food",
    val stockCount: Double = 0.0,
    val refillThreshold: Double = 0.0,
    val prescribedBy: String = "",
    val active: Boolean = true,
    val notes: String = "",
    val treatmentType: TreatmentType = TreatmentType.REGULAR,
    val startDateIso: String = "",
    val endDateIso: String = "",
    val sourcePrescriptionId: Long? = null,
    val productJson: String = "",
    val symptoms: String = "",
    val purpose: String = "",
    val diagnosis: String = "",
    val origin: String = "",
    val completedOn: String = "",
    val archivedOn: String = ""
) {
    fun courseStatus(date: String = java.time.LocalDate.now().toString()) = when {
        archivedOn.isNotBlank() && date >= archivedOn -> "Archived"
        completedOn.isNotBlank() && date >= completedOn -> "Completed"
        endDateIso.isNotBlank() && date > endDateIso -> "Completed"
        !active -> "Paused"
        startDateIso.isNotBlank() && date < startDateIso -> "Upcoming"
        else -> "Active"
    }
    fun current(date: String = java.time.LocalDate.now().toString()) = courseStatus(date) == "Active"
}

enum class CaregiverRole(val label: String) {
    OWNER("Owner"),
    CO_CAREGIVER("Co-Caregiver"),
    HELPER("Helper");

    companion object {
        fun fromStored(value: String): CaregiverRole =
            entries.firstOrNull { it.name == value || it.label.equals(value, ignoreCase = true) } ?: CO_CAREGIVER
    }
}

data class Caregiver(
    val id: Long = 0,
    val name: String,
    val role: CaregiverRole = CaregiverRole.CO_CAREGIVER,
    val phone: String = "",
    val email: String = "",
    val assignedMemberIds: Set<Long> = emptySet(), // empty = all family members
    val active: Boolean = true
)

data class DoseLog(
    val id: Long = 0,
    val medicineId: Long,
    val memberId: Long,
    val dateIso: String,
    val slot: DoseSlot,
    val doseAmount: Double,
    val takenAtEpochMs: Long,
    val takenByName: String = "",
    val deducted: Double? = null
)

data class Prescription(
    val id: Long = 0,
    val memberId: Long,
    val doctorName: String,
    val clinicName: String = "",
    val dateIso: String,
    val diagnosis: String = "",
    val notes: String = "",
    val attachmentPath: String = "",
    val attachmentName: String = "",
    val doctorRegNo: String = "",
    val followUpDateIso: String = "",
    val ocrRawText: String = "",
    val ocrConfidenceSummary: String = "",
    val attachmentPathsCsv: String = ""
)

data class LabReport(
    val id: Long = 0,
    val memberId: Long,
    val testName: String,
    val labName: String = "",
    val dateIso: String,
    val keyFindings: String = "",
    val attachmentPath: String = "",
    val attachmentName: String = ""
)

data class Vaccination(
    val id: Long = 0,
    val memberId: Long,
    val vaccineName: String,
    val doseLabel: String = "Dose 1",
    val givenDateIso: String,
    val nextDueDateIso: String = "",
    val facility: String = "",
    val notes: String = ""
)

data class StockTransaction(
    val id: Long = 0,
    val medicineId: Long,
    val memberId: Long,
    val deltaAmount: Double,
    val balanceAfter: Double,
    val reason: String,
    val actorName: String = "",
    val createdAtMs: Long
)

enum class AppTab(val label: String) {
    TODAY("Today"),
    MEDS("Meds"),
    RECORDS("Records"),
    EMERGENCY("Emergency")
}

enum class RecordFilter(val label: String) {
    PRESCRIPTIONS("Prescriptions"),
    LAB_REPORTS("Lab Reports"),
    VACCINES("Vaccines"),
    BP("BP"),
    REPORTS("Reports")
}
