package bo.com.fdx.mindfulnesslocal.feature.continuity

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContinuityWorkManagerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val workManager = WorkManager.getInstance(context)

    @Before
    fun setUp() {
        workManager.cancelUniqueWork(WorkManagerContinuityWorkScheduler.CONTINUITY_WORK_NAME).result.get()
    }

    @After
    fun tearDown() {
        workManager.cancelUniqueWork(WorkManagerContinuityWorkScheduler.CONTINUITY_WORK_NAME).result.get()
    }

    @Test
    fun changeSchedulerKeepsOneUniqueDelayedWork() {
        val scheduler = WorkManagerContinuityWorkScheduler(context)
        scheduler.scheduleDebouncedBackup()
        scheduler.scheduleDebouncedBackup()
        val infos = workManager.getWorkInfosForUniqueWork(WorkManagerContinuityWorkScheduler.CONTINUITY_WORK_NAME).get()
        assertEquals(1, infos.size)
        assertTrue(infos.single().state == WorkInfo.State.ENQUEUED || infos.single().state == WorkInfo.State.RUNNING)
    }
}
