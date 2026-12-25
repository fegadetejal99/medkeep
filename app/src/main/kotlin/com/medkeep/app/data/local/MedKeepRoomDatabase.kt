package com.medkeep.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        FamilyEntity::class,
        FamilyMemberEntity::class,
        PatientEntity::class,
        EmergencyInfoEntity::class,
        MedicineEntity::class,
        DoseLogEntity::class,
        DoseEventEntity::class,
        BpReadingEntity::class,
        VaccinationEntity::class,
        DocumentEntity::class,
        ActivityLogEntity::class,
        SyncOutboxEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(MedKeepConverters::class)
abstract class MedKeepRoomDatabase : RoomDatabase() {
    abstract fun medKeepDao(): MedKeepDao
    abstract fun syncOutboxDao(): SyncOutboxDao

    companion object {
        @Volatile private var instance: MedKeepRoomDatabase? = null

        fun getInstance(context: Context): MedKeepRoomDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MedKeepRoomDatabase::class.java,
                    "medkeep_cloud.db"
                ).build().also { instance = it }
            }
    }
}
