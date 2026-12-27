package bo.com.fdx.mindfulnesslocal.domain.architecture

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DomainBoundaryTest {
    @Test
    fun domainClasspathDoesNotExposeAndroidRoomDataDatabaseOrApp() {
        assertClassAbsent("android.content.Context")
        assertClassAbsent("androidx.room.RoomDatabase")
        assertClassAbsent("bo.com.fdx.mindfulnesslocal.data.AnclaDataContainer")
        assertClassAbsent("bo.com.fdx.mindfulnesslocal.database.AnclaDatabase")
        assertClassAbsent("bo.com.fdx.mindfulnesslocal.MainActivity")
    }

    @Test
    fun repositoryContractsExistOnlyInDomainSourceSet() {
        val root = File(System.getProperty("user.dir")).parentFile.parentFile
        val dataMain = root.resolve("core/data/src/main/kotlin")
        val domainMain = root.resolve("core/domain/src/main/kotlin")

        assertTrue(domainMain.resolve("bo/com/fdx/mindfulnesslocal/domain/repository/MeditationRepository.kt").isFile)
        assertTrue(domainMain.resolve("bo/com/fdx/mindfulnesslocal/domain/repository/CatalogRepository.kt").isFile)
        assertTrue(domainMain.resolve("bo/com/fdx/mindfulnesslocal/domain/repository/TagRepository.kt").isFile)
        assertFalse(
            dataMain.resolve("bo/com/fdx/mindfulnesslocal/data/repository")
                .walkTopDown()
                .any { it.isFile && it.extension == "kt" },
        )
    }

    private fun assertClassAbsent(className: String) {
        assertFalse(runCatching { Class.forName(className) }.isSuccess, "$className leaked into :core:domain")
    }
}
