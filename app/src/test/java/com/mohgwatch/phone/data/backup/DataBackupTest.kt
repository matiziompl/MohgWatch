package com.mohgwatch.phone.data.backup

import android.net.Uri
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.SettingsExport
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.history.GlucoseRecord
import com.mohgwatch.phone.data.history.HistoryDatabase
import com.mohgwatch.phone.data.history.Injection
import com.mohgwatch.phone.data.history.InjectionType
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataBackupTest {
    private val context = RuntimeEnvironment.getApplication()
    private val now = 1_796_000_000_000L
    private val uri = "content://drive.test/file"

    private fun unzip(bytes: ByteArray): Map<String, String> = ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes().toString(Charsets.UTF_8) }
    }

    @Test fun `the zip holds glucose, injections and settings without personal data`() {
        val out = ByteArrayOutputStream()
        DataBackup.writeZip(out, listOf(GlucoseRecord(now, 1, 123f, 3)),
            listOf(Injection(timestamp = now, type = InjectionType.NIGHT, insulinUnits = 12.5, note = "żółty")),
            UserSettings(lowThreshold = 75f, patientName = "Jan Testowy", patientBirthDate = "1990-01-02"), now)
        val files = unzip(out.toByteArray())
        assertEquals(setOf("glukoza.csv", "wstrzykniecia.csv", "ustawienia.json"), files.keys)
        assertTrue(files.getValue("glukoza.csv").contains(";123;"))
        assertTrue(files.getValue("wstrzykniecia.csv").contains("Bazowa;;;12,5;;żółty"))
        assertEquals(75f, SettingsExport.fromJson(files.getValue("ustawienia.json")).lowThreshold)
        assertFalse(files.values.any { "Testowy" in it || "1990-01-02" in it })
    }

    @Test fun `an export writes the stored history to the chosen file`() = runBlocking {
        SettingsStore(context).update { UserSettings(highThreshold = 190f) }
        HistoryDatabase.get(context).dao().insertReadings(listOf(GlucoseRecord(now - 60_000, 1, 147f, 3)))
        val target = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(Uri.parse(uri), target)
        DataBackupStore.setTarget(context, uri, "kopia.zip")
        assertTrue(DataBackup.run(context, now))
        val files = unzip(target.toByteArray())
        assertTrue(files.getValue("glukoza.csv").contains(";147;"))
        assertEquals(190f, SettingsExport.fromJson(files.getValue("ustawienia.json")).highThreshold)
        val state = DataBackupStore.read(context)
        assertEquals(now, state.lastSuccessAt)
        assertNull(state.lastError)
    }

    @Test fun `a failed export keeps the date of the last good one and stays due`() = runBlocking {
        DataBackupStore.setTarget(context, uri, "kopia.zip")
        DataBackupStore.recordSuccess(context, now - 1000)
        shadowOf(context.contentResolver).registerOutputStream(Uri.parse(uri), object : OutputStream() {
            override fun write(b: Int) = throw IOException("offline")
        })
        assertFalse(DataBackup.run(context, now))
        val state = DataBackupStore.read(context)
        assertEquals(now - 1000, state.lastSuccessAt)
        assertEquals(DataBackup.WRITE_FAILED, state.lastError)
        assertTrue(DataBackupPolicy.exportDue(state, now))
    }

    @Test fun `without a chosen file nothing is written or reported as an error`() = runBlocking {
        DataBackupStore.clearTarget(context)
        assertFalse(DataBackup.run(context, now))
        assertNull(DataBackupStore.read(context).lastError)
    }

    @Test fun `choices survive and a new file starts without the old result`() {
        DataBackupStore.setTarget(context, uri, "kopia.zip")
        DataBackupStore.setFrequency(context, BackupFrequency.WEEKLY)
        DataBackupStore.setReminderDays(context, 14)
        DataBackupStore.recordSuccess(context, now)
        assertEquals(DataBackupState(uri, "kopia.zip", BackupFrequency.WEEKLY, 14, now), DataBackupStore.read(context).copy(baselineAt = 0L, lastReminderAt = 0L))
        DataBackupStore.setTarget(context, "content://other", "inna.zip")
        assertEquals(0L, DataBackupStore.read(context).lastSuccessAt)
        DataBackupStore.recordSuccess(context, now)
        DataBackupStore.clearTarget(context)
        val off = DataBackupStore.read(context)
        assertNull(off.uri)
        assertEquals(now, off.lastSuccessAt)
        assertEquals(14, off.reminderDays)
    }

    @Test fun `an export killed half way is seen as unfinished`() {
        DataBackupStore.setTarget(context, uri, "kopia.zip")
        DataBackupStore.recordSuccess(context, now)
        DataBackupStore.recordStart(context)
        assertTrue(DataBackupPolicy.exportDue(DataBackupStore.read(context), now))
    }

    @Test fun `the first run date is kept`() {
        DataBackupStore.ensureBaseline(context, now)
        DataBackupStore.ensureBaseline(context, now + 5000)
        assertEquals(now, DataBackupStore.read(context).baselineAt)
    }
}
