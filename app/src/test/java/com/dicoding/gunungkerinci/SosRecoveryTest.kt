package com.dicoding.gunungkerinci

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.workDataOf
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.dicoding.gunungkerinci.data.sync.SyncScheduler
import com.dicoding.gunungkerinci.data.sync.PendingSosSyncWorker
import com.dicoding.gunungkerinci.data.sync.SosSyncRecoveryMonitor
import com.dicoding.gunungkerinci.pref.UserPreference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SosRecoveryTest {
    // Periksa penjadwalan recovery tetap unik saat dipanggil berulang.
    @Test
    fun `opening SOS repeatedly does not chain recovery behind unfinished work`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        val scheduler = SyncScheduler(context)
        scheduler.scheduleSosSync()
        scheduler.scheduleSosSync()
        val work = WorkManager.getInstance(context).getWorkInfosForUniqueWork("tnks_sos_recovery").get()
        assertEquals("Recovery must stay one independent request, not append a blocked child", 1, work.size)
        assertFalse(work.any { it.state == WorkInfo.State.BLOCKED })
    }

    // Periksa recovery terpisah dari antrean lama dan retry.
    @Test
    fun `recovery bypasses legacy chain and retry queue without cancelling them`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        val manager = WorkManager.getInstance(context)
        val legacy = OneTimeWorkRequestBuilder<PendingSosSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        manager.enqueueUniqueWork("tnks_sos_sync", ExistingWorkPolicy.APPEND_OR_REPLACE, legacy).result.get()
        val scheduler = SyncScheduler(context)
        scheduler.scheduleSosRetry()
        scheduler.scheduleSosSync()
        val recovery = manager.getWorkInfosForUniqueWork("tnks_sos_recovery").get().single()
        assertEquals(WorkInfo.State.ENQUEUED, recovery.state)
        assertEquals(WorkInfo.State.ENQUEUED, manager.getWorkInfosForUniqueWork("tnks_sos_retry").get().single().state)
        assertEquals(WorkInfo.State.ENQUEUED, manager.getWorkInfoById(legacy.id).get()!!.state)
    }

    // Periksa pemisahan hasil worker recovery dan jalur retry.
    @Test
    fun `recovery failure schedules persistent retry without putting recovery into backoff`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        UserPreference(context).clearToken()
        val worker = TestListenableWorkerBuilder<PendingSosSyncWorker>(context)
            .setInputData(workDataOf(SyncScheduler.SOS_RECOVERY to true)).build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        assertEquals(1, WorkManager.getInstance(context).getWorkInfosForUniqueWork("tnks_sos_retry").get().size)
        val retry = TestListenableWorkerBuilder<PendingSosSyncWorker>(context).build()
        assertEquals(ListenableWorker.Result.retry(), retry.doWork())
    }

    // Simulasikan Activity kembali dan jaringan pulih memakai Robolectric.
    @Test
    fun `returning after login and reconnecting both wake recovery without opening SOS`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        val manager = WorkManager.getInstance(context)
        UserPreference(context).saveToken("local-network-test-session")
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val before = shadowOf(connectivity).networkCallbacks.toSet()
        val monitor = SosSyncRecoveryMonitor(context)
        try {
            monitor.start()
            assertEquals(1, manager.getWorkInfosForUniqueWork("tnks_sos_recovery").get().size)
            manager.cancelUniqueWork("tnks_sos_recovery").result.get()
            val listener = (shadowOf(connectivity).networkCallbacks.toSet() - before).single()
            val network = org.robolectric.shadows.ShadowNetwork.newInstance(24)
            val capabilities = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
            shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            listener.onCapabilitiesChanged(network, capabilities)
            assertEquals(1, manager.getWorkInfosForUniqueWork("tnks_sos_recovery").get().count { !it.state.isFinished })
        } finally {
            monitor.stop()
            UserPreference(context).clearToken()
        }
        assertEquals(before, shadowOf(connectivity).networkCallbacks.toSet())
    }
}
