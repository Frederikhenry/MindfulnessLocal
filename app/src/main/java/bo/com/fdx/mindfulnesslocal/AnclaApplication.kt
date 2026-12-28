package bo.com.fdx.mindfulnesslocal

import android.app.Application
import bo.com.fdx.mindfulnesslocal.di.AnclaAppGraph
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputeHabitAndValueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.feature.habits.HabitPreferencesStore
import bo.com.fdx.mindfulnesslocal.feature.habits.HabitReminderHost
import bo.com.fdx.mindfulnesslocal.sync.SyncWorkRunnerHost
import java.time.ZoneId

class AnclaApplication : Application(), SyncWorkRunnerHost, HabitReminderHost {
    val appGraph: AnclaAppGraph by lazy {
        AnclaAppGraph(applicationContext)
    }

    override fun syncRepositoryForWorker(): SyncRepository = appGraph.syncRepository()

    override fun habitPreferencesStore(): HabitPreferencesStore = appGraph.habitPreferencesStore()

    override fun observeActiveSessionsForReminder(): ObserveActiveSessionsUseCase = appGraph.observeActiveSessions()

    override fun observeTechniquesForReminder(): ObserveAllTechniquesUseCase = appGraph.observeAllTechniques()

    override fun computeHabitAndValueForReminder(): ComputeHabitAndValueUseCase = appGraph.computeHabitAndValue()

    override fun timeProviderForReminder(): TimeProvider = appGraph.timeProvider()

    override fun zoneIdForReminder(): ZoneId = appGraph.zoneId()
}
