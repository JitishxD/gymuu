package me.jitish.gymuu

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class FilePickerTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = "content://example.files/backups/week.gymuu".toUri()

    @Test fun chooserKeepsFileManagersAvailableForBothBackupsAndMedia() {
        val chooser = FilePicker.createIntent(app, Unit)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val pick = requireNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals(Intent.ACTION_GET_CONTENT, pick.action)
        assertTrue(pick.hasCategory(Intent.CATEGORY_OPENABLE))
        assertEquals("*/*", pick.type)
        assertFalse(pick.hasExtra(Intent.EXTRA_MIME_TYPES))
        assertFalse(chooser.hasExtra(Intent.EXTRA_INITIAL_INTENTS))
        val result = Intent().setData(file)
        assertEquals(file, FilePicker.parseResult(Activity.RESULT_OK, result))
        assertNull(FilePicker.parseResult(Activity.RESULT_CANCELED, result))
    }

    @Test fun opensGymuuFilesAndAcceptsSharedStreamsWithoutClaimingOtherZipFiles() {
        fun resolves(intent: Intent) = app.packageManager.resolveActivity(
            intent.setPackage(app.packageName), PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.name == MainActivity::class.java.name

        val view = Intent(Intent.ACTION_VIEW)
        for (type in listOf("application/zip", "application/octet-stream", null)) {
            view.setDataAndType(file, type)
            assertTrue(resolves(view))
            assertEquals(file, view.incomingBackup())
        }
        assertTrue(resolves(view.setDataAndType("content://example.files/week.1.gymuu".toUri(), "application/octet-stream")))
        assertTrue(resolves(view.setDataAndType("content://example.files/item/12".toUri(), "application/vnd.gymuu.backup")))
        val downloads = "content://com.android.providers.downloads.documents/document/msf%3A37".toUri()
        assertTrue(resolves(view.setDataAndType(downloads, "application/octet-stream")))
        assertFalse(resolves(view.setDataAndType("content://example.files/file.bin".toUri(), "application/octet-stream")))
        assertFalse(resolves(view.setDataAndType("content://example.files/other.zip".toUri(), "application/zip")))
        val share = Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, file)
        assertTrue(resolves(share))
        assertEquals(file, share.incomingBackup())
        assertNull(view.setData("file:///sdcard/workout.gymuu".toUri()).incomingBackup())
        assertNull(share.putExtra(Intent.EXTRA_STREAM, "https://example.com/example.gymuu".toUri()).incomingBackup())
    }
}
