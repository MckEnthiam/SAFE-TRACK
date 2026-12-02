package com.safetrack.app.service

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import com.safetrack.app.util.PermissionHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioRecorderService @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var mediaRecorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var isRecording = false

    private val _recordedSegmentFlow = MutableSharedFlow<File>(extraBufferCapacity = 8)
    val recordedSegmentFlow: SharedFlow<File> = _recordedSegmentFlow.asSharedFlow()

    @Suppress("DEPRECATION")
    @Synchronized
    fun startSegment(alertId: String): File? {
        if (!PermissionHelper.hasPermission(context, android.Manifest.permission.RECORD_AUDIO)) {
            return null
        }

        // Un segment déjà en cours est d'abord finalisé (il reste sur le disque)
        if (isRecording) stopSegment()

        val outputDir = File(context.filesDir, "audio_evidence/$alertId").apply { mkdirs() }
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val audioFile = File(outputDir, "AUD_${timeStamp}.m4a")
        currentFile = audioFile

        try {
            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64000)
                setAudioSamplingRate(44100)
                setOutputFile(audioFile.absolutePath)
                prepare()
                start()
            }
            isRecording = true
            return audioFile
        } catch (e: Exception) {
            e.printStackTrace()
            isRecording = false
            currentFile = null
            return null
        }
    }

    @Synchronized
    fun stopSegment(): File? {
        val file = currentFile
        try {
            if (isRecording) {
                mediaRecorder?.apply {
                    stop()
                    release()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            mediaRecorder = null
            isRecording = false
            currentFile = null
        }

        if (file != null && file.exists() && file.length() > 0) {
            _recordedSegmentFlow.tryEmit(file)
            return file
        }
        return null
    }

    fun stopRecording() {
        stopSegment()
    }
}
