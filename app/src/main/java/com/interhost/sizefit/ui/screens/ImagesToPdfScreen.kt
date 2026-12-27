package com.interhost.sizefit.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.interhost.sizefit.R
import com.interhost.sizefit.ads.AdConfig
import com.interhost.sizefit.ads.AdManager
import com.interhost.sizefit.ads.findActivity
import com.interhost.sizefit.engine.PdfEngine
import com.interhost.sizefit.model.CompressionPreset
import com.interhost.sizefit.model.PdfPageSize
import com.interhost.sizefit.model.ProcessedFileResult
import com.interhost.sizefit.model.RecentHistoryItem
import com.interhost.sizefit.model.SelectedFile
import com.interhost.sizefit.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImagesToPdfScreen(
    adManager: AdManager,
    batchUnlocked: Boolean,
    onUnlockBatch: () -> Unit,
    onRecordHistory: suspend (RecentHistoryItem) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()

    var selectedFiles by remember { mutableStateOf<List<SelectedFile>>(emptyList()) }
    var preset by remember { mutableStateOf(CompressionPreset.MEDIUM) }
    var pageSize by remember { mutableStateOf(PdfPageSize.A4) }
    var isProcessing by remember { mutableStateOf(false) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<ProcessedFileResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val mapped = uris.map { uri ->
                SelectedFile(
                    uri = uri,
                    name = FileUtils.getDisplayName(context, uri),
                    sizeBytes = FileUtils.getFileSize(context, uri)
                )
            }
            selectedFiles = (selectedFiles + mapped).distinctBy { it.uri }
            result = null
            errorMessage = null
        }
    }

    val needsUnlock = !batchUnlocked && selectedFiles.size > AdConfig.FREE_BATCH_LIMIT

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tool_images_to_pdf_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.btn_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedButton(
                onClick = { picker.launch(arrayOf("image/*")) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (selectedFiles.isEmpty()) stringResource(R.string.btn_pick_images)
                    else stringResource(R.string.btn_pick_more)
                )
            }

            if (selectedFiles.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.files_selected, selectedFiles.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        selectedFiles.forEachIndexed { index, file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${index + 1}.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.width(24.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = FileUtils.formatBytes(file.sizeBytes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    enabled = index > 0,
                                    onClick = {
                                        val list = selectedFiles.toMutableList()
                                        val item = list.removeAt(index)
                                        list.add(index - 1, item)
                                        selectedFiles = list
                                        result = null
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = stringResource(R.string.move_up),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    enabled = index < selectedFiles.lastIndex,
                                    onClick = {
                                        val list = selectedFiles.toMutableList()
                                        val item = list.removeAt(index)
                                        list.add(index + 1, item)
                                        selectedFiles = list
                                        result = null
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = stringResource(R.string.move_down),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        selectedFiles = selectedFiles.filterNot { it.uri == file.uri }
                                        result = null
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.remove_file),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.page_size_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = pageSize == PdfPageSize.A4,
                    onClick = { pageSize = PdfPageSize.A4 },
                    label = { Text(stringResource(R.string.page_a4)) }
                )
                FilterChip(
                    selected = pageSize == PdfPageSize.FIT_IMAGE,
                    onClick = { pageSize = PdfPageSize.FIT_IMAGE },
                    label = { Text(stringResource(R.string.page_fit)) }
                )
            }

            Text(
                text = stringResource(R.string.quality_preset_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = preset == CompressionPreset.SMALL,
                    onClick = { preset = CompressionPreset.SMALL },
                    label = { Text(stringResource(R.string.preset_small)) }
                )
                FilterChip(
                    selected = preset == CompressionPreset.MEDIUM,
                    onClick = { preset = CompressionPreset.MEDIUM },
                    label = { Text(stringResource(R.string.preset_medium)) }
                )
                FilterChip(
                    selected = preset == CompressionPreset.HIGH,
                    onClick = { preset = CompressionPreset.HIGH },
                    label = { Text(stringResource(R.string.preset_high)) }
                )
            }

            if (needsUnlock) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.free_batch_note, AdConfig.FREE_BATCH_LIMIT),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Button(
                            onClick = {
                                if (activity != null) {
                                    adManager.showRewardedAd(
                                        activity = activity,
                                        onRewardEarned = {
                                            onUnlockBatch()
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.batch_unlocked),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        onAdNotReady = {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.ad_loading_hint),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.PlayCircleOutline, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.btn_unlock_batch))
                        }
                    }
                }
            }

            if (isProcessing) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.processing_progress, progressDone, progressTotal),
                        style = MaterialTheme.typography.bodySmall
                    )
                    LinearProgressIndicator(
                        progress = {
                            if (progressTotal > 0) progressDone.toFloat() / progressTotal.toFloat()
                            else 0f
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            errorMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    isProcessing = true
                    errorMessage = null
                    result = null
                    progressDone = 0
                    progressTotal = selectedFiles.size

                    scope.launch {
                        try {
                            val pdf = withContext(Dispatchers.IO) {
                                PdfEngine.imagesToPdf(
                                    context = context,
                                    files = selectedFiles,
                                    preset = preset,
                                    pageSize = pageSize
                                ) { done, total ->
                                    scope.launch(Dispatchers.Main) {
                                        progressDone = done
                                        progressTotal = total
                                    }
                                }
                            }
                            onRecordHistory(
                                RecentHistoryItem(
                                    fileName = pdf.displayName,
                                    tool = "img2pdf",
                                    originalSizeBytes = pdf.originalSizeBytes,
                                    finalSizeBytes = pdf.compressedSizeBytes,
                                    timestampMs = System.currentTimeMillis()
                                )
                            )
                            result = pdf
                            if (activity != null) {
                                adManager.maybeShowInterstitialAfterTask(activity)
                            }
                        } catch (_: Exception) {
                            errorMessage = context.getString(R.string.error_generic)
                        } finally {
                            isProcessing = false
                        }
                    }
                },
                enabled = selectedFiles.isNotEmpty() && !isProcessing && !needsUnlock,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.btn_convert_pdf),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            result?.let { pdf ->
                ResultSection(
                    results = listOf(pdf),
                    onSaveAll = {
                        scope.launch {
                            val folder = withContext(Dispatchers.IO) {
                                FileUtils.saveToDevice(context, pdf)
                            }
                            val msg = if (folder != null) {
                                context.getString(R.string.saved_to_gallery, folder)
                            } else {
                                context.getString(R.string.save_failed)
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onShareAll = {
                        FileUtils.shareResults(context, listOf(pdf), context.getString(R.string.share_chooser))
                    }
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
