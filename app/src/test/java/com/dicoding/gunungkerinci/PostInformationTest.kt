package com.dicoding.gunungkerinci

import com.dicoding.gunungkerinci.data.local.checkpoint.TrackingPostDao
import com.dicoding.gunungkerinci.data.local.checkpoint.TrackingPostEntity
import com.dicoding.gunungkerinci.data.repository.TrackingRepository
import com.dicoding.gunungkerinci.model.BaseResponse
import com.dicoding.gunungkerinci.model.TrackingPost
import com.dicoding.gunungkerinci.network.ApiService
import com.dicoding.gunungkerinci.ui.pelacakan_jejak.CheckpointState
import com.dicoding.gunungkerinci.ui.pelacakan_jejak.JejakCheckpointUi
import com.dicoding.gunungkerinci.ui.pelacakan_jejak.LocationDetailUiMapper
import com.google.gson.Gson
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Response

class PostInformationTest {
    private fun post() = TrackingPost(42, "Shelter", 3, "-1.7", "101.2", altitude = 2505,
        distanceToSummitM = 3500, waterSourceStatus = "Tidak tersedia", campingStatus = "Tidak boleh")

    private fun checkpoint() = JejakCheckpointUi(emptyList(), "Shelter", "", CheckpointState.Upcoming,
        postId = 42, order = 1, altitude = 100)

    @Test fun `detail follows matching post id instead of position or fixed labels`() {
        val wrong = post().copy(id = 9, urutan = 1, waterSourceStatus = "Tersedia", campingStatus = "Boleh")
        val ui = LocationDetailUiMapper.fromCheckpoint(checkpoint(), listOf(wrong, post()))
        assertEquals("Tidak tersedia", ui.waterSourceStatus)
        assertEquals("Tidak boleh", ui.campingStatus)
        assertEquals("2505 Mdpl", ui.altitudeText)
        assertEquals("3,5 km", ui.distanceToSummitText)
    }

    @Test fun `empty data remains unknown and zero distance remains zero`() {
        val unknown = post().copy(waterSourceStatus = null, campingStatus = " ", distanceToSummitM = 0, altitude = 0)
        val ui = LocationDetailUiMapper.fromCheckpoint(checkpoint(), listOf(unknown))
        assertEquals("Belum diketahui", ui.waterSourceStatus)
        assertEquals("Belum diketahui", ui.campingStatus)
        assertEquals("0 m", ui.distanceToSummitText)
        assertEquals("0 Mdpl", ui.altitudeText)
        assertEquals("Belum diketahui", LocationDetailUiMapper.fromCheckpoint(null).waterSourceStatus)
        assertEquals("Belum diketahui", LocationDetailUiMapper.fromCheckpoint(checkpoint().copy(postId = 999), listOf(post())).campingStatus)
    }

    @Test fun `server fields survive online save and offline reload`() = runBlocking {
        val source = Gson().fromJson("""{"id":42,"nama":"Shelter","urutan":3,"latitude":"-1.7","longitude":"101.2","altitude":2505,"radius_meter":150,"distance_to_summit_m":3500,"water_source_status":"Tidak tersedia","camping_status":"Tidak boleh"}""", TrackingPost::class.java)
        var online = true
        val api = Proxy.newProxyInstance(ApiService::class.java.classLoader, arrayOf(ApiService::class.java)) { _, method, _ ->
            check(method.name == "getTrackingPosts")
            if (!online) throw IOException("offline")
            Response.success(BaseResponse(success = true, data = listOf(source)))
        } as ApiService
        val dao = MemoryPosts()
        val repository = TrackingRepository(api, dao)
        assertEquals(source, repository.getPosts("token", 10).getOrThrow().single())
        assertEquals("Tidak tersedia", dao.getByGate(10).single().waterSourceStatus)
        online = false
        val cached = repository.getPosts("token", 10).getOrThrow().single()
        assertEquals(source, cached)
        val ui = LocationDetailUiMapper.fromCheckpoint(checkpoint(), listOf(cached))
        assertEquals("Tidak boleh", ui.campingStatus)
        assertEquals("Tidak tersedia", ui.waterSourceStatus)
    }

    private class MemoryPosts : TrackingPostDao {
        private val rows = mutableListOf<TrackingPostEntity>()
        override suspend fun deleteMissing(gateId: Int, ids: List<Int>) { rows.removeAll { it.gateId == gateId && it.id !in ids } }
        override suspend fun upsertAll(posts: List<TrackingPostEntity>) {
            rows.removeAll { row -> posts.any { it.id == row.id } }
            rows.addAll(posts)
        }
        override suspend fun getByGate(gateId: Int) = rows.filter { it.gateId == gateId }.sortedBy { it.urutan }
        override suspend fun getByQrCode(qrCodeValue: String) = rows.firstOrNull { it.qrCodeValue == qrCodeValue }
        override suspend fun getActivePosts(gateId: Int, status: String) = rows.filter { it.gateId == gateId && it.status == status }
    }
}
