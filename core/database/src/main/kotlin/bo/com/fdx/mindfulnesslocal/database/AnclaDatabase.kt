package bo.com.fdx.mindfulnesslocal.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import bo.com.fdx.mindfulnesslocal.database.dao.CatalogItemDao
import bo.com.fdx.mindfulnesslocal.database.dao.LegacyImportDao
import bo.com.fdx.mindfulnesslocal.database.dao.MeditationSessionDao
import bo.com.fdx.mindfulnesslocal.database.dao.SessionAssessmentDao
import bo.com.fdx.mindfulnesslocal.database.dao.SessionGraphDao
import bo.com.fdx.mindfulnesslocal.database.dao.SessionObservationDao
import bo.com.fdx.mindfulnesslocal.database.dao.SessionTagDao
import bo.com.fdx.mindfulnesslocal.database.dao.SyncDao
import bo.com.fdx.mindfulnesslocal.database.dao.TagDao
import bo.com.fdx.mindfulnesslocal.database.entity.CatalogItemEntity
import bo.com.fdx.mindfulnesslocal.database.entity.LegacyImportBatchEntity
import bo.com.fdx.mindfulnesslocal.database.entity.LegacyImportRecordEntity
import bo.com.fdx.mindfulnesslocal.database.entity.MeditationSessionEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionAssessmentEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionObservationEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SessionTagEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SyncMetadataEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SyncOutboxEntity
import bo.com.fdx.mindfulnesslocal.database.entity.SyncTombstoneEntity
import bo.com.fdx.mindfulnesslocal.database.entity.TagEntity

const val ANCLA_DATABASE_NAME: String = "ancla.db"
const val ANCLA_DATABASE_VERSION: Int = 3

@Database(
    entities = [
        MeditationSessionEntity::class,
        SessionAssessmentEntity::class,
        CatalogItemEntity::class,
        SessionObservationEntity::class,
        TagEntity::class,
        SessionTagEntity::class,
        LegacyImportBatchEntity::class,
        LegacyImportRecordEntity::class,
        SyncOutboxEntity::class,
        SyncMetadataEntity::class,
        SyncTombstoneEntity::class,
    ],
    version = ANCLA_DATABASE_VERSION,
    exportSchema = true,
)
abstract class AnclaDatabase : RoomDatabase() {
    abstract fun meditationSessionDao(): MeditationSessionDao
    abstract fun sessionAssessmentDao(): SessionAssessmentDao
    abstract fun catalogItemDao(): CatalogItemDao
    abstract fun sessionObservationDao(): SessionObservationDao
    abstract fun tagDao(): TagDao
    abstract fun sessionTagDao(): SessionTagDao
    abstract fun sessionGraphDao(): SessionGraphDao
    abstract fun legacyImportDao(): LegacyImportDao
    abstract fun syncDao(): SyncDao

    companion object {
        fun build(context: Context): AnclaDatabase =
            build(context, ANCLA_DATABASE_NAME)

        fun build(context: Context, databaseName: String): AnclaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AnclaDatabase::class.java,
                databaseName,
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    }
}
