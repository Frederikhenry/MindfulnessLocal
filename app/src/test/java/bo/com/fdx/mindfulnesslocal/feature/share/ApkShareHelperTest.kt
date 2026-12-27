package bo.com.fdx.mindfulnesslocal.feature.share

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApkShareHelperTest {
    @Test
    fun shareFileNameSanitizesVersionAndExposesOnlyInstallerExtension() {
        assertEquals("Ancla-v1.0.0.apk", ApkShareHelper.buildShareFileName("1.0.0"))
        assertEquals("Ancla-v1.2_beta_build.apk", ApkShareHelper.buildShareFileName("1.2 beta/build"))
        assertEquals("Ancla-vlocal.apk", ApkShareHelper.buildShareFileName("   "))
        assertEquals("Ancla-vlocal.apk", ApkShareHelper.buildShareFileName(null))

        val generated = ApkShareHelper.buildShareFileName("1.0")
        assertTrue(generated.endsWith(".apk"))
        assertFalse(generated.contains(".db"))
        assertFalse(generated.contains(".zip"))
        assertEquals("ancla-share", ApkShareHelper.SHARE_SUBDIRECTORY)
        assertEquals("application/vnd.android.package-archive", ApkShareHelper.APK_MIME_TYPE)
        assertEquals("com.whatsapp", ApkShareHelper.WHATSAPP_PACKAGE)
    }
}
