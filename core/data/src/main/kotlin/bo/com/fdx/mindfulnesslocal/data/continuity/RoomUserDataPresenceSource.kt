package bo.com.fdx.mindfulnesslocal.data.continuity

import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import java.util.concurrent.Callable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class UserDataPresence {
    HAS_USER_DATA,
    EMPTY_USER_DATA,
    UNKNOWN_ERROR,
}

class RoomUserDataPresenceSource(
    private val database: AnclaDatabase,
) {
    suspend fun detect(): UserDataPresence = withContext(Dispatchers.IO) {
        runCatching {
            database.runInTransaction(Callable {
                val userDataCount = database.meditationSessionDao().countAll() +
                    database.sessionAssessmentDao().countAll() +
                    database.sessionObservationDao().countAll() +
                    database.tagDao().countAll() +
                    database.sessionTagDao().countAll() +
                    database.catalogItemDao().countUserCreated()
                if (userDataCount > 0) UserDataPresence.HAS_USER_DATA else UserDataPresence.EMPTY_USER_DATA
            })
        }.getOrElse { UserDataPresence.UNKNOWN_ERROR }
    }
}
