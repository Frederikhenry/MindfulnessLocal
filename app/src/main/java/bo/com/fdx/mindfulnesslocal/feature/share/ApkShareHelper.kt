package bo.com.fdx.mindfulnesslocal.feature.share

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface ApkSharePreparationResult {
    data class Ready(
        val file: File,
        val uri: Uri,
    ) : ApkSharePreparationResult

    data class Failure(val userMessage: String) : ApkSharePreparationResult
}

object ApkShareHelper {
    const val SHARE_SUBDIRECTORY: String = "ancla-share"
    const val APK_MIME_TYPE: String = "application/vnd.android.package-archive"
    const val WHATSAPP_PACKAGE: String = "com.whatsapp"
    const val WHATSAPP_BUSINESS_PACKAGE: String = "com.whatsapp.w4b"

    suspend fun prepareShareableApk(context: Context): ApkSharePreparationResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val appInfo = context.packageManager.getApplicationInfo(context.packageName, 0)
                val sourcePath = appInfo.publicSourceDir ?: appInfo.sourceDir
                    ?: return@withContext ApkSharePreparationResult.Failure(
                        "No se encontró el paquete instalador de Ancla en este dispositivo.",
                    )
                val sourceFile = File(sourcePath)
                if (!sourceFile.exists() || !sourceFile.canRead()) {
                    return@withContext ApkSharePreparationResult.Failure(
                        "No se pudo leer el archivo instalador desde el sistema.",
                    )
                }
                val shareDir = File(context.cacheDir, SHARE_SUBDIRECTORY).apply { mkdirs() }
                // Limpieza previa para no acumular versiones antiguas en cacheDir.
                shareDir.listFiles()?.forEach { old -> old.delete() }

                val versionName = runCatching {
                    @Suppress("DEPRECATION")
                    val info = context.packageManager.getPackageInfo(context.packageName, 0)
                    info.versionName
                }.getOrNull()

                val targetFile = File(shareDir, buildShareFileName(versionName))
                sourceFile.copyTo(targetFile, overwrite = true)
                val authority = "${context.packageName}.fileprovider"
                val contentUri = FileProvider.getUriForFile(context, authority, targetFile)
                ApkSharePreparationResult.Ready(file = targetFile, uri = contentUri)
            }.getOrElse {
                ApkSharePreparationResult.Failure(
                    "No se pudo preparar el archivo instalador de Ancla para compartir.",
                )
            }
        }

    fun resolveWhatsAppPackage(context: Context): String? {
        val pm = context.packageManager
        val candidates = listOf(WHATSAPP_PACKAGE, WHATSAPP_BUSINESS_PACKAGE)
        return candidates.firstOrNull { pkg ->
            val probe = Intent(Intent.ACTION_SEND).apply {
                type = APK_MIME_TYPE
                setPackage(pkg)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(probe, PackageManager.ResolveInfoFlags.of(0L)) != null
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(probe, 0) != null
            }
        }
    }

    fun buildSendApkIntent(
        uri: Uri,
        targetPackage: String? = null,
    ): Intent = Intent(Intent.ACTION_SEND).apply {
        type = APK_MIME_TYPE
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Ancla (app de meditación offline)")
        putExtra(
            Intent.EXTRA_TEXT,
            "Te comparto el instalador de Ancla (.apk), una app 100% privada y sin conexión. Solo comparte la app, ningún dato personal.",
        )
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (!targetPackage.isNullOrBlank()) {
            setPackage(targetPackage)
        }
    }

    fun buildShareChooserOrWhatsAppIntent(
        context: Context,
        uri: Uri,
        preferWhatsApp: Boolean,
    ): Pair<Intent, Boolean> {
        val whatsAppPkg = if (preferWhatsApp) resolveWhatsAppPackage(context) else null
        val baseIntent = buildSendApkIntent(uri = uri, targetPackage = whatsAppPkg)
        return if (whatsAppPkg != null) {
            baseIntent to true
        } else {
            val chooser = Intent.createChooser(baseIntent, "Compartir Ancla (.apk)").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            chooser to false
        }
    }

    fun buildShareFileName(versionName: String?): String {
        val safeVersion = versionName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            ?: "local"
        return "Ancla-v$safeVersion.apk"
    }
}
