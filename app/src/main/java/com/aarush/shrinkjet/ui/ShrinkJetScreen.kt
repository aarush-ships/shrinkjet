package com.aarush.shrinkjet.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aarush.shrinkjet.domain.CompressionPreset
import com.aarush.shrinkjet.domain.JobStatus
import com.aarush.shrinkjet.domain.VideoJob

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShrinkJetScreen(viewModel: ShrinkJetViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) viewModel.addVideos(uris)
    }

    Scaffold { pad ->
        Column(
            modifier = Modifier.fillMaxSize().padding(pad).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("ShrinkJet", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text("Hardware Media3 video compression. 100% offline.", style = MaterialTheme.typography.bodyMedium)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompressionPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = state.preset == preset,
                        onClick = { viewModel.selectPreset(preset) },
                        label = { Text(preset.label) }
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Prefer HEVC (H.265 with H.264 fallback)")
                Switch(checked = state.preferHevc, onCheckedChange = viewModel::setPreferHevc)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Preserve creation date metadata")
                Switch(checked = state.preserveMetadata, onCheckedChange = viewModel::setPreserveMetadata)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                    modifier = Modifier.weight(1f)
                ) { Text("Pick Videos") }
                Button(
                    onClick = viewModel::startQueue,
                    enabled = state.jobs.any { it.status == JobStatus.QUEUED || it.status == JobStatus.FAILED },
                    modifier = Modifier.weight(1f)
                ) { Text("Compress Queue") }
            }

            HorizontalDivider()

            LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.weight(1f)) {
                items(state.jobs, key = { it.id }) { job ->
                    JobRow(
                        job = job,
                        onTrimChange = { s, e -> viewModel.updateTrim(job.id, s, e) },
                        onShare = { uri ->
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "video/mp4"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            ctx.startActivity(Intent.createChooser(share, "Share compressed video"))
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun JobRow(job: VideoJob, onTrimChange: (Long, Long) -> Unit, onShare: (Uri) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(job.metadata.displayName, fontWeight = FontWeight.Medium)
        val inMb = job.metadata.sizeBytes / 1_048_576.0
        Text(
            "${"%.1f".format(inMb)} MB · ${job.metadata.width}x${job.metadata.height} · ${job.activeDurationMs / 1000}s",
            style = MaterialTheme.typography.bodySmall
        )
        if (job.status == JobStatus.QUEUED && job.metadata.durationMs > 1_000L) {
            RangeSlider(
                value = job.trimRange.startMs.toFloat()..job.trimRange.endMs.toFloat(),
                onValueChange = { onTrimChange(it.start.toLong(), it.endInclusive.toLong()) },
                valueRange = 0f..job.metadata.durationMs.toFloat()
            )
        }
        if (job.status == JobStatus.RUNNING) {
            LinearProgressIndicator(progress = { job.progress / 100f }, modifier = Modifier.fillMaxWidth())
        }
        if (job.status == JobStatus.COMPLETED) {
            val outMb = (job.outputSizeBytes ?: 0L) / 1_048_576.0
            Text("Saved ${"%.1f".format(outMb)} MB (${job.reductionPercent ?: 0}% smaller · ${job.usedCodec ?: "H.264"})")
            job.outputUri?.let { uri ->
                OutlinedButton(onClick = { onShare(uri) }) { Text("Share") }
            }
        }
        if (job.status == JobStatus.FAILED) {
            Text(job.errorMessage ?: "Compression failed", color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(4.dp))
        HorizontalDivider()
    }
}
