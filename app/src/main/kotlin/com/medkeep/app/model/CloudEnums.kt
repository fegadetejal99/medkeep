package com.medkeep.app.model

enum class SyncStatus { SYNCED, PENDING, CONFLICT }

enum class TreatmentType(val label: String) {
    REGULAR("Regular"),
    TEMPORARY("Temporary"),
    PRN("As Needed"),
    ONE_TIME("One-Time")
}

enum class MedicineStatus(val label: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    COMPLETED("Completed")
}

enum class ReminderMode(val label: String) {
    NOTIFICATION("Notification"),
    ALARM("Alarm"),
    NOTIFICATION_AND_ALARM("Notification + Alarm")
}

enum class FamilyRole { OWNER, MEMBER }

enum class DocumentType(val label: String) {
    PRESCRIPTION("Prescription"),
    LAB_REPORT("Lab Report"),
    OTHER("Other")
}

enum class DoseLogStatus { CONFIRMED, UNDONE }

enum class DoseEventType { CONFIRMED, CONFLICT, UNDONE, SKIPPED, SNOOZED }

enum class BpContext(val label: String) {
    RESTING("Resting"),
    MORNING("Morning"),
    EVENING("Evening"),
    AFTER_MEDICATION("After Meds"),
    EXERCISE("Exercise"),
    CLINIC("Clinic"),
    OTHER("Other")
}

enum class OutboxOperation { UPSERT, DELETE, RECORD_DOSE, UNDO_DOSE, UPLOAD_DOC, DELETE_DOC }
