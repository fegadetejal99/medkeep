package com.medkeep.app.data

import android.content.Context
import android.net.Uri
import com.medkeep.app.model.BloodGroup
import com.medkeep.app.model.Caregiver
import com.medkeep.app.model.CaregiverRole
import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.Relationship
import com.medkeep.app.model.Vaccination
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

data class BackupPayload(
    val members: List<FamilyMember>,
    val medicines: List<Medicine>,
    val doseLogs: List<DoseLog>,
    val prescriptions: List<Prescription>,
    val labReports: List<LabReport>,
    val vaccinations: List<Vaccination>,
    val caregivers: List<Caregiver> = emptyList()
)

object MedKeepBackup {

    fun encodeToJson(payload: BackupPayload): String {
        val root = JSONObject()
        root.put("format", "medkeep-backup")
        root.put("version", 2)
        root.put("exportedAt", Instant.now().toString())

        root.put("caregivers", JSONArray().apply {
            payload.caregivers.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("role", c.role.name)
                    put("phone", c.phone)
                    put("email", c.email)
                    put("assignedMemberIds", JSONArray().apply { c.assignedMemberIds.sorted().forEach { put(it) } })
                    put("active", c.active)
                })
            }
        })

        root.put("members", JSONArray().apply {
            payload.members.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id)
                    put("name", m.name)
                    put("relationship", m.relationship.name)
                    if (m.age != null) put("age", m.age)
                    put("bloodGroup", m.bloodGroup.label)
                    put("allergies", m.allergies)
                    put("chronicConditions", m.chronicConditions)
                    put("primaryDoctor", m.primaryDoctor)
                    put("doctorPhone", m.doctorPhone)
                    put("emergencyContactName", m.emergencyContactName)
                    put("emergencyContactPhone", m.emergencyContactPhone)
                    put("notes", m.notes)
                })
            }
        })

        root.put("medicines", JSONArray().apply {
            payload.medicines.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id)
                    put("memberId", m.memberId)
                    put("name", m.name)
                    put("strength", m.strength)
                    put("form", m.form)
                    put("doseAmount", m.doseAmount)
                    put("unit", m.unit)
                    put("slots", DoseSlot.toCsv(m.slots))
                    put("instructions", m.instructions)
                    put("stockCount", m.stockCount)
                    put("refillThreshold", m.refillThreshold)
                    put("prescribedBy", m.prescribedBy)
                    put("active", m.active)
                    put("notes", m.notes)
                })
            }
        })

        root.put("doseLogs", JSONArray().apply {
            payload.doseLogs.forEach { l ->
                put(JSONObject().apply {
                    put("id", l.id)
                    put("medicineId", l.medicineId)
                    put("memberId", l.memberId)
                    put("dateIso", l.dateIso)
                    put("slot", l.slot.name)
                    put("doseAmount", l.doseAmount)
                    put("takenAtEpochMs", l.takenAtEpochMs)
                    put("takenByName", l.takenByName)
                })
            }
        })

        root.put("prescriptions", JSONArray().apply {
            payload.prescriptions.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("memberId", p.memberId)
                    put("doctorName", p.doctorName)
                    put("clinicName", p.clinicName)
                    put("dateIso", p.dateIso)
                    put("diagnosis", p.diagnosis)
                    put("notes", p.notes)
                    put("attachmentName", p.attachmentName)
                })
            }
        })

        root.put("labReports", JSONArray().apply {
            payload.labReports.forEach { l ->
                put(JSONObject().apply {
                    put("id", l.id)
                    put("memberId", l.memberId)
                    put("testName", l.testName)
                    put("labName", l.labName)
                    put("dateIso", l.dateIso)
                    put("keyFindings", l.keyFindings)
                    put("attachmentName", l.attachmentName)
                })
            }
        })

        root.put("vaccinations", JSONArray().apply {
            payload.vaccinations.forEach { v ->
                put(JSONObject().apply {
                    put("id", v.id)
                    put("memberId", v.memberId)
                    put("vaccineName", v.vaccineName)
                    put("doseLabel", v.doseLabel)
                    put("givenDateIso", v.givenDateIso)
                    put("nextDueDateIso", v.nextDueDateIso)
                    put("facility", v.facility)
                    put("notes", v.notes)
                })
            }
        })
        return root.toString(2)
    }

    fun decodeFromJson(raw: String): BackupPayload {
        val root = JSONObject(raw)
        if (root.optString("format") != "medkeep-backup") {
            throw IllegalArgumentException("Not a valid MedKeep backup file.")
        }

        val membersArr = root.optJSONArray("members") ?: JSONArray()
        val members = (0 until membersArr.length()).map { i ->
            val o = membersArr.getJSONObject(i)
            FamilyMember(
                id = o.getLong("id"),
                name = o.getString("name"),
                relationship = Relationship.fromStored(o.optString("relationship")),
                age = if (o.has("age") && !o.isNull("age")) o.optInt("age") else null,
                bloodGroup = BloodGroup.fromStored(o.optString("bloodGroup")),
                allergies = o.optString("allergies"),
                chronicConditions = o.optString("chronicConditions"),
                primaryDoctor = o.optString("primaryDoctor"),
                doctorPhone = o.optString("doctorPhone"),
                emergencyContactName = o.optString("emergencyContactName"),
                emergencyContactPhone = o.optString("emergencyContactPhone"),
                notes = o.optString("notes")
            )
        }

        val medsArr = root.optJSONArray("medicines") ?: JSONArray()
        val medicines = (0 until medsArr.length()).map { i ->
            val o = medsArr.getJSONObject(i)
            Medicine(
                id = o.getLong("id"),
                memberId = o.getLong("memberId"),
                name = o.getString("name"),
                strength = o.optString("strength"),
                form = o.optString("form", "Tablet"),
                doseAmount = o.optDouble("doseAmount", 1.0),
                unit = o.optString("unit", "tablets"),
                slots = DoseSlot.parseList(o.optString("slots", "MORNING")),
                instructions = o.optString("instructions"),
                stockCount = o.optDouble("stockCount", 0.0),
                refillThreshold = o.optDouble("refillThreshold", 5.0),
                prescribedBy = o.optString("prescribedBy"),
                active = o.optBoolean("active", true),
                notes = o.optString("notes")
            )
        }

        val logsArr = root.optJSONArray("doseLogs") ?: JSONArray()
        val logs = (0 until logsArr.length()).map { i ->
            val o = logsArr.getJSONObject(i)
            DoseLog(
                id = o.optLong("id", 0L),
                medicineId = o.getLong("medicineId"),
                memberId = o.getLong("memberId"),
                dateIso = o.getString("dateIso"),
                slot = DoseSlot.parseList(o.optString("slot")).firstOrNull() ?: DoseSlot.MORNING,
                doseAmount = o.optDouble("doseAmount", 1.0),
                takenAtEpochMs = o.optLong("takenAtEpochMs", 0L),
                takenByName = o.optString("takenByName", "")
            )
        }

        val rxArr = root.optJSONArray("prescriptions") ?: JSONArray()
        val prescriptions = (0 until rxArr.length()).map { i ->
            val o = rxArr.getJSONObject(i)
            Prescription(
                id = o.optLong("id", 0L),
                memberId = o.getLong("memberId"),
                doctorName = o.getString("doctorName"),
                clinicName = o.optString("clinicName"),
                dateIso = o.getString("dateIso"),
                diagnosis = o.optString("diagnosis"),
                notes = o.optString("notes"),
                attachmentName = o.optString("attachmentName")
            )
        }

        val labArr = root.optJSONArray("labReports") ?: JSONArray()
        val labReports = (0 until labArr.length()).map { i ->
            val o = labArr.getJSONObject(i)
            LabReport(
                id = o.optLong("id", 0L),
                memberId = o.getLong("memberId"),
                testName = o.getString("testName"),
                labName = o.optString("labName"),
                dateIso = o.getString("dateIso"),
                keyFindings = o.optString("keyFindings"),
                attachmentName = o.optString("attachmentName")
            )
        }

        val vaxArr = root.optJSONArray("vaccinations") ?: JSONArray()
        val vaccinations = (0 until vaxArr.length()).map { i ->
            val o = vaxArr.getJSONObject(i)
            Vaccination(
                id = o.optLong("id", 0L),
                memberId = o.getLong("memberId"),
                vaccineName = o.getString("vaccineName"),
                doseLabel = o.optString("doseLabel", "Dose 1"),
                givenDateIso = o.getString("givenDateIso"),
                nextDueDateIso = o.optString("nextDueDateIso"),
                facility = o.optString("facility"),
                notes = o.optString("notes")
            )
        }

        val cgArr = root.optJSONArray("caregivers") ?: JSONArray()
        val caregivers = (0 until cgArr.length()).map { i ->
            val o = cgArr.getJSONObject(i)
            val idsArr = o.optJSONArray("assignedMemberIds") ?: JSONArray()
            val assigned = (0 until idsArr.length()).map { j -> idsArr.getLong(j) }.toSet()
            Caregiver(
                id = o.optLong("id", 0L),
                name = o.getString("name"),
                role = CaregiverRole.fromStored(o.optString("role")),
                phone = o.optString("phone"),
                email = o.optString("email"),
                assignedMemberIds = assigned,
                active = o.optBoolean("active", true)
            )
        }

        return BackupPayload(members, medicines, logs, prescriptions, labReports, vaccinations, caregivers)
    }

    fun writeToUri(context: Context, uri: Uri, json: String) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(json.toByteArray(Charsets.UTF_8))
        } ?: error("Could not open backup destination.")
    }

    fun readFromUri(context: Context, uri: Uri): String =
        context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("Could not read backup file.")
}
