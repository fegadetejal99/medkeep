package com.medkeep.app.workers

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.medkeep.app.data.MedKeepBackup
import com.medkeep.app.data.MedKeepDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class AutoBackupFrequency(val label: String, val hours: Long?) {
    OFF("Off", null),
    DAILY("Daily", 24L),
    WEEKLY("Weekly", 24L * 7L)
}

object AutoBackupStore {
    private const val PREFS = "medkeep_auto_backup"
    private const val KEY_URI = "folder_uri"
    private const val KEY_FREQ = "frequency"
    private const val KEY_LAST = "last_run_ms"

    fun folderUri(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_URI, null)

    fun setFolderUri(context: Context, uri: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .apply { if (uri == null) remove(KEY_URI) else putString(KEY_URI, uri) }
            .apply()
    }

    fun frequency(context: Context): AutoBackupFrequency {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_FREQ, null)
        return AutoBackupFrequency.entries.firstOrNull { it.name == raw } ?: AutoBackupFrequency.OFF
    }

    fun setFrequency(context: Context, freq: AutoBackupFrequency) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_FREQ, freq.name)
            .apply()
        AutoBackupWorker.schedule(context, freq)
    }

    fun lastRunMs(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST, 0L)

    fun markRun(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST, System.currentTimeMillis())
            .apply()
    }

    fun deleteAllBackupsInFolder(context: Context): Int {
        val uriStr = folderUri(context) ?: return 0
        val resolver = context.contentResolver
        var deleted = 0
        runCatching {
            val treeUri = Uri.parse(uriStr)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            val toDelete = mutableListOf<Uri>()
            resolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME
                ),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    if (name.startsWith("medkeep-backup-") && name.endsWith(".json")) {
                        toDelete.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
                    }
                }
            }
            toDelete.forEach { docUri ->
                if (runCatching { DocumentsContract.deleteDocument(resolver, docUri) }.getOrDefault(false)) {
                    deleted++
                }
            }
        }
        setFolderUri(context, null)
        setFrequency(context, AutoBackupFrequency.OFF)
        return deleted
    }
}

class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uriStr = AutoBackupStore.folderUri(applicationContext) ?: return Result.success()
        val treeUri = Uri.parse(uriStr)
        val resolver = applicationContext.contentResolver
        val parentDocUri = runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        }.getOrNull() ?: return Result.retry()

        val db = MedKeepDatabase(applicationContext)
        val json = MedKeepBackup.encodeToJson(db.exportBackup())
        val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
        val fileName = "medkeep-backup-$stamp.json"

        val outUri = runCatching {
            DocumentsContract.createDocument(resolver, parentDocUri, "application/json", fileName)
        }.getOrNull() ?: return Result.retry()

        resolver.openOutputStream(outUri)?.use { out ->
            out.write(json.toByteArray(Charsets.UTF_8))
        } ?: return Result.retry()

        // Keep only the latest 7 auto-backups so storage stays bounded
        runCatching {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            val backups = mutableListOf<Pair<Uri, Long>>()
            resolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                ),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val modified = cursor.getLong(2)
                    if (name.startsWith("medkeep-backup-") && name.endsWith(".json")) {
                        backups.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId) to modified)
                    }
                }
            }
            backups.sortedByDescending { it.second }.drop(7).forEach { (oldUri, _) ->
                runCatching { DocumentsContract.deleteDocument(resolver, oldUri) }
            }
        }

        AutoBackupStore.markRun(applicationContext)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "medkeep_auto_backup"

        fun schedule(context: Context, frequency: AutoBackupFrequency) {
            val wm = WorkManager.getInstance(context)
            val hours = frequency.hours
            if (hours == null) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val req = PeriodicWorkRequestBuilder<AutoBackupWorker>(hours, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
