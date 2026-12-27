package bo.com.fdx.mindfulnesslocal.data.continuity

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.database.entity.CatalogItemEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomUserDataPresenceSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName = "ancla-d7b-presence-test.db"
    private var database: AnclaDatabase? = null

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
        database = AnclaDatabase.build(context, databaseName)
    }

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun systemCatalogDoesNotCountButCustomCatalogDoes() = kotlinx.coroutines.runBlocking {
        val source = RoomUserDataPresenceSource(requireNotNull(database))
        database!!.catalogItemDao().insert(CatalogItemEntity("11111111-1111-4111-8111-111111111111", "TECHNIQUE", "system.technique.breath", "Respiración", null, true, true, 0, NOW, NOW))
        assertEquals(UserDataPresence.EMPTY_USER_DATA, source.detect())
        database!!.catalogItemDao().insert(CatalogItemEntity("22222222-2222-4222-8222-222222222222", "TECHNIQUE", "user.technique.synthetic", "Sintética", null, false, true, 0, NOW, NOW))
        assertEquals(UserDataPresence.HAS_USER_DATA, source.detect())
    }

    companion object {
        private const val NOW = "2026-08-02T12:00:00Z"
    }
}
