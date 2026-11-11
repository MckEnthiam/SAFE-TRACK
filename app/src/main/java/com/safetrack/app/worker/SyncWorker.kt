package com.safetrack.app.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.safetrack.app.data.local.dao.PendingEvidenceDao
import com.safetrack.app.data.local.dao.PendingPositionDao
import com.safetrack.app.data.remote.SafeTrackApiService
import com.safetrack.app.data.remote.dto.PositionRequest
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val apiService: SafeTrackApiService,
    private val pendingPositionDao: PendingPositionDao,
    private val pendingEvidenceDao: PendingEvidenceDao
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            // 1. Sync pending positions
            val unsyncedPositions = pendingPositionDao.getUnsyncedPositions()
            for (pos in unsyncedPositions) {
                try {
                    val response = apiService.sendPosition(
                        pos.alertId,
                        PositionRequest(pos.latitude, pos.longitude, pos.accuracy)
                    )
                    if (response.isSuccessful) {
                        pendingPositionDao.markAsSynced(listOf(pos.id))
                    }
                } catch (_: Exception) {}
            }

            // 2. Sync pending evidence
            val unsyncedEvidence = pendingEvidenceDao.getUnsyncedEvidence()
            for (ev in unsyncedEvidence) {
                try {
                    val file = File(ev.filePath)
                    if (file.exists() && file.length() > 0) {
                        val requestFile = file.asRequestBody("audio/mp4".toMediaTypeOrNull())
                        val body = MultipartBody.Part.createFormData("evidence", file.name, requestFile)
                        val response = apiService.uploadEvidence(ev.alertId, body)
                        if (response.isSuccessful) {
                            pendingEvidenceDao.markAsSynced(ev.id)
                        }
                    } else {
                        // File missing or empty, clean up
                        pendingEvidenceDao.markAsSynced(ev.id)
                    }
                } catch (_: Exception) {}
            }

            // Clean up synced items
            pendingPositionDao.deleteSynced()
            pendingEvidenceDao.deleteSynced()

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
