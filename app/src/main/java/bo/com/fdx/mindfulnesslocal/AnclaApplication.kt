package bo.com.fdx.mindfulnesslocal

import android.app.Application
import bo.com.fdx.mindfulnesslocal.di.AnclaAppGraph
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import bo.com.fdx.mindfulnesslocal.sync.SyncWorkRunnerHost

class AnclaApplication : Application(), SyncWorkRunnerHost {
    val appGraph: AnclaAppGraph by lazy {
        AnclaAppGraph(applicationContext)
    }

    override fun syncRepositoryForWorker(): SyncRepository = appGraph.syncRepository()
}
