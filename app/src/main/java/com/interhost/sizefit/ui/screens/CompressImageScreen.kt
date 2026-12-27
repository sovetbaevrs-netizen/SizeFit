package com.interhost.sizefit.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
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
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.interhost.sizefit.R
import com.interhost.sizefit.ads.AdConfig
import com.interhost.sizefit.ads.AdManager
import com.interhost.sizefit.ads.findActivity
import com.interhost.sizefit.engine.ImageCompressor
import com.interhost.sizefit.model.OutputImageFormat
import com.interhost.sizefit.model.ProcessedFileResult
import com.interhost.sizefit.model.RecentHistoryItem
import com.interhost.sizefit.model.SelectedFile
import com.interhost.sizefit.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CompressImageScreen(
    adManager: AdManager,
    batchUnlocked: Boolean,
    initialUris: List<android.net.Uri> = emptyList(),
    onConsumeInitialUris: () -> Unit = {},
    onUnlockBatch: () -> Unit,
    onRecordHistory: suspend (RecentHistoryItem) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()

    val presetsKb = listOf(100, 200, 500, 1024, 2048)

    var selectedFiles by remember { mutableStateOf<List<SelectedFile>>(emptyList()) }
    var targetKbText by remember { mutableStateOf("500") }
    var selectedFormat by remember { mutableStateOf(OutputImageFormat.JPEG) }
    var isProcessing by remember { mutableStateOf(false) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf<List<ProcessedFileResult>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    androidx.compose.runtime.LaunchedEffect(initialUris) {
        if (initialUris.isNotEmpty()) {
            val mapped = initialUris.map { uri ->
                SelectedFile(
                    uri = uri,
                    name = FileUtils.getDisplayName(context, uri),
                    sizeBytes = FileUtils.getFileSize(context, uri)
                )
            }
            selectedFiles = (selectedFiles + mapped).distinctBy { it.uri }
            onConsumeInitialUris()
        }
    }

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
            results = emptyList()
            errorMessage = null
        }
    }

    val needsUnlock = !batchUnlocked && selectedFiles.size > AdConfig.FREE_BATCH_LIMIT

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tool_compress_image_title)) },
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
                        selectedFiles.forEach { file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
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
                                    onClick = {
                                        selectedFiles = selectedFiles.filterNot { it.uri == file.uri }
                                        results = emptyList()
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.remove_file),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick service presets
            Text(
                text = stringResource(R.string.service_presets_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    stringResource(R.string.preset_egov) to "2048",
                    stringResource(R.string.preset_resume) to "1024",
                    stringResource(R.string.preset_whatsapp) to "300",
                    stringResource(R.string.preset_passport) to "200"
                ).forEach { (label, kbStr) ->
                    FilterChip(
                        selected = targetKbText == kbStr,
                        onClick = {
                            targetKbText = kbStr
                            selectedFormat = OutputImageFormat.JPEG
                        },
                        label = { Text(label) }
                    )
                }
            }

            // Target size presets + custom KB
            Text(
                text = stringResource(R.string.target_size_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                presetsKb.forEach { kb ->
                    val label = if (kb >= 1024) "${kb / 1024} MB" else "$kb KB"
                    val selected = targetKbText == kb.toString()
                    FilterChip(
                        selected = selected,
                        onClick = { targetKbText = kb.toString() },
                        label = { Text(label) }
                    )
                }
            }

            OutlinedTextField(
                value = targetKbText,
                onValueChange = { value ->
                    if (value.all { it.isDigit() } && value.length <= 6) {
                        targetKbText = value
                    }
                },
                label = { Text(stringResource(R.string.custom_size_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            // Output format selector
            Text(
                text = stringResource(R.string.output_format_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutputImageFormat.entries.forEach { format ->
                    FilterChip(
                        selected = selectedFormat == format,
                        onClick = { selectedFormat = format },
                        label = { Text(format.label) }
                    )
                }
            }

            if (selectedFormat == OutputImageFormat.PNG) {
                Text(
                    text = stringResource(R.string.png_lossless_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Rewarded Ad gate for batch 4+ photos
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
                    val targetKb = targetKbText.toLongOrNull()?.coerceAtLeast(10L) ?: 500L
                    val targetBytes = targetKb * 1024L
                    isProcessing = true
                    errorMessage = null
                    results = emptyList()
                    progressDone = 0
                    progressTotal = selectedFiles.size

                    scope.launch {
                        try {
                            val out = withContext(Dispatchers.IO) {
                                selectedFiles.mapIndexed { idx, file ->
                                    val res = ImageCompressor.compressToTargetSize(
                                        context = context,
                                        uri = file.uri,
                                        originalName = file.name,
                                        originalSizeBytes = file.sizeBytes,
                                        targetSizeBytes = targetBytes,
                                        format = selectedFormat
                                    )
                                    onRecordHistory(
                                        RecentHistoryItem(
                                            fileName = res.displayName,
                                            tool = "image",
                                            originalSizeBytes = res.originalSizeBytes,
                                            finalSizeBytes = res.compressedSizeBytes,
                                            timestampMs = System.currentTimeMillis()
                                        )
                                    )
                                    withContext(Dispatchers.Main) { progressDone = idx + 1 }
                                    res
                                }
                            }
                            results = out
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
                    text = stringResource(R.string.btn_compress),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            ResultSection(
                results = results,
                onSaveAll = {
                    scope.launch {
                        val folder = withContext(Dispatchers.IO) {
                            results.mapNotNull { FileUtils.saveToDevice(context, it) }.firstOrNull()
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
                    FileUtils.shareResults(context, results, context.getString(R.string.share_chooser))
                }
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}
