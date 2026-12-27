package bo.com.fdx.mindfulnesslocal.data

import bo.com.fdx.mindfulnesslocal.data.legacyimport.RoomLegacyImportDataSource
import bo.com.fdx.mindfulnesslocal.data.room.RoomCatalogRepository
import bo.com.fdx.mindfulnesslocal.data.room.RoomMeditationRepository
import bo.com.fdx.mindfulnesslocal.data.room.RoomTagRepository
import bo.com.fdx.mindfulnesslocal.data.sync.SyncMutationRecorder
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.repository.TagRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class AnclaDataContainer(
    database: AnclaDatabase,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    onLocalSyncMutation: () -> Unit = {},
) {
    private val syncMutationRecorder = SyncMutationRecorder(
        database = database,
        onMutationCommitted = onLocalSyncMutation,
    )

    val meditationRepository: MeditationRepository = RoomMeditationRepository(
        database = database,
        ioDispatcher = ioDispatcher,
        syncRecorder = syncMutationRecorder,
    )

    val catalogRepository: CatalogRepository = RoomCatalogRepository(
        catalogItemDao = database.catalogItemDao(),
        ioDispatcher = ioDispatcher,
        database = database,
        syncRecorder = syncMutationRecorder,
    )

    val tagRepository: TagRepository = RoomTagRepository(
        tagDao = database.tagDao(),
        ioDispatcher = ioDispatcher,
        database = database,
        syncRecorder = syncMutationRecorder,
    )

    val legacyImportDataSource: RoomLegacyImportDataSource = RoomLegacyImportDataSource(
        database = database,
        ioDispatcher = ioDispatcher,
        syncRecorder = syncMutationRecorder,
    )
}
