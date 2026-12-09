package com.dicoding.gunungkerinci

import com.dicoding.gunungkerinci.data.local.sos.PendingSosEntity
import com.dicoding.gunungkerinci.ui.panic_button.pendingSosMessage
import org.junit.Assert.*
import org.junit.Test

class SosDeliveryStatusTest {
    private val pending = PendingSosEntity("test", -1.7, 101.2, "high", null, 0, ownerKey = "user:test")

    @Test fun `delivery messages distinguish waiting sending failure acceptance and rejection`() {
        assertTrue(pendingSosMessage(pending)!!.contains("menunggu pengiriman otomatis"))
        assertEquals("Sedang mengirim SOS ke server…", pendingSosMessage(pending.copy(syncStatus = "SYNCING")))
        val failed = pendingSosMessage(pending.copy(syncStatus = "FAILED", rejectionReason = "HTTP 401"))!!
        assertTrue(failed.contains("401"))
        assertFalse(failed.contains("menunggu koneksi"))
        assertEquals("SOS terkirim ke server.", pendingSosMessage(pending.copy(syncStatus = "SENT")))
        assertEquals("SOS ditolak server (HTTP 403).", pendingSosMessage(pending.copy(syncStatus = "REJECTED", rejectionReason = "SOS ditolak server (HTTP 403).")))
        assertNull(pendingSosMessage(null))
    }
}
