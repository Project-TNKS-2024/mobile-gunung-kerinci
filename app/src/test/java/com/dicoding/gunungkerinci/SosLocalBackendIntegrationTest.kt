package com.dicoding.gunungkerinci

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dicoding.gunungkerinci.data.local.TnksDatabase
import com.dicoding.gunungkerinci.data.local.sos.PendingSosEntity
import com.dicoding.gunungkerinci.data.repository.SosRepository
import com.dicoding.gunungkerinci.data.repository.SosSessionStore
import com.dicoding.gunungkerinci.data.sync.SosOutboxSynchronizer
import com.dicoding.gunungkerinci.network.ApiService
import com.dicoding.gunungkerinci.pref.UserPreference
import com.dicoding.gunungkerinci.ui.panic_button.PanicButtonViewModel
import com.google.gson.Gson
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

/** Uses the real local Laravel API + tnks_local transaction fixture; never production. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@LooperMode(LooperMode.Mode.PAUSED)
class SosLocalBackendIntegrationTest {
    private data class Fixture(val token: String, val nextToken: String, val owner: String, val marker: String)

    // Tes bersyarat fixture lokal: antrean, login ulang, dan dua sync paralel.
    @Test
    fun `offline SOS recovers after renewed login without duplicate sends and updates the screen`() = runBlocking {
        val path = System.getenv("TNKS_SOS_FIXTURE")
        assumeTrue("Start tools/sos-local-backend.php and set TNKS_SOS_FIXTURE", !path.isNullOrBlank())
        val fixture = Gson().fromJson(File(path!!).readText(), Fixture::class.java)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, TnksDatabase::class.java).allowMainThreadQueries().build()
        val dao = database.pendingSosDao()
        val prefs = UserPreference(context)
        val sessions = SosSessionStore(context)
        val api = api("http://127.0.0.1:18024/")
        val repository = SosRepository(api, dao, sessions)
        val stores = androidx.lifecycle.ViewModelStore()
        val client = OkHttpClient()
        fun control(path: String): String = client.newCall(Request.Builder().url("http://127.0.0.1:18024/__fixture/$path").build()).execute().use {
            check(it.isSuccessful) { "Local fixture control failed" }; it.body.string()
        }
        try {
            prefs.saveToken(fixture.token)
            assertEquals(fixture.owner, repository.resolveOwner(fixture.token))
            assertTrue(repository.savePendingSos(fixture.token, -1.6975, 101.2635, "high", fixture.marker))
            // A different owner's queue must never be sent with this account.
            dao.upsert(PendingSosEntity("other-account", -1.7, 101.2, "low", "other", 0, ownerKey = "user:other"))
            val screen = PanicButtonViewModel(repository).also { stores.put("screen", it) }
            screen.loadActive(fixture.token)
            awaitUi { screen.uiState.value.queuedOffline }

            // Network failure leaves the actual persisted queue retryable, with a truthful reason.
            assertTrue(SosOutboxSynchronizer(api("http://127.0.0.1:18025/"), dao, sessions).sync(fixture.token))
            awaitUi { screen.uiState.value.deliveryMessage?.contains("Koneksi ke server terganggu") == true }
            assertEquals("FAILED", dao.observeLatest(fixture.owner).first()!!.syncStatus)
            assertTrue(control("state").contains("\"sos\":0"))

            // Token expires while offline; the original queue must survive logout/login.
            control("revoke")
            assertTrue(SosOutboxSynchronizer(api, dao, sessions).sync(fixture.token))
            awaitUi { screen.uiState.value.deliveryMessage?.contains("401") == true }
            prefs.clearToken()
            prefs.saveToken(fixture.nextToken)
            val afterLogin = PanicButtonViewModel(repository).also { stores.put("afterLogin", it) }
            afterLogin.loadActive(fixture.nextToken)
            awaitUi { afterLogin.uiState.value.queuedOffline }

            // Recovery and delayed retry can overlap; only one real SOS may reach MySQL.
            val recovery = SosOutboxSynchronizer(api, dao, sessions)
            val results = listOf(async(Dispatchers.IO) { recovery.sync(fixture.nextToken) },
                async(Dispatchers.IO) { recovery.sync(fixture.nextToken) }).awaitAll()
            assertEquals(listOf(false, false), results)
            awaitUi { !afterLogin.uiState.value.queuedOffline && afterLogin.uiState.value.activeSos != null }
            assertTrue(control("state").contains("\"sos\":1"))
            assertEquals("PENDING", dao.observeLatest("user:other").first()!!.syncStatus)
            println("LOCAL_MYSQL_SOS_OK: offline -> FAILED -> 401 -> renewed session -> SENT; 1 server record")
        } finally {
            stores.clear()
            shadowOf(Looper.getMainLooper()).idle()
            prefs.clearToken()
            database.close()
        }
    }

    private fun api(url: String): ApiService = Retrofit.Builder().baseUrl(url)
        .client(OkHttpClient.Builder().connectTimeout(2, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS).build())
        .addConverterFactory(GsonConverterFactory.create()).build().create(ApiService::class.java)

    private fun awaitUi(predicate: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(20)
        }
        assertTrue("UI did not reach expected SOS delivery state", predicate())
    }
}
