package com.medkeep.app.qa

import android.app.Instrumentation
import android.os.Bundle
import com.medkeep.app.data.*
import com.medkeep.app.model.*
import com.medkeep.app.notifications.SnoozeStateStore
import com.medkeep.app.pdf.EmergencyPdfGenerator
import java.time.LocalDate
import com.medkeep.app.data.cloud.CloudSyncService
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.security.PrivacyErasureManager
import kotlinx.coroutines.runBlocking
import java.io.File

class DevicePack : Instrumentation() {
    override fun onCreate(arguments: Bundle?) = start()

    override fun onStart() {
        val results = Bundle()
        fun test(name: String, block: () -> Boolean) {
            results.putString(name, runCatching { if (block()) "PASS" else "FAIL" }
                .getOrElse { "ERROR " + it.javaClass.simpleName })
        }
        try {
            val ctx = targetContext
            check(ctx.packageName == "com.medkeep.app.review")
            val doc = File(ctx.filesDir, "docs/test.txt")
            doc.parentFile!!.mkdirs()
            doc.writeText("QA only")
            SnoozeStateStore.markSnoozed(ctx, "rx_med_99", "QA", DoseSlot.MORNING, 200)
            test("erase_documents") {
                runBlocking { PrivacyErasureManager.eraseAllLocalData(ctx) }
                !doc.exists()
            }
            test("erase_snoozes") { SnoozeStateStore.getAllActiveSnoozesForDate(ctx, "QA", 100).isEmpty() }
            val db = MedKeepDatabase(ctx)
            check(db.listMembers().isEmpty())
            val now = LocalDate.now()
            val day = now.toString()
            val past = now.minusDays(1).toString()
            val future = now.plusDays(1).toString()
            val a = db.saveMember(FamilyMember(name = "QA Alpha"))
            val b = db.saveMember(FamilyMember(name = "QA Beta"))
            test("profiles") { a != b && db.listMembers().size == 2 }
            db.saveCaregiver(Caregiver(name = "QA Helper", assignedMemberIds = setOf(a)))
            test("caregiver_scope") { db.listCaregivers().single().assignedMemberIds == setOf(a) }
            val am = DoseSlot.MORNING
            fun save(m: Medicine) = m.copy(id = db.saveMedicine(m))
            fun read(m: Medicine) = db.listMedicines().single { it.id == m.id }
            val med = save(Medicine(memberId = a, name = "QA Daily", stockCount = 3.0, doseAmount = 0.5))
            test("take") { db.markDoseTaken(med, day, am, "QA Helper") && read(med).stockCount == 2.5 }
            test("duplicate") { !db.markDoseTaken(med, day, am) && read(med).stockCount == 2.5 }
            val log = db.listDoseLogsForDate(day).first()
            test("attribution") { log.takenByName == "QA Helper" }
            test("undo") { db.undoDoseLog(log) && read(med).stockCount == 3.0 }
            test("double_undo") { !db.undoDoseLog(log) && read(med).stockCount == 3.0 }
            db.refillMedicine(med.id, 10.0)
            test("refill") { read(med).stockCount == 13.0 }
            db.adjustMedicineStock(med.id, 4.0, "QA")
            test("adjust") { read(med).stockCount == 4.0 }
            for (stock in listOf(0.0, 0.25)) {
                val m = save(med.copy(id = 0, memberId = b, stockCount = stock))
                test("undo_stock_$stock") {
                    if (db.markDoseTaken(m, day, am)) db.undoDoseLog(db.listAllDoseLogs().first { it.medicineId == m.id })
                    read(m).stockCount == stock
                }
            }
            val prn = save(med.copy(id = 0, memberId = b, slots = listOf(DoseSlot.AS_NEEDED)))
            test("repeat_prn") { (1..2).all { db.markDoseTaken(prn, day, DoseSlot.AS_NEEDED) } && read(prn).stockCount == 2.0 }
            val expired = save(med.copy(id = 0, name = "QA Finished", treatmentType = TreatmentType.TEMPORARY,
                startDateIso = now.minusDays(4).toString(), endDateIso = past))
            val upcoming = save(expired.copy(id = 0, name = "QA Future", startDateIso = future, endDateIso = future))
            val paused = save(med.copy(id = 0, name = "QA Paused", active = false))
            for (m in listOf(expired, upcoming, paused)) {
                test("reject_" + m.name.substringAfter(" ")) {
                    val accepted = db.markDoseTaken(m, day, am)
                    if (accepted) db.undoDoseLog(db.listAllDoseLogs().first { it.medicineId == m.id })
                    !accepted
                }
            }
            val key = "rx_med_" + med.id
            SnoozeStateStore.markSnoozed(ctx, key, day, am, 200)
            test("snooze") { SnoozeStateStore.getAllActiveSnoozesForDate(ctx, day, 100)[med.id to am] == 200L }
            test("snooze_expiry") { SnoozeStateStore.getAllActiveSnoozesForDate(ctx, day, 200).isEmpty() }
            SnoozeStateStore.clearSnooze(ctx, key, day, am)
            db.savePrescription(Prescription(memberId = a, doctorName = "QA Doctor", dateIso = day, followUpDateIso = future))
            db.saveLabReport(LabReport(memberId = a, testName = "QA Lab", dateIso = day))
            db.saveVaccination(Vaccination(memberId = a, vaccineName = "QA Vaccine", givenDateIso = day, nextDueDateIso = future))
            val p = db.exportBackup()
            test("records") { p.prescriptions.single().followUpDateIso == future && p.labReports.single().testName == "QA Lab" && p.vaccinations.single().nextDueDateIso == future }
            test("pdf") {
                val file = EmergencyPdfGenerator.generate(ctx, p.members.first { it.id == a }, listOf(med), p.prescriptions, p.labReports, p.vaccinations)
                file.inputStream().use { String(it.readNBytes(4)) == "%PDF" }
            }
            test("reject_incomplete_json") {
                runCatching { MedKeepBackup.decodeFromJson("""{"format":"medkeep-backup"}""") }.isFailure
            }
            val longList = List(70) { med.copy(name="Example product ${it+1}", instructions=if(it<10) "Synthetic record for layout review" else "Long instruction ".repeat(10)) }
            test("archive_preserves_history") {
                val before = save(med.copy(id=0,name="Archive fixture",stockCount=0.0))
                check(db.markDoseTaken(before,past,am))
                val oldLogs = db.listAllDoseLogs()
                val stopped = save(before.copy(archivedOn=day))
                val restored = MedKeepBackup.decodeFromJson(MedKeepBackup.encodeToJson(db.exportBackup()))
                val ok = restored.medicines.first { it.id==stopped.id }.courseStatus(day)=="Archived" &&
                    !read(stopped).current(day) && read(stopped).current(past) && !db.markDoseTaken(stopped,day,am) &&
                    db.listAllDoseLogs()==oldLogs && read(stopped).stockCount==0.0
                save(stopped.copy(archivedOn=""))
                ok && read(stopped).current(day)
            }
            test("manual_completion") {
                val finished = save(med.copy(id=0,completedOn=day,symptoms="Fever",purpose="Example",productJson="""{"source":"Test"}"""))
                read(finished)==finished && !read(finished).current(day) && !db.markDoseTaken(finished,day,am)
            }
            val engine = com.medkeep.app.pdf.ExportEngine
            fun pages(file: File) = android.graphics.pdf.PdfRenderer(android.os.ParcelFileDescriptor.open(file,android.os.ParcelFileDescriptor.MODE_READ_ONLY)).use { it.pageCount }
            test("pdf_medicines") { pages(engine.exportMedicinesPdf(ctx,"QA",longList)) > 1 }
            test("pdf_doctor") { pages(EmergencyPdfGenerator.generate(ctx,p.members.first(),longList,p.prescriptions,p.labReports,p.vaccinations)) > 1 }
            test("pdf_bp") {
                val readings = List(80) { i -> com.medkeep.app.data.local.BpReadingEntity("$i","qa","qa",110+i%20,70+i%10,72,1700000000000L+i*3600000L,updatedAtMs=1L) }
                pages(engine.exportBpPdf(ctx,"QA",readings)) > 1
            }
            test("pdf_adherence") {
                val summary = com.medkeep.app.domain.AdherencePeriodReport(10,8,2,80,listOf("QA Daily" to 2))
                pages(engine.exportAdherencePdf(ctx,"QA","Week",summary,p.medicines,List(60){p.ledger.first()})) > 1
            }
            val copy = MedKeepBackup.decodeFromJson(MedKeepBackup.encodeToJson(p))
            test("backup_course") { copy.medicines.first { it.id == expired.id } == expired }
            test("backup_followup") { copy.prescriptions.single().followUpDateIso == future }
            test("backup_records") { copy.labReports == p.labReports && copy.vaccinations == p.vaccinations && copy.caregivers == p.caregivers && copy.doseLogs == p.doseLogs }
            val history = p.ledger
            db.restoreFromBackup(copy)
            test("restore_history") { history.isNotEmpty() && db.listStockTransactions() == history }
            test("restore_profiles") { db.listMembers() == p.members }
            db.deleteMember(b)
            test("delete_isolation") { db.listMedicines().none { it.memberId == b } && read(med).memberId == a && db.listAllDoseLogs().isEmpty() }
            test("restore_invalid_atomic") {
                val before = db.exportBackup()
                runCatching { db.restoreFromBackup(before.copy(members = before.members + before.members)) }.isFailure && db.exportBackup() == before
            }
            db.restoreFromBackup(copy)
            com.medkeep.app.security.LocalVaultKeyStore.setCloudSyncPaused(ctx, true)
            test("backup_paused") {
                com.medkeep.app.security.LocalVaultKeyStore.isCloudSyncPaused(ctx) &&
                    runCatching { runBlocking { com.medkeep.app.data.cloud.CloudSyncService.syncNow(ctx) } }.isFailure
            }
            test("catalog_while_paused") {
                val rows=ProductIndex.matches(ctx,"paracetamol",emptyList())
                rows.any { it.optString("generic").equals("Acetaminophen",true) } &&
                    rows.all { it.has("externalId") && it.has("syncedAt") && !it.has("doseAmount") }
            }
            test("catalog_fuzzy") { ProductIndex.matches(ctx,"metformn",emptyList()).isNotEmpty() }
            test("catalog_member") {
                val saved=med.copy(name="QA product",productJson="""{"source":"Manual"}""")
                ProductIndex.matches(ctx,"QA product",listOf(saved)).first().getString("name")==saved.name
            }
            db.close()
            test("upgrade_v4") {
                val old = ctx.openOrCreateDatabase("medkeep.db",0,null)
                old.use {
                    listOf("productJson","symptoms","purpose","diagnosis","origin","completedOn","archivedOn").forEach {
                        old.execSQL("ALTER TABLE medicines DROP COLUMN $it")
                    }
                    old.execSQL("ALTER TABLE dose_logs DROP COLUMN deducted")
                    old.version=4
                }
                MedKeepDatabase(ctx).use { upgraded ->
                    upgraded.listMedicines().first { it.id==expired.id }==expired && upgraded.listMembers()==p.members
                }
            }
            runBlocking {
                val dao = MedKeepRoomDatabase.getInstance(ctx).medKeepDao()
                suspend fun record(id: String, existing: String? = null) =
                    CloudSyncService.saveBpReading(ctx, id, "Same name", 120, 80, 70, BpContext.RESTING, "QA", existing)
                record("qa-one")
                val original = dao.getLatestBpReading("qa-one")!!
                test("bp_save") { original.systolic == 120 && original.diastolic == 80 }
                kotlinx.coroutines.delay(50)
                record("qa-one", original.id)
                val edited = dao.getLatestBpReading("qa-one")!!
                test("bp_edit_time") { edited.measuredAtMs == original.measuredAtMs }
                record("qa-two")
                val second = dao.getLatestBpReading("qa-two")
                test("bp_same_name") { second != null && second.id != original.id }
                CloudSyncService.deleteBpReading(ctx, edited)
                val readings = dao.getBpReadingsInRange("qa-one", 0L, Long.MAX_VALUE)
                test("bp_delete") { readings.none { it.id == original.id } }
            }
        } catch (e: Throwable) {
            results.putString("fatal", e.stackTraceToString().take(500))
        }
        finish(0, results)
    }
}
