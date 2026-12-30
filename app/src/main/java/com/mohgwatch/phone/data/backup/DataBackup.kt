package com.mohgwatch.phone.data.backup

import android.content.Context
import android.net.Uri
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.Diagnostics
import com.mohgwatch.phone.data.SettingsExport
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.history.GlucoseRecord
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.data.history.HistoryDatabase
import com.mohgwatch.phone.data.history.Injection
import java.io.File
import java.io.FileNotFoundException
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Writes everything (glucose, injections, settings) as one ZIP to the file the user picked, e.g. on Google Drive. */
object DataBackup {
    const val INTERRUPTED = "INTERRUPTED"
    const val NO_ACCESS = "NO_ACCESS"
    const val WRITE_FAILED = "WRITE_FAILED"
    const val MIME_TYPE = "application/zip"
    const val FILE_NAME = "mohgwatch-dane.zip"

    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running

    /** Not tied to the screen: leaving it must not cut the file in half. */
    fun start(context: Context) {
        val app = context.applicationContext
        scope.launch { run(app) }
    }

    /** False when there is no file or the write failed; the reason is in [DataBackupStore]. */
    suspend fun run(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean = mutex.withLock {
        val uri = DataBackupStore.read(context).uri ?: return@withLock false
        _running.value = true
        try {
            withContext(Dispatchers.IO) {
                // The whole ZIP is ready before the old file is touched.
                val local = File(context.cacheDir, "data-backup.zip")
                try {
                    val dao = HistoryDatabase.get(context).dao()
                    local.outputStream().buffered().use {
                        writeZip(it, dao.readingsSince(0L), dao.injectionsSince(0L), SettingsStore(context).getSettings(), nowMillis)
                    }
                    DataBackupStore.recordStart(context)
                    val target = context.contentResolver.openOutputStream(Uri.parse(uri), "wt") ?: throw FileNotFoundException()
                    target.use { out -> local.inputStream().use { it.copyTo(out) } }
                } finally {
                    local.delete()
                }
            }
            DataBackupStore.recordSuccess(context, nowMillis)
            DataBackupReminder.cancel(context)
            Diagnostics.record(context, "DATA_BACKUP", "result=success")
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            val reason = if (failure is SecurityException || failure is FileNotFoundException) NO_ACCESS else WRITE_FAILED
            DataBackupStore.recordFailure(context, reason)
            Diagnostics.record(context, "DATA_BACKUP", "result=$reason error=${failure.javaClass.simpleName}")
            false
        } finally {
            _running.value = false
        }
    }

    fun writeZip(out: OutputStream, readings: List<GlucoseRecord>, injections: List<Injection>, settings: UserSettings, nowMillis: Long) {
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, write: (Appendable) -> Unit) {
                zip.putNextEntry(ZipEntry(name).apply { time = nowMillis })
                val writer = zip.bufferedWriter(Charsets.UTF_8)
                write(writer)
                writer.flush()
                zip.closeEntry()
            }
            entry("glukoza.csv") { HistoryCsv.writeGlucose(it, readings) }
            entry("wstrzykniecia.csv") { HistoryCsv.writeInjections(it, injections) }
            entry("ustawienia.json") { it.append(SettingsExport.toJson(settings, nowMillis)) }
        }
    }
}
