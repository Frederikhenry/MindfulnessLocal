package bo.com.fdx.mindfulnesslocal.feature.legacyimport

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import bo.com.fdx.mindfulnesslocal.MainActivity
import bo.com.fdx.mindfulnesslocal.legacyimport.LEGACY_IMPORT_FORMAT_NAME
import java.io.File
import java.security.MessageDigest
import java.util.Collections
import java.util.regex.Pattern
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba E2E real del selector SAF de Android (`DocumentsUI` / `PickActivity`) usando
 * `MainActivity` real, `ActivityResultContracts.OpenDocument`, UIAutomator y
 * `AndroidLegacyImportDocumentGateway`, sin atajos directos al `ViewModel`.
 */
@RunWith(AndroidJUnit4::class)
class LegacyImportRealSafE2ETest {

    private lateinit var instrumentationContext: Context
    private lateinit var device: UiDevice
    private val createdMediaUris = mutableListOf<Uri>()
    private val createdLegacyFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        instrumentationContext = ApplicationProvider.getApplicationContext()
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.waitForIdle()
    }

    @After
    fun tearDown() {
        createdMediaUris.forEach { uri ->
            runCatching { instrumentationContext.contentResolver.delete(uri, null, null) }
        }
        createdMediaUris.clear()
        createdLegacyFiles.forEach { file ->
            runCatching { file.delete() }
        }
        createdLegacyFiles.clear()
    }

    @Test
    fun realSafValidZipTransitionsSelectingFileThroughPreviewReadyWithoutWritingRoom() {
        val uniqueSuffix = System.currentTimeMillis() % 100_000L
        val fileName = "e2e_ok_${uniqueSuffix}.zip"
        val fileHash = "d1".repeat(32)
        val zipBytes = buildSyntheticPackageBytes(
            fileHash = fileHash,
            packageId = "cccccccc-cccc-4ccc-8ccc-${uniqueSuffix.toString().padStart(12, '0')}",
            rowsJsonl = listOf(
                syntheticRowJson(
                    fileHash = fileHash,
                    rowNumber = 2,
                    rawDate = "2025-07-01 08:30:00",
                    duration = "15",
                    technique = "Atención a la respiración",
                ),
                syntheticRowJson(
                    fileHash = fileHash,
                    rowNumber = 3,
                    rawDate = "2025-07-02 09:00:00",
                    duration = "20",
                    technique = "Escaneo corporal",
                ),
                syntheticRowJson(
                    fileHash = fileHash,
                    rowNumber = 4,
                    rawDate = "2025-07-03 19:15:00",
                    duration = "25",
                    technique = "Atención a la respiración",
                ),
            ).joinToString("\n") + "\n",
            rowCount = 3,
            tamperSummary = false,
        )
        insertDownloadFile(fileName = fileName, bytes = zipBytes)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            navigateToLegacyImportScreen()
            val beforeCounts = readRoomCounts(instrumentationContext)

            val observedPhases = Collections.synchronizedList(mutableListOf<LegacyImportUiPhase>())
            val observerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            val legacyVm = obtainLegacyImportViewModel(scenario)
            val collectJob = observerScope.launch {
                legacyVm.uiState.collect { state ->
                    if (observedPhases.lastOrNull() != state.phase) {
                        observedPhases += state.phase
                    }
                }
            }

            try {
                // Pulsar "Seleccionar paquete histórico" -> abre DocumentsUI real
                clickButtonScrolling("Seleccionar paquete histórico")
                waitUntilPhase(legacyVm) { it.phase == LegacyImportUiPhase.SelectingFile }
                assertTrue(
                    waitForDocumentsUi(),
                    "El selector SAF (DocumentsUI/PickActivity) debía abrirse.",
                )

                // Seleccionar el ZIP sintético mediante UIAutomator
                selectFileInDocumentsUi(fileName)

                // Confirmar retorno a MainActivity
                assertTrue(
                    waitForAppForeground(30_000L),
                    "La app debía volver al primer plano tras elegir el ZIP.",
                )

                // Confirmar transición real Reading -> Validating -> Planning -> PreviewReady
                waitUntilPhase(legacyVm, timeoutMs = 20_000L) {
                    it.phase == LegacyImportUiPhase.PreviewReady
                }

                val uiPreviewHeadline = device.wait(
                    Until.findObject(By.text("Previsualización del paquete")),
                    10_000L,
                )
                assertNotNull(uiPreviewHeadline, "PreviewReady debía mostrarse en la UI.")
                assertNotNull(
                    device.wait(Until.findObject(By.textContains("3 registros encontrados")), 5_000L),
                    "El resumen de PreviewReady debía mostrar 3 registros encontrados.",
                )
                assertNotNull(
                    device.wait(Until.findObject(By.text("3 sesiones listas para importar.")), 5_000L),
                    "El resumen de PreviewReady debía mostrar 3 sesiones listas.",
                )

                val phasesSnapshot = synchronized(observedPhases) { observedPhases.toList() }
                assertTrue(LegacyImportUiPhase.SelectingFile in phasesSnapshot, "Faltó SelectingFile: $phasesSnapshot")
                assertTrue(LegacyImportUiPhase.Reading in phasesSnapshot, "Faltó Reading: $phasesSnapshot")
                assertTrue(
                    LegacyImportUiPhase.Planning in phasesSnapshot || LegacyImportUiPhase.Validating in phasesSnapshot,
                    "Faltó etapa intermedia de análisis (Validating/Planning) antes de PreviewReady: $phasesSnapshot",
                )
                assertTrue(
                    phasesSnapshot.indexOf(LegacyImportUiPhase.SelectingFile) < phasesSnapshot.indexOf(LegacyImportUiPhase.Reading),
                    "Reading debía ocurrir después de SelectingFile: $phasesSnapshot",
                )
                assertEquals(LegacyImportUiPhase.PreviewReady, phasesSnapshot.last(), "Debía terminar en PreviewReady: $phasesSnapshot")

                val currentState = legacyVm.uiState.value
                assertEquals(3, currentState.summary?.totalRecords)
                assertEquals(3, currentState.summary?.newSessionsCount)
                assertEquals(fileName, currentState.selectedFileName)
                assertFalse(currentState.isAwaitingDocumentResult)
                assertTrue(currentState.canConfirm)

                // No confirmar importación y verificar 0 escrituras en Room
                val afterCounts = readRoomCounts(instrumentationContext)
                assertEquals(beforeCounts, afterCounts)
            } finally {
                collectJob.cancel()
                observerScope.cancel()
            }
        }
    }

    @Test
    fun realSafCancellationReturnsToIdleWithoutTrapAndAllowsReselection() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            navigateToLegacyImportScreen()
            val beforeCounts = readRoomCounts(instrumentationContext)

            val legacyVm = obtainLegacyImportViewModel(scenario)
            clickButtonScrolling("Seleccionar paquete histórico")
            waitUntilPhase(legacyVm) { it.phase == LegacyImportUiPhase.SelectingFile }
            assertTrue(
                waitForDocumentsUi(),
                "DocumentsUI debía abrirse antes de cancelar.",
            )

            // Cancelar selector SAF real con Back hasta retornar a MainActivity
            var attempts = 0
            while (!device.hasObject(By.pkg(instrumentationContext.packageName).depth(0)) && attempts < 4) {
                device.pressBack()
                attempts++
                if (device.wait(Until.hasObject(By.pkg(instrumentationContext.packageName).depth(0)), 4_000L)) {
                    break
                }
            }
            assertTrue(
                device.wait(Until.hasObject(By.pkg(instrumentationContext.packageName).depth(0)), 12_000L),
                "Debía retornar a MainActivity después de cancelar SAF.",
            )

            waitUntilPhase(legacyVm, timeoutMs = 10_000L) {
                it.phase == LegacyImportUiPhase.Idle && !it.isAwaitingDocumentResult
            }
            val selectButton = device.wait(
                Until.findObject(By.text("Seleccionar paquete histórico")),
                8_000L,
            )
            assertNotNull(selectButton, "Botón de selección debía seguir visible en Idle.")
            assertTrue(selectButton.isEnabled, "Botón de selección no debe quedar bloqueado tras cancelar SAF.")
            assertEquals(beforeCounts, readRoomCounts(instrumentationContext))

            // Comprobar que no quedó atrapado: se puede volver a abrir el selector
            selectButton.click()
            waitUntilPhase(legacyVm) { it.phase == LegacyImportUiPhase.SelectingFile }
            assertTrue(waitForDocumentsUi(), "Debía poder reabrir DocumentsUI tras cancelación previa.")
            var secondAttempts = 0
            while (!device.hasObject(By.pkg(instrumentationContext.packageName).depth(0)) && secondAttempts < 4) {
                device.pressBack()
                secondAttempts++
                if (device.wait(Until.hasObject(By.pkg(instrumentationContext.packageName).depth(0)), 4_000L)) {
                    break
                }
            }
            assertTrue(device.wait(Until.hasObject(By.pkg(instrumentationContext.packageName).depth(0)), 12_000L))
            waitUntilPhase(legacyVm, timeoutMs = 10_000L) { it.phase == LegacyImportUiPhase.Idle }
        }
    }

    @Test
    fun realSafCorruptZipTransitionsOutOfSelectingFileIntoRecoverableFailedState() {
        val uniqueSuffix = (System.currentTimeMillis() + 7) % 100_000L
        val corruptName = "e2e_bad_${uniqueSuffix}.zip"
        val fileHash = "d2".repeat(32)
        val corruptBytes = buildSyntheticPackageBytes(
            fileHash = fileHash,
            packageId = "dddddddd-dddd-4ddd-8ddd-${uniqueSuffix.toString().padStart(12, '0')}",
            rowsJsonl = syntheticRowJson(
                fileHash = fileHash,
                rowNumber = 2,
                rawDate = "2025-07-04 08:30:00",
                duration = "15",
                technique = "Atención a la respiración",
            ) + "\n",
            rowCount = 1,
            tamperSummary = true,
        )
        insertDownloadFile(fileName = corruptName, bytes = corruptBytes)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            navigateToLegacyImportScreen()
            val beforeCounts = readRoomCounts(instrumentationContext)

            val legacyVm = obtainLegacyImportViewModel(scenario)
            clickButtonScrolling("Seleccionar paquete histórico")
            waitUntilPhase(legacyVm) { it.phase == LegacyImportUiPhase.SelectingFile }
            assertTrue(
                waitForDocumentsUi(),
                "DocumentsUI debía abrirse para elegir ZIP inválido. Actual: ${dumpVisibleTextsSummary()}",
            )

            selectFileInDocumentsUi(corruptName)
            assertTrue(
                waitForAppForeground(30_000L),
                "La app debía volver tras elegir ZIP inválido. Actual: ${dumpVisibleTextsSummary()}",
            )

            waitUntilPhase(legacyVm, timeoutMs = 15_000L) {
                it.phase == LegacyImportUiPhase.Failed
            }
            assertFalse(legacyVm.uiState.value.isAwaitingDocumentResult)
            assertTrue(legacyVm.uiState.value.canSelectPackage)
            assertNotNull(
                device.wait(Until.findObject(By.text("Seleccionar otro paquete")), 8_000L),
                "Pantalla Failed debía permitir elegir otro paquete sin quedar atrapada en SelectingFile.",
            )
            assertNotNull(
                device.wait(Until.findObject(By.textContains("No se realizó ningún cambio")), 5_000L),
            )
            assertEquals(beforeCounts, readRoomCounts(instrumentationContext))
        }
    }

    private fun navigateToLegacyImportScreen() {
        val homeDeadline = System.currentTimeMillis() + 25_000L
        var onHome = false
        while (System.currentTimeMillis() < homeDeadline) {
            device.findObject(By.res("android:id/aerr_wait"))?.let { waitBtn ->
                waitBtn.click()
                device.waitForIdle()
            }
            val startWithoutData = device.findObject(By.text("Empezar sin datos"))
            if (startWithoutData != null) {
                (findClickableAncestor(startWithoutData) ?: startWithoutData).click()
                device.waitForIdle()
            }
            if (device.hasObject(By.text("Guardar sesión")) ||
                device.hasObject(By.text("Registrar sesión")) ||
                device.hasObject(By.text("+ Registrar sesión")) ||
                device.hasObject(By.text("Copias de seguridad")) ||
                device.hasObject(By.text("Ajustes"))
            ) {
                onHome = true
                break
            }
            Thread.sleep(250L)
        }
        assertTrue(
            onHome,
            "La pantalla principal de Ancla debía estar visible. Jerarquía actual: ${dumpVisibleTextsSummary()}",
        )

        if (!device.hasObject(By.text("Copias de seguridad")) &&
            !device.hasObject(By.text("Importar historial"))
        ) {
            clickButtonScrolling("Ajustes")
            device.wait(Until.findObject(By.text("Importar historial")), 5_000L)
        }
        if (device.hasObject(By.text("Importar historial"))) {
            clickButtonScrolling("Importar historial")
        } else {
            clickButtonScrolling("Copias de seguridad")
            assertNotNull(
                device.wait(Until.findObject(By.text("Importar historial")), 10_000L),
                "La pantalla Copias de seguridad debía abrirse. Jerarquía: ${dumpVisibleTextsSummary()}",
            )
            clickButtonScrolling("Importar historial")
        }
        assertNotNull(
            device.wait(Until.findObject(By.text("Seleccionar paquete histórico")), 10_000L),
            "La pantalla Importar historial debía abrirse en estado Idle. Jerarquía: ${dumpVisibleTextsSummary()}",
        )
    }

    private fun dumpVisibleTextsSummary(): String {
        val stream = java.io.ByteArrayOutputStream()
        runCatching { device.dumpWindowHierarchy(stream) }
        val xml = stream.toString("UTF-8")
        val pkg = Regex("""package="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.distinct().take(5).joinToString(",")
        val texts = Regex("""text="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.filter { it.isNotBlank() }.distinct().take(12).joinToString(" | ")
        return "pkgs=[$pkg] texts=[$texts]"
    }

    private fun clickButtonScrolling(text: String) {
        val h = device.displayHeight
        val w = device.displayWidth
        repeat(8) {
            val target = device.findObject(By.text(text))
            if (target != null && target.isClickable) {
                target.click()
                device.waitForIdle()
                return
            }
            if (target != null) {
                // Compose semantics node may wrap clickable parent
                val clickableParent = findClickableAncestor(target)
                if (clickableParent != null) {
                    clickableParent.click()
                    device.waitForIdle()
                    return
                }
                target.click()
                device.waitForIdle()
                return
            }
            device.swipe(w / 2, (h * 3) / 4, w / 2, h / 4, 15)
            device.waitForIdle()
        }
        error("No se encontró elemento visible con texto '$text'")
    }

    private fun findClickableAncestor(node: UiObject2): UiObject2? {
        var current: UiObject2? = node
        repeat(4) {
            if (current == null) return null
            if (current.isClickable) return current
            current = current.parent
        }
        return null
    }

    private fun waitForDocumentsUi(): Boolean {
        val docsPattern = Pattern.compile("com\\.(google\\.)?android\\.documentsui")
        val deadline = System.currentTimeMillis() + 45_000L
        while (System.currentTimeMillis() < deadline) {
            device.findObject(By.res("android:id/aerr_wait"))?.let {
                it.click()
                device.waitForIdle()
            }
            if (device.hasObject(By.pkg(docsPattern).depth(0))) {
                return true
            }
            Thread.sleep(250L)
        }
        return false
    }

    private fun selectFileInDocumentsUi(fileName: String) {
        val stem = fileName.removeSuffix(".zip")
        // 1. Si ya está visible en Recientes / lista actual
        if (tapDocumentEntryAndConfirmIfNeeded(fileName, stem)) return

        // 2. Intentar abrir Descargas / Downloads desde drawer o chips
        val drawerBtn = device.findObject(By.descContains("roots"))
            ?: device.findObject(By.descContains("raíc"))
            ?: device.findObject(By.desc("Show roots"))
            ?: device.findObject(By.desc("Mostrar raíces"))
        drawerBtn?.let {
            it.click()
            device.waitForIdle()
        }
        val downloadsItem = device.wait(Until.findObject(By.text("Downloads")), 2_000L)
            ?: device.wait(Until.findObject(By.text("Descargas")), 1_000L)
        if (downloadsItem != null) {
            downloadsItem.click()
            device.waitForIdle()
            if (tapDocumentEntryAndConfirmIfNeeded(fileName, stem)) return
        }

        // 3. Buscar directamente mediante el buscador de DocumentsUI
        val searchIcon = device.findObject(By.res(Pattern.compile(".*option_menu_search")))
            ?: device.findObject(By.desc("Search"))
            ?: device.findObject(By.desc("Buscar"))
        if (searchIcon != null) {
            searchIcon.click()
            device.waitForIdle()
            val edit = device.wait(Until.findObject(By.clazz(android.widget.EditText::class.java)), 5_000L)
            if (edit != null) {
                edit.text = fileName
                device.pressEnter()
                device.waitForIdle()
            }
        }

        check(tapDocumentEntryAndConfirmIfNeeded(fileName, stem, timeoutMs = 8_000L)) {
            "No se encontró '$fileName' en DocumentsUI tras navegar y buscar."
        }
    }

    private fun findClickableFile(
        fileName: String,
        stem: String,
        timeoutMs: Long = 3_500L,
    ): UiObject2? {
        return device.wait(Until.findObject(By.res("android:id/title").text(fileName)), timeoutMs)
            ?: device.wait(Until.findObject(By.res("android:id/title").textContains(stem)), 1_000L)
            ?: device.wait(Until.findObject(By.text(fileName)), 1_000L)
    }

    private fun waitForAppForeground(timeoutMs: Long = 30_000L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            device.findObject(By.res("android:id/aerr_wait"))?.let {
                it.click()
                device.waitForIdle()
            }
            if (device.hasObject(By.pkg(instrumentationContext.packageName).depth(0))) {
                return true
            }
            Thread.sleep(250L)
        }
        return false
    }

    private fun tapDocumentEntryAndConfirmIfNeeded(
        fileName: String,
        stem: String,
        timeoutMs: Long = 3_500L,
    ): Boolean {
        for (attempt in 1..3) {
            try {
                val node = findClickableFile(fileName, stem, timeoutMs) ?: return false
                (findClickableAncestor(node) ?: node).click()
                break
            } catch (_: StaleObjectException) {
                // DocumentsUI can refresh the list between lookup and click.
                if (attempt == 3) return false
                device.waitForIdle()
            }
        }
        device.waitForIdle()
        if (waitForAppForeground(4_000L)) return true

        // El texto accesible puede aparecer como «Select» aunque la interfaz muestre mayúsculas.
        val confirmLabel = Pattern.compile("^(select|seleccionar|open|abrir)$", Pattern.CASE_INSENSITIVE)
        val confirmButton = device.wait(Until.findObject(By.text(confirmLabel)), 4_000L)
        confirmButton?.click()
        return true
    }

    private fun obtainLegacyImportViewModel(
        scenario: ActivityScenario<MainActivity>,
    ): LegacyImportViewModel {
        lateinit var vm: LegacyImportViewModel
        scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)["legacy-import", LegacyImportViewModel::class.java]
        }
        return vm
    }

    private fun waitUntilPhase(
        viewModel: LegacyImportViewModel,
        timeoutMs: Long = 10_000L,
        predicate: (LegacyImportUiState) -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate(viewModel.uiState.value)) return
            Thread.sleep(50L)
        }
        error("Tiempo agotado esperando condición; estado actual=${viewModel.uiState.value.phase}")
    }

    private fun insertDownloadFile(fileName: String, bytes: ByteArray) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = instrumentationContext.contentResolver
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("No se pudo crear entrada sintética en MediaStore.Downloads")
            resolver.openOutputStream(itemUri)?.use { out ->
                out.write(bytes)
            } ?: error("No se pudo escribir el ZIP sintético en MediaStore.Downloads")
            val readyValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(itemUri, readyValues, null, null)
            createdMediaUris += itemUri
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            outFile.writeBytes(bytes)
            createdLegacyFiles += outFile
        }
    }

    private fun readRoomCounts(context: Context): Pair<Int, Int> {
        val dbFile = context.getDatabasePath("ancla.db")
        if (!dbFile.exists()) return 0 to 0
        SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            fun countIfTableExists(tableName: String): Int {
                val exists = db.rawQuery(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name=?",
                    arrayOf(tableName),
                ).use { cursor -> cursor.moveToFirst() && cursor.getInt(0) > 0 }
                if (!exists) return 0
                return db.rawQuery("SELECT COUNT(*) FROM $tableName", null).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getInt(0) else 0
                }
            }
            return countIfTableExists("meditation_sessions") to countIfTableExists("legacy_import_batches")
        }
    }

    private fun syntheticRowJson(
        fileHash: String,
        rowNumber: Int,
        rawDate: String,
        duration: String,
        technique: String?,
    ): String {
        val cells = buildList {
            add("""{"column_name":"Fecha","cell_address":"B$rowNumber","parsed_value":"$rawDate","is_formula":false}""")
            add("""{"column_name":"Duracion","cell_address":"C$rowNumber","parsed_value":"$duration","is_formula":false}""")
            technique?.let {
                add("""{"column_name":"Tipo de meditacion","cell_address":"D$rowNumber","parsed_value":"$it","is_formula":false}""")
            }
        }.joinToString(",")
        return """{"source_file_name":"fixture.xlsx","source_file_sha256":"$fileHash","source_file_size":2048,"workbook_date_system":"1900","sheet_name":"Historial","sheet_index":0,"excel_row_number":$rowNumber,"source_index_value":${rowNumber - 2},"cells":[$cells],"source_reference":"legacy-xlsx:$fileHash:0:$rowNumber"}"""
    }

    private fun buildSyntheticPackageBytes(
        fileHash: String,
        packageId: String,
        rowsJsonl: String,
        rowCount: Int,
        tamperSummary: Boolean,
    ): ByteArray {
        val requiredFiles = listOf(
            "source/workbook.json",
            "source/source_rows.jsonl",
            "analysis/summary.json",
            "analysis/distinct_values.json",
            "analysis/issues.jsonl",
            "analysis/suggested_mappings.json",
            "profiles/applied_profile.json",
            "schemas/manifest.schema.json",
            "schemas/workbook.schema.json",
            "schemas/source_row.schema.json",
            "schemas/issue.schema.json",
            "schemas/mapping.schema.json",
            "metadata/data-dictionary.json",
            "metadata/README.txt",
        )
        val payloads = linkedMapOf<String, ByteArray>()
        requiredFiles.forEach { name ->
            payloads[name] = when (name) {
                "source/source_rows.jsonl" -> rowsJsonl.toByteArray()
                "analysis/issues.jsonl" -> ByteArray(0)
                else -> "{}\n".toByteArray()
            }
        }
        val descriptorsJson = payloads.entries.joinToString(",") { (name, bytes) ->
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            val recordCountPart = when (name) {
                "source/source_rows.jsonl" -> ""","recordCount":$rowCount"""
                "analysis/issues.jsonl" -> ""","recordCount":0"""
                else -> ""
            }
            """{"relativePath":"$name","mediaType":"application/json","byteSize":${bytes.size},"sha256":"$sha"$recordCountPart,"required":true}"""
        }
        val manifestJson = """{"formatName":"$LEGACY_IMPORT_FORMAT_NAME","legacyImportFormatVersion":1,"packageId":"$packageId","createdAt":"2026-08-03T00:00:00Z","sourceFileName":"fixture.xlsx","sourceFileSha256":"$fileHash","sourceFileSize":2048,"workbookDateSystem":"1900","sheetCount":1,"sourceRowCount":$rowCount,"nonEmptyRowCount":$rowCount,"profileId":"diario-meditacion-fdx","profileVersion":1,"importerVersion":"0.1.0","sourceZoneId":"America/La_Paz","files":[$descriptorsJson]}"""
        val out = java.io.ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            entry("manifest.json", manifestJson.toByteArray())
            payloads.forEach { (name, bytes) ->
                val actual = if (tamperSummary && name == "analysis/summary.json") {
                    """{"tampered":true}""".toByteArray()
                } else {
                    bytes
                }
                entry(name, actual)
            }
        }
        return out.toByteArray()
    }
}
