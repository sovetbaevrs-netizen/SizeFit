package com.interhost.sizefit.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.interhost.sizefit.R
import com.interhost.sizefit.engine.ImageCompressor
import com.interhost.sizefit.model.ProcessedFileResult
import com.interhost.sizefit.ui.theme.SuccessBg
import com.interhost.sizefit.ui.theme.SuccessGreen
import com.interhost.sizefit.util.FileUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ResultSection(
    results: List<ProcessedFileResult>,
    onSaveAll: () -> Unit,
    onShareAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (results.isEmpty()) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val savePermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onSaveAll()
        else android.widget.Toast.makeText(context, context.getString(R.string.save_failed), android.widget.Toast.LENGTH_SHORT).show()
    }

    val totalOriginal = results.sumOf { it.originalSizeBytes }
    val totalCompressed = results.sumOf { it.compressedSizeBytes }
    val totalSavedPct = if (totalOriginal > 0) {
        (((totalOriginal - totalCompressed).toDouble() / totalOriginal) * 100).toInt().coerceIn(0, 99)
    } else 0

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = SuccessGreen,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.result_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (totalSavedPct > 0) {
                    Text(
                        text = stringResource(R.string.saved_percent, totalSavedPct),
                        style = MaterialTheme.typography.labelLarge,
                        color = SuccessGreen,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(SuccessBg)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "${FileUtils.formatBytes(totalOriginal)} → ${FileUtils.formatBytes(totalCompressed)}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            if (totalCompressed >= totalOriginal && totalOriginal > 0L) {
                Text(stringResource(R.string.result_not_smaller), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Interactive Before / After slider for the first compressed image
            val previewItem = results.firstOrNull { it.isImage && it.sourceUri != null }
            if (previewItem != null) {
                Spacer(Modifier.height(12.dp))
                BeforeAfterPreview(item = previewItem)
            }

            Spacer(Modifier.height(10.dp))

            results.take(5).forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = FileUtils.formatBytes(item.compressedSizeBytes),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (android.os.Build.VERSION.SDK_INT <= 28 &&
                            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            != android.content.pm.PackageManager.PERMISSION_GRANTED)
                            savePermission.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        else onSaveAll()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_save_all), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onShareAll,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.btn_share), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun BeforeAfterPreview(item: ProcessedFileResult) {
    val context = LocalContext.current
    var beforeBmp by remember(item.sourceUri) { mutableStateOf<Bitmap?>(null) }
    var afterBmp by remember(item.outputFile) { mutableStateOf<Bitmap?>(null) }
    var split by remember { mutableFloatStateOf(0.5f) }

    LaunchedEffect(item.outputFile, item.sourceUri) {
        val pair = withContext(Dispatchers.IO) {
            runCatching {
                val before = item.sourceUri?.let { ImageCompressor.decodeWithExifRotation(context, it, 900) }
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(item.outputFile.absolutePath, opts)
                var sample = 1
                while (maxOf(opts.outWidth, opts.outHeight) / sample > 1100) sample *= 2
                val after = BitmapFactory.decodeFile(item.outputFile.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sample })
                before to after
            }.getOrNull()
        }
        beforeBmp = pair?.first
        afterBmp = pair?.second
    }

    val before = beforeBmp
    val after = afterBmp
    if (before == null || after == null) return

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.compare_title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
        ) {
            Image(
                bitmap = after.asImageBitmap(),
                contentDescription = stringResource(R.string.compare_after),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Image(
                bitmap = before.asImageBitmap(),
                contentDescription = stringResource(R.string.compare_before),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        clipRect(right = size.width * split) {
                            this@drawWithContent.drawContent()
                        }
                    }
            )
            // Divider line
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val x = size.width * split
                        drawRect(
                            color = Color.White,
                            topLeft = androidx.compose.ui.geometry.Offset(x - 1.5f, 0f),
                            size = androidx.compose.ui.geometry.Size(3f, size.height)
                        )
                    }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.compare_before),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Text(
                    text = stringResource(R.string.compare_after),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Slider(
            value = split,
            onValueChange = { split = it },
            valueRange = 0.05f..0.95f
        )
    }
}
