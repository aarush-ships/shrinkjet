package com.aarush.shrinkjet.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.aarush.shrinkjet.domain.BitrateCalculator
import com.aarush.shrinkjet.domain.CompressionPreset
import com.aarush.shrinkjet.domain.JobStatus
import com.aarush.shrinkjet.domain.TrimRangeMs
import com.aarush.shrinkjet.domain.VideoJob
import com.aarush.shrinkjet.engine.Media3CompressionEngine
import com.aarush.shrinkjet.worker.CompressionWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ShrinkJetUiState(
    val jobs: List<VideoJob> = emptyList(),
    val preset: CompressionPreset = CompressionPreset.DISCORD_10,
    val customTargetMb: Float = 15f,
    val preferHevc: Boolean = false,
    val preserveMetadata: Boolean = true
)

class ShrinkJetViewModel(app: Application) : AndroidViewModel(app) {

    private val engine = Media3CompressionEngine(app)
    private val workManager = WorkManager.getInstance(app)

    private val _state = MutableStateFlow(ShrinkJetUiState())
    val state: StateFlow<ShrinkJetUiState> = _state.asStateFlow()

    fun addVideos(uris: List<Uri>) {
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = uris.mapNotNull { uri ->
                runCatching { VideoJob(inputUri = uri, metadata = engine.extractMetadata(uri)) }.getOrNull()
            }
            _state.update { it.copy(jobs = it.jobs + loaded) }
        }
    }

    fun selectPreset(preset: CompressionPreset) = _state.update { it.copy(preset = preset) }
    fun setCustomMb(mb: Float) = _state.update { it.copy(customTargetMb = mb.coerceIn(1f, 500f)) }
    fun setPreferHevc(enabled: Boolean) = _state.update { it.copy(preferHevc = enabled) }
    fun setPreserveMetadata(enabled: Boolean) = _state.update { it.copy(preserveMetadata = enabled) }

    fun updateTrim(jobId: String, startMs: Long, endMs: Long) {
        _state.update { st ->
            st.copy(jobs = st.jobs.map { if (it.id == jobId) it.copy(trimRange = TrimRangeMs(startMs, endMs)) else it })
        }
    }

    fun clearCompleted() = _state.update { st -> st.copy(jobs = st.jobs.filter { it.status != JobStatus.COMPLETED }) }

    fun startQueue() {
        val snap = _state.value
        snap.jobs.filter { it.status == JobStatus.QUEUED || it.status == JobStatus.FAILED }.forEach { job ->
            val targetBytes = BitrateCalculator.targetBytesForPreset(snap.preset, job.metadata.sizeBytes, snap.customTargetMb)
            val req = OneTimeWorkRequestBuilder<CompressionWorker>()
                .setInputData(
                    workDataOf(
                        CompressionWorker.KEY_INPUT_URI to job.inputUri.toString(),
                        CompressionWorker.KEY_TARGET_BYTES to targetBytes,
                        CompressionWorker.KEY_TRIM_START_MS to job.trimRange.startMs,
                        CompressionWorker.KEY_TRIM_END_MS to job.trimRange.endMs,
                        CompressionWorker.KEY_PREFER_HEVC to snap.preferHevc,
                        CompressionWorker.KEY_PRESERVE_META to snap.preserveMetadata
                    )
                )
                .build()

            workManager.enqueue(req)
            observeWork(job.id, req.id)
        }
    }

    private fun observeWork(jobId: String, workId: java.util.UUID) {
        viewModelScope.launch {
            workManager.getWorkInfoByIdFlow(workId).collect { info ->
                if (info == null) return@collect
                _state.update { st ->
                    st.copy(jobs = st.jobs.map { j ->
                        if (j.id != jobId) return@map j
                        when (info.state) {
                            WorkInfo.State.RUNNING -> j.copy(
                                status = JobStatus.RUNNING,
                                progress = info.progress.getInt(CompressionWorker.KEY_PROGRESS, j.progress)
                            )
                            WorkInfo.State.SUCCEEDED -> j.copy(
                                status = JobStatus.COMPLETED,
                                progress = 100,
                                outputUri = info.outputData.getString(CompressionWorker.KEY_OUTPUT_URI)?.let(Uri::parse),
                                outputSizeBytes = info.outputData.getLong(CompressionWorker.KEY_OUTPUT_BYTES, 0L),
                                usedCodec = info.outputData.getString(CompressionWorker.KEY_USED_CODEC),
                                fallbackUsed = info.outputData.getBoolean(CompressionWorker.KEY_FALLBACK_USED, false)
                            )
                            WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> j.copy(
                                status = JobStatus.FAILED,
                                errorMessage = info.outputData.getString(CompressionWorker.KEY_ERROR) ?: "Failed"
                            )
                            else -> j
                        }
                    })
                }
            }
        }
    }
}
