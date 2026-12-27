package bo.com.fdx.mindfulnesslocal.feature.share

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApkShareInstrumentedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun cleanUpShareCache() {
        File(context.cacheDir, ApkShareHelper.SHARE_SUBDIRECTORY).deleteRecursively()
    }

    @Test
    fun preparesOnlyApkInCacheDirWithFileProviderAndZeroPersonalData() = runBlocking {
        val result = ApkShareHelper.prepareShareableApk(context)
        assertTrue(result is ApkSharePreparationResult.Ready, "Expected Ready but got $result")

        val ready = result
        assertTrue(ready.file.exists())
        assertTrue(ready.file.length() > 0L)
        assertTrue(ready.file.name.startsWith("Ancla-v"))
        assertTrue(ready.file.name.endsWith(".apk"))
        assertEquals("content", ready.uri.scheme)
        assertEquals("${context.packageName}.fileprovider", ready.uri.authority)

        val cacheFiles = File(context.cacheDir, ApkShareHelper.SHARE_SUBDIRECTORY).listFiles().orEmpty()
        assertEquals(1, cacheFiles.size)
        assertFalse(cacheFiles.any { it.name.contains("ancla.db") || it.name.endsWith(".json") || it.name.endsWith(".zip") })

        val (chooserIntent, _) = ApkShareHelper.buildShareChooserOrWhatsAppIntent(
            context = context,
            uri = ready.uri,
            preferWhatsApp = false,
        )
        assertEquals(Intent.ACTION_CHOOSER, chooserIntent.action)
        @Suppress("DEPRECATION")
        val targetIntent = chooserIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertEquals(Intent.ACTION_SEND, targetIntent?.action)
        assertEquals(ApkShareHelper.APK_MIME_TYPE, targetIntent?.type)
        assertTrue((targetIntent?.flags ?: 0) and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }
}
