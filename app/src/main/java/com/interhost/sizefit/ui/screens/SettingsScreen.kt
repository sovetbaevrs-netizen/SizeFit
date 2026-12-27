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
fun SettingsScreen(currentLanguageCode: String, onChangeLanguage: (String) -> Unit) {
    val context = LocalContext.current
    val activity = context.findActivity()
    var showLanguages by remember { mutableStateOf(false) }
    val label = when (currentLanguageCode) {
        "en" -> R.string.lang_en
        "ru" -> R.string.lang_ru
        "kk" -> R.string.lang_kk
        else -> R.string.lang_system
    }
    var privacyRequired by remember(activity) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(activity) {
        if (activity != null) {
            while (true) {
                privacyRequired = com.google.android.ump.UserMessagingPlatform.getConsentInformation(activity)
                    .privacyOptionsRequirementStatus == com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                kotlinx.coroutines.delay(1000)
            }
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold)
        Box {
            OutlinedButton(onClick = { showLanguages = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.language_label) + ": " + stringResource(label))
            }
            DropdownMenu(expanded = showLanguages, onDismissRequest = { showLanguages = false }) {
                listOf(AppLanguage.SYSTEM to R.string.lang_system, AppLanguage.EN to R.string.lang_en,
                    AppLanguage.RU to R.string.lang_ru, AppLanguage.KK to R.string.lang_kk).forEach { (lang, labelRes) ->
                    DropdownMenuItem(text = { Text(stringResource(labelRes)) }, onClick = {
                        showLanguages = false
                        onChangeLanguage(lang.code)
                    })
                }
            }
        }
        if (activity != null && privacyRequired) {
            OutlinedButton(onClick = { kz.interhost.ads.core.Interhost.showPrivacyOptions(activity) },
                modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.privacy_options)) }
        }
        OutlinedButton(onClick = {
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse("https://app26.coolkaz.kz/sizefit-privacy.html"))) }
        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.privacy_policy)) }
        Text("SizeFit " + com.interhost.sizefit.BuildConfig.VERSION_NAME,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
