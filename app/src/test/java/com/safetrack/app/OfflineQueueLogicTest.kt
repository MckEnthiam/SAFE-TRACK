package com.safetrack.app

import com.safetrack.app.data.local.entity.PendingPositionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class OfflineQueueLogicTest {

    @Test
    fun testPendingPositionCreation() {
        val alertId = UUID.randomUUID().toString()
        val pos = PendingPositionEntity(
            alertId = alertId,
            latitude = 48.8566,
            longitude = 2.3522,
            accuracy = 10.0,
            timestamp = "2026-11-11T08:00:00Z",
            synced = false
        )
        assertFalse(pos.synced)
        assertEquals(alertId, pos.alertId)
        assertEquals(48.8566, pos.latitude, 0.0001)
    }

    @Test
    fun testPendingPositionSyncStatus() {
        val pos = PendingPositionEntity(
            alertId = "alert-123",
            latitude = 48.0,
            longitude = 2.0,
            accuracy = 5.0,
            timestamp = "2026-11-11T08:00:00Z",
            synced = false
        )
        val syncedPos = pos.copy(synced = true)
        assertTrue(syncedPos.synced)
    }
}
