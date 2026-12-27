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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Button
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
import com.interhost.sizefit.ads.AdManager
import com.interhost.sizefit.ads.findActivity
import com.interhost.sizefit.engine.PdfEngine
import com.interhost.sizefit.model.CompressionPreset
import com.interhost.sizefit.model.ProcessedFileResult
import com.interhost.sizefit.model.RecentHistoryItem
import com.interhost.sizefit.model.SelectedFile
import com.interhost.sizefit.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompressPdfScreen(
    initialUri: android.net.Uri? = null,
    onConsumeInitialUri: () -> Unit = {},
    onRecordHistory: suspend (RecentHistoryItem) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()

    var selectedPdf by remember { mutableStateOf<SelectedFile?>(null) }
    var preset by remember { mutableStateOf(CompressionPreset.MEDIUM) }
    var isProcessing by remember { mutableStateOf(false) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<ProcessedFileResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    androidx.compose.runtime.LaunchedEffect(initialUri) {
        if (initialUri != null) {
            val pages = withContext(Dispatchers.IO) {
                PdfEngine.getPdfPageCount(context, initialUri)
            }
            selectedPdf = SelectedFile(
                uri = initialUri,
                name = FileUtils.getDisplayName(context, initialUri),
                sizeBytes = FileUtils.getFileSize(context, initialUri),
                pageCount = pages
            )
            onConsumeInitialUri()
        }
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val pages = withContext(Dispatchers.IO) {
                    PdfEngine.getPdfPageCount(context, uri)
                }
                selectedPdf = SelectedFile(
                    uri = uri,
                    name = FileUtils.getDisplayName(context, uri),
                    sizeBytes = FileUtils.getFileSize(context, uri),
                    pageCount = pages
                )
                result = null
                errorMessage = null
            }
        }
    }

    androidx.activity.compose.BackHandler(enabled = isProcessing) {}
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tool_compress_pdf_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !isProcessing) {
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
                onClick = { picker.launch(arrayOf("application/pdf")) },
                enabled = !isProcessing,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.btn_pick_pdf))
            }

            selectedPdf?.let { pdf ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pdf.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(
                                    R.string.pdf_info,
                                    pdf.pageCount,
                                    FileUtils.formatBytes(pdf.sizeBytes)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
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
                    val pdf = selectedPdf ?: return@Button
                    isProcessing = true
                    errorMessage = null
                    result = null
                    progressDone = 0
                    progressTotal = pdf.pageCount.coerceAtLeast(1)

                    scope.launch {
                        try {
                            val out = withContext(Dispatchers.IO) {
                                PdfEngine.compressPdf(
                                    context = context,
                                    uri = pdf.uri,
                                    originalName = pdf.name,
                                    originalSizeBytes = pdf.sizeBytes,
                                    preset = preset
                                ) { done, total ->
                                    scope.launch(Dispatchers.Main) {
                                        progressDone = done
                                        progressTotal = total
                                    }
                                }
                            }
                            onRecordHistory(
                                RecentHistoryItem(
                                    fileName = out.displayName,
                                    tool = "pdf",
                                    originalSizeBytes = out.originalSizeBytes,
                                    finalSizeBytes = out.compressedSizeBytes,
                                    timestampMs = System.currentTimeMillis()
                                )
                            )
                            result = out
                            if (activity != null) {
                                AdManager.showInterstitialAfterTask(activity)
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {
                            errorMessage = context.getString(R.string.error_generic)
                        } finally {
                            isProcessing = false
                        }
                    }
                },
                enabled = selectedPdf != null && !isProcessing,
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

            result?.let { out ->
                ResultSection(
                    results = listOf(out),
                    onSaveAll = {
                        scope.launch {
                            val folder = withContext(Dispatchers.IO) {
                                FileUtils.saveToDevice(context, out)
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
                        FileUtils.shareResults(context, listOf(out), context.getString(R.string.share_chooser))
                    }
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
