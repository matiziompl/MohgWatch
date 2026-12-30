package com.mohgwatch.phone.data.backup

import android.app.NotificationManager
import android.net.Uri
import com.mohgwatch.phone.MainActivity
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
class DataBackupWorkerTest {
    private val context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val day = 86_400_000L
    private val now = 1_796_000_000_000L
    private val uri = "content://drive.test/file"
    private fun notification() = shadowOf(manager).getNotification(DataBackupReminder.NOTIFICATION_ID)
    private fun target(stream: OutputStream) = shadowOf(context.contentResolver).registerOutputStream(Uri.parse(uri), stream)
    private fun tick(at: Long) = runBlocking { DataBackupWorker.tick(context, at) }

    @Test fun `without a file a silent reminder appears after a week and opens the export screen`() {
        tick(now)
        tick(now + 6 * day)
        assertNull(notification())
        tick(now + 7 * day)
        val shown = notification()
        assertEquals(NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel(shown.channelId).importance)
        assertTrue(shadowOf(shown.contentIntent).savedIntent.getBooleanExtra(MainActivity.EXTRA_OPEN_EXPORT, false))
    }

    @Test fun `a due export runs, and a success removes the reminder`() {
        DataBackupStore.ensureBaseline(context, now - 10 * day)
        DataBackupStore.setTarget(context, uri, "kopia.zip")
        target(object : OutputStream() { override fun write(b: Int) = throw IOException("offline") })
        tick(now)
        assertTrue(notification() != null)
        val file = ByteArrayOutputStream()
        target(file)
        tick(now + 6 * 3_600_000L)
        assertTrue(file.size() > 0)
        assertEquals(now + 6 * 3_600_000L, DataBackupStore.read(context).lastSuccessAt)
        assertNull(notification())
    }
}
