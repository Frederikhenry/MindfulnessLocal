package bo.com.fdx.mindfulnesslocal

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import bo.com.fdx.mindfulnesslocal.data.backup.RoomPortableBackupDataSource
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.entity.CatalogItemEntity
import bo.com.fdx.mindfulnesslocal.database.entity.MeditationSessionEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionAssessmentEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionObservationEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionTagEntity
import bo.com.fdx.mindfulnesslocal.database.entity.TagEntity
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityState
import bo.com.fdx.mindfulnesslocal.feature.continuity.ContinuityStateStore
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

class ContinuityTestHarnessActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val verify = intent.getBooleanExtra("verify", false)
        val result = runCatching {
            runBlocking {
                withContext(Dispatchers.IO) {
                    val database = AnclaDatabase.build(applicationContext)
                    try {
                        if (!verify) seed(database) else verify(database)
                    } finally {
                        database.close()
                    }
                }
            }
        }
        val message = result.fold(
            onSuccess = {
                Log.i(LOG_TAG, it)
                it
            },
            onFailure = {
                Log.e(LOG_TAG, "CONTINUITY_DATASET_FAIL", it)
                "CONTINUITY_DATASET_FAIL"
            },
        )
        setContent { MaterialTheme { Text(message) } }
    }

    private fun seed(database: AnclaDatabase): String {
        database.runInTransaction {
            database.sessionTagDao().deleteAll()
            database.sessionObservationDao().deleteAll()
            database.sessionAssessmentDao().deleteAll()
            database.meditationSessionDao().deleteAll()
            database.tagDao().deleteAll()
            database.catalogItemDao().deleteAll()
            database.catalogItemDao().insertAll(DATASET_CATALOG)
            database.tagDao().insert(DATASET_TAG)
            database.meditationSessionDao().insertAll(DATASET_SESSIONS)
            database.sessionAssessmentDao().insertAll(DATASET_ASSESSMENTS)
            database.sessionObservationDao().insertAll(DATASET_OBSERVATIONS)
            database.sessionTagDao().linkAll(DATASET_LINKS)
        }
        ContinuityStateStore(applicationContext).save(
            ContinuityState(
                automaticBackupEnabled = true,
                backupTreeUri = "content://synthetic.continuity/tree/d7b-c2",
                lastVerifiedBackupName = "Ancla-auto-synthetic.zip",
                dataRevision = 42,
                lastBackedUpRevision = 41,
                firstRunDecisionCompleted = true,
            ),
        )
        val snapshot = runBlocking { RoomPortableBackupDataSource(applicationContext, database).readCompleteBackupSnapshot() }
        return "CONTINUITY_DATASET_SEEDED SHA256=${logicalSha256(snapshot)}"
    }

    private fun verify(database: AnclaDatabase): String {
        val source = runBlocking { RoomPortableBackupDataSource(applicationContext, database).readCompleteBackupSnapshot() }
        check(source.meditationSessions.map { it.id }.toSet() == DATASET_SESSIONS.map { it.id }.toSet())
        check(source.catalogItems.size == 3 && source.catalogItems.any { it.canonicalKey == "user.technique.synthetic" && !it.isActive })
        check(source.sessionAssessments.size == 2 && source.sessionAssessments.any { it.moodScore == null } && source.sessionAssessments.any { it.moodScore == 0 })
        check(source.sessionObservations.size == 2 && source.tags.size == 1 && source.sessionTags.size == 1)
        check(source.meditationSessions.single { it.deletedAt != null }.status == "DELETED")
        check(!File(applicationContext.applicationInfo.dataDir, "shared_prefs/${ContinuityStateStore.PREFERENCES_NAME}.xml").exists())
        check(applicationContext.databaseList().none { it.startsWith("ancla-restore-staging-") })
        return "CONTINUITY_DATASET_VERIFIED SHA256=${logicalSha256(source)} CONTINUITY_EXCLUSIONS_VERIFIED"
    }

    private fun logicalSha256(data: bo.com.fdx.mindfulnesslocal.backup.PortableBackupDataV1): String {
        val canonical = listOf(
            data.meditationSessions.sortedBy { it.id },
            data.sessionAssessments.sortedWith(compareBy({ it.sessionId }, { it.moment }, { it.id })),
            data.catalogItems.sortedWith(compareBy({ it.category }, { it.canonicalKey }, { it.id })),
            data.sessionObservations.sortedWith(compareBy({ it.sessionId }, { it.category }, { it.id })),
            data.tags.sortedWith(compareBy({ it.normalizedName }, { it.id })),
            data.sessionTags.sortedWith(compareBy({ it.sessionId }, { it.tagId })),
        ).joinToString(separator = "\n") { rows -> rows.joinToString(separator = "\n") }
        return MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8)).joinToString("") { "%02X".format(it) }
    }

    companion object {
        private const val LOG_TAG = "ContinuityTest"
        private const val CREATED_AT = "2026-08-02T12:00:00Z"
        private val TECHNIQUE_SYSTEM_ID = "11111111-1111-4111-8111-111111111111"
        private val TECHNIQUE_CUSTOM_ID = "22222222-2222-4222-8222-222222222222"
        private val SESSION_DATE_ONLY_ID = "33333333-3333-4333-8333-333333333333"
        private val SESSION_DATE_TIME_ID = "44444444-4444-4444-8444-444444444444"
        private val ASSESSMENT_BEFORE_ID = "55555555-5555-4555-8555-555555555555"
        private val ASSESSMENT_AFTER_ID = "66666666-6666-4666-8666-666666666666"
        private val OBSERVATION_ID = "77777777-7777-4777-8777-777777777777"
        private val CUSTOM_OBSERVATION_ID = "88888888-8888-4888-8888-888888888888"
        private val TAG_ID = "99999999-9999-4999-8999-999999999999"

        private val DATASET_CATALOG = listOf(
            CatalogItemEntity(TECHNIQUE_SYSTEM_ID, "TECHNIQUE", "system.technique.breath", "Respiración", null, true, true, 0, CREATED_AT, CREATED_AT),
            CatalogItemEntity(TECHNIQUE_CUSTOM_ID, "TECHNIQUE", "user.technique.synthetic", "Técnica sintética", "Descripción sintética", false, false, 1, CREATED_AT, CREATED_AT),
            CatalogItemEntity(CUSTOM_OBSERVATION_ID, "CONTEXT", "user.observation.synthetic", "Opción personalizada", null, false, true, 0, CREATED_AT, CREATED_AT),
        )
        private val DATASET_TAG = TagEntity(TAG_ID, "continuity", "Continuidad", CREATED_AT, CREATED_AT)
        private val DATASET_SESSIONS = listOf(
            MeditationSessionEntity(SESSION_DATE_ONLY_ID, "2026-08-02", null, null, "DATE_ONLY", "America/La_Paz", null, 600, TECHNIQUE_SYSTEM_ID, "COMPLETED", "Nota sintética", "Gratitud sintética", "MANUAL", null, CREATED_AT, CREATED_AT, null, "1.0.0"),
            MeditationSessionEntity(SESSION_DATE_TIME_ID, "2026-08-02", CREATED_AT, "2026-08-02T12:10:00Z", "DATE_TIME", "America/La_Paz", 600, 600, TECHNIQUE_CUSTOM_ID, "DELETED", null, null, "MANUAL", null, CREATED_AT, CREATED_AT, "2026-08-02T12:20:00Z", "1.0.0"),
        )
        private val DATASET_ASSESSMENTS = listOf(
            SessionAssessmentEntity(ASSESSMENT_BEFORE_ID, SESSION_DATE_ONLY_ID, "BEFORE", null, 2, null, null, null, 0, 1, CREATED_AT, CREATED_AT),
            SessionAssessmentEntity(ASSESSMENT_AFTER_ID, SESSION_DATE_ONLY_ID, "AFTER", 0, null, 3, null, null, null, 1, CREATED_AT, CREATED_AT),
        )
        private val DATASET_OBSERVATIONS = listOf(
            SessionObservationEntity(OBSERVATION_ID, SESSION_DATE_ONLY_ID, "CONTEXT", CUSTOM_OBSERVATION_ID, null, true, 0, "MANUAL", CREATED_AT),
            SessionObservationEntity("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", SESSION_DATE_ONLY_ID, "CUSTOM", null, "Observación sintética", false, null, "MANUAL", CREATED_AT),
        )
        private val DATASET_LINKS = listOf(SessionTagEntity(SESSION_DATE_ONLY_ID, TAG_ID, CREATED_AT))
    }
}
