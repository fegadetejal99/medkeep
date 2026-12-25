package com.medkeep.app.data.local

import androidx.room.TypeConverter
import com.medkeep.app.model.BpContext
import com.medkeep.app.model.DocumentType
import com.medkeep.app.model.DoseEventType
import com.medkeep.app.model.DoseLogStatus
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyRole
import com.medkeep.app.model.MedicineStatus
import com.medkeep.app.model.OutboxOperation
import com.medkeep.app.model.ReminderMode
import com.medkeep.app.model.SyncStatus
import com.medkeep.app.model.TreatmentType

class MedKeepConverters {
    @TypeConverter fun fromSyncStatus(v: SyncStatus): String = v.name
    @TypeConverter fun toSyncStatus(v: String): SyncStatus = runCatching { SyncStatus.valueOf(v) }.getOrDefault(SyncStatus.PENDING)
    @TypeConverter fun fromTreatmentType(v: TreatmentType): String = v.name
    @TypeConverter fun toTreatmentType(v: String): TreatmentType = runCatching { TreatmentType.valueOf(v) }.getOrDefault(TreatmentType.REGULAR)
    @TypeConverter fun fromMedicineStatus(v: MedicineStatus): String = v.name
    @TypeConverter fun toMedicineStatus(v: String): MedicineStatus = runCatching { MedicineStatus.valueOf(v) }.getOrDefault(MedicineStatus.ACTIVE)
    @TypeConverter fun fromReminderMode(v: ReminderMode): String = v.name
    @TypeConverter fun toReminderMode(v: String): ReminderMode = runCatching { ReminderMode.valueOf(v) }.getOrDefault(ReminderMode.NOTIFICATION)
    @TypeConverter fun fromFamilyRole(v: FamilyRole): String = v.name
    @TypeConverter fun toFamilyRole(v: String): FamilyRole = runCatching { FamilyRole.valueOf(v) }.getOrDefault(FamilyRole.MEMBER)
    @TypeConverter fun fromDocumentType(v: DocumentType): String = v.name
    @TypeConverter fun toDocumentType(v: String): DocumentType = runCatching { DocumentType.valueOf(v) }.getOrDefault(DocumentType.OTHER)
    @TypeConverter fun fromDoseSlot(v: DoseSlot): String = v.name
    @TypeConverter fun toDoseSlot(v: String): DoseSlot = DoseSlot.parseList(v).firstOrNull() ?: DoseSlot.MORNING
    @TypeConverter fun fromDoseLogStatus(v: DoseLogStatus): String = v.name
    @TypeConverter fun toDoseLogStatus(v: String): DoseLogStatus = runCatching { DoseLogStatus.valueOf(v) }.getOrDefault(DoseLogStatus.CONFIRMED)
    @TypeConverter fun fromDoseEventType(v: DoseEventType): String = v.name
    @TypeConverter fun toDoseEventType(v: String): DoseEventType = runCatching { DoseEventType.valueOf(v) }.getOrDefault(DoseEventType.CONFIRMED)
    @TypeConverter fun fromBpContext(v: BpContext): String = v.name
    @TypeConverter fun toBpContext(v: String): BpContext = runCatching { BpContext.valueOf(v) }.getOrDefault(BpContext.RESTING)
    @TypeConverter fun fromOutboxOp(v: OutboxOperation): String = v.name
    @TypeConverter fun toOutboxOp(v: String): OutboxOperation = runCatching { OutboxOperation.valueOf(v) }.getOrDefault(OutboxOperation.UPSERT)
}
