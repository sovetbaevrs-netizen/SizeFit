package com.interhost.sizefit.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.interhost.sizefit.R
import com.interhost.sizefit.ads.AdManager
import com.interhost.sizefit.ads.NativeAdCard
import com.interhost.sizefit.ads.findActivity
import com.interhost.sizefit.model.AppLanguage
import com.interhost.sizefit.model.RecentHistoryItem
import com.interhost.sizefit.model.Screen
import com.interhost.sizefit.util.FileUtils

@Composable
fun HomeScreen(
    totalSavedBytes: Long,
    historyItems: List<RecentHistoryItem>,
    currentLanguageCode: String,
    adFreeActive: Boolean,
    onChangeLanguage: (String) -> Unit,
    onEnableAdFree24h: () -> Unit,
    onOpenScreen: (Screen) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    var langMenuOpen by remember { mutableStateOf(false) }
    val adPrefs = context.getSharedPreferences("ad_privacy", android.content.Context.MODE_PRIVATE)
    var adultConfirmed by remember { mutableStateOf(adPrefs.getBoolean("adult_confirmed", false)) }
    var allowYandex by remember { mutableStateOf(adPrefs.getBoolean("yandex_contextual", false)) }

    val currentLangLabel = when (currentLanguageCode) {
        "en" -> stringResource(R.string.lang_en)
        "ru" -> stringResource(R.string.lang_ru)
        "kk" -> stringResource(R.string.lang_kk)
        else -> stringResource(R.string.lang_system)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Box {
                        FilterChip(
                            selected = false,
                            onClick = { langMenuOpen = true },
                            label = { Text(currentLangLabel, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = stringResource(R.string.language_label),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                        DropdownMenu(
                            expanded = langMenuOpen,
                            onDismissRequest = { langMenuOpen = false }
                        ) {
                            listOf(
                                AppLanguage.SYSTEM to R.string.lang_system,
                                AppLanguage.EN to R.string.lang_en,
                                AppLanguage.RU to R.string.lang_ru,
                                AppLanguage.KK to R.string.lang_kk
                            ).forEach { (lang, labelRes) ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(labelRes)) },
                                    onClick = {
                                        langMenuOpen = false
                                        onChangeLanguage(lang.code)
                                    }
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.app_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.home_offline_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (totalSavedBytes > 0L) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.saved_total_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                        )
                        Text(
                            text = FileUtils.formatBytes(totalSavedBytes),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(2.dp))
            ToolCard(
                title = stringResource(R.string.tool_compress_image_title),
                description = stringResource(R.string.tool_compress_image_desc),
                icon = Icons.Rounded.Compress,
                iconBg = Color(0xFFCCFBF1),
                iconTint = Color(0xFF0F766E),
                onClick = { onOpenScreen(Screen.COMPRESS_IMAGE) }
            )
        }

        item {
            ToolCard(
                title = stringResource(R.string.tool_images_to_pdf_title),
                description = stringResource(R.string.tool_images_to_pdf_desc),
                icon = Icons.Rounded.PhotoLibrary,
                iconBg = Color(0xFFFEF3C7),
                iconTint = Color(0xFFB45309),
                onClick = { onOpenScreen(Screen.IMAGES_TO_PDF) }
            )
        }

        item {
            ToolCard(
                title = stringResource(R.string.tool_compress_pdf_title),
                description = stringResource(R.string.tool_compress_pdf_desc),
                icon = Icons.Rounded.PictureAsPdf,
                iconBg = Color(0xFFFEE2E2),
                iconTint = Color(0xFFB91C1C),
                onClick = { onOpenScreen(Screen.COMPRESS_PDF) }
            )
        }

        item {
            ToolCard(
                title = stringResource(R.string.tool_merge_pdf_title),
                description = stringResource(R.string.tool_merge_pdf_desc),
                icon = Icons.AutoMirrored.Rounded.MergeType,
                iconBg = Color(0xFFEDE9FE),
                iconTint = Color(0xFF6D28D9),
                onClick = { onOpenScreen(Screen.MERGE_PDF) }
            )
        }

        item {
            ToolCard(
                title = stringResource(R.string.tool_compress_video_title),
                description = stringResource(R.string.tool_compress_video_desc),
                icon = Icons.Rounded.VideoFile,
                iconBg = Color(0xFFDBEAFE),
                iconTint = Color(0xFF1D4ED8),
                onClick = { onOpenScreen(Screen.COMPRESS_VIDEO) }
            )
        }

        // Native ad placement routed through INTERHOST Ads Center (`native_feed`)
        if (!adFreeActive) {
            item {
                NativeAdCard(placement = "native_feed")
            }
        }

        // Monetization controls: 24h Ad-Free for 1 Rewarded Video + Remove Ads Forever hook
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (adFreeActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ad_free_active),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (activity != null) {
                                    AdManager.showRewardedAd(activity) {
                                        onEnableAdFree24h()
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.ad_free_unlocked_toast),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.PlayCircleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.ad_free_24h_btn),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                    }
                }
            }
        }

        item {
            Column {
                if (activity != null && com.google.android.ump.UserMessagingPlatform.getConsentInformation(activity).privacyOptionsRequirementStatus ==
                    com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED) {
                    OutlinedButton(onClick = { kz.interhost.ads.core.Interhost.showPrivacyOptions(activity) },
                        modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.privacy_options)) }
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.adult_confirmation), modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = adultConfirmed, onCheckedChange = {
                        adultConfirmed = it
                        adPrefs.edit().putBoolean("adult_confirmed", it).apply()
                        kz.interhost.ads.core.Interhost.setPolicy(it, allowYandex, false,
                            java.util.Locale.getDefault().country.uppercase(java.util.Locale.US))
                        if (it && activity != null) kz.interhost.ads.core.Interhost.requestConsent(activity)
                    })
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.yandex_contextual), modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = allowYandex, enabled = adultConfirmed, onCheckedChange = {
                        allowYandex = it
                        adPrefs.edit().putBoolean("yandex_contextual", it).apply()
                        kz.interhost.ads.core.Interhost.setYandexConsent(it)
                    })
                }
                OutlinedButton(onClick = {
                    runCatching {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://app26.coolkaz.kz/sizefit-privacy.html")))
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.privacy_policy)) }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.recent_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (historyItems.isNotEmpty()) {
                    IconButton(onClick = onClearHistory) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.btn_clear),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (historyItems.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.recent_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(historyItems) { item ->
                HistoryRow(item)
            }
        }
    }
}

@Composable
private fun ToolCard(
    title: String,
    description: String,
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun HistoryRow(item: RecentHistoryItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.fileName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${FileUtils.formatBytes(item.originalSizeBytes)} → ${FileUtils.formatBytes(item.finalSizeBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

