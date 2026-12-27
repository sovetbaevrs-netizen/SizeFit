package com.interhost.sizefit

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.interhost.sizefit.ads.BannerAdBar
import com.interhost.sizefit.ads.ConsentAndReview
import com.interhost.sizefit.model.Screen
import com.interhost.sizefit.ui.screens.CompressImageScreen
import com.interhost.sizefit.ui.screens.CompressPdfScreen
import com.interhost.sizefit.ui.screens.CompressVideoScreen
import com.interhost.sizefit.ui.screens.HomeScreen
import com.interhost.sizefit.ui.screens.ImagesToPdfScreen
import com.interhost.sizefit.ui.screens.MergePdfScreen
import com.interhost.sizefit.ui.theme.SizeFitTheme
import com.interhost.sizefit.util.HistoryStore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val adManager = (application as SizeFitApplication).adManager
        val historyStore = HistoryStore(applicationContext)

        // GDPR / EEA consent flow (required for EU/UK ad serving)
        ConsentAndReview.gatherConsent(this) {
            adManager.preloadAll()
        }

        val (startScreen, sharedImages, sharedPdf) = parseIncomingShareIntent(intent)

        setContent {
            val savedLang by historyStore.languageCode.collectAsState(initial = "")
            val localizedContext = remember(savedLang) {
                ConsentAndReview.wrapLocale(this, savedLang)
            }

            CompositionLocalProvider(LocalContext provides localizedContext) {
                SizeFitTheme {
                    var currentScreen by remember { mutableStateOf(startScreen) }
                    var pendingImages by remember { mutableStateOf(sharedImages) }
                    var pendingPdf by remember { mutableStateOf(sharedPdf) }
                    var batchUnlocked by remember { mutableStateOf(false) }

                    val totalSavedBytes by historyStore.totalSavedBytes.collectAsState(initial = 0L)
                    val historyItems by historyStore.historyItems.collectAsState(initial = emptyList())
                    val adFreeUntilMs by historyStore.adFreeUntilMs.collectAsState(initial = 0L)
                    val completedCount by historyStore.completedTasksCount.collectAsState(initial = 0)
                    val reviewPrompted by historyStore.reviewPrompted.collectAsState(initial = false)
                    val scope = rememberCoroutineScope()

                    val adFreeActive = adFreeUntilMs > System.currentTimeMillis()
                    LaunchedEffect(adFreeActive) {
                        adManager.isAdFreeActive = adFreeActive
                    }

                    // In-App Review prompt after 3 successful tasks (once)
                    LaunchedEffect(completedCount, reviewPrompted) {
                        if (completedCount >= 3 && !reviewPrompted) {
                            historyStore.markReviewPrompted()
                            ConsentAndReview.launchInAppReview(this@MainActivity)
                        }
                    }

                    BackHandler(enabled = currentScreen != Screen.HOME) {
                        currentScreen = Screen.HOME
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            when (currentScreen) {
                                Screen.HOME -> HomeScreen(
                                    totalSavedBytes = totalSavedBytes,
                                    historyItems = historyItems,
                                    currentLanguageCode = savedLang,
                                    adFreeActive = adFreeActive,
                                    adManager = adManager,
                                    onChangeLanguage = { code ->
                                        scope.launch { historyStore.setLanguage(code) }
                                    },
                                    onEnableAdFree24h = {
                                        scope.launch { historyStore.enableAdFreeFor24Hours() }
                                    },
                                    onOpenScreen = { currentScreen = it },
                                    onClearHistory = {
                                        scope.launch { historyStore.clearHistory() }
                                    }
                                )

                                Screen.COMPRESS_IMAGE -> CompressImageScreen(
                                    adManager = adManager,
                                    batchUnlocked = batchUnlocked || adFreeActive,
                                    initialUris = pendingImages,
                                    onConsumeInitialUris = { pendingImages = emptyList() },
                                    onUnlockBatch = { batchUnlocked = true },
                                    onRecordHistory = { historyStore.recordResult(it) },
                                    onBack = { currentScreen = Screen.HOME }
                                )

                                Screen.IMAGES_TO_PDF -> ImagesToPdfScreen(
                                    adManager = adManager,
                                    batchUnlocked = batchUnlocked || adFreeActive,
                                    onUnlockBatch = { batchUnlocked = true },
                                    onRecordHistory = { historyStore.recordResult(it) },
                                    onBack = { currentScreen = Screen.HOME }
                                )

                                Screen.COMPRESS_PDF -> CompressPdfScreen(
                                    adManager = adManager,
                                    initialUri = pendingPdf,
                                    onConsumeInitialUri = { pendingPdf = null },
                                    onRecordHistory = { historyStore.recordResult(it) },
                                    onBack = { currentScreen = Screen.HOME }
                                )

                                Screen.MERGE_PDF -> MergePdfScreen(
                                    adManager = adManager,
                                    onRecordHistory = { historyStore.recordResult(it) },
                                    onBack = { currentScreen = Screen.HOME }
                                )

                                Screen.COMPRESS_VIDEO -> CompressVideoScreen(
                                    adManager = adManager,
                                    onRecordHistory = { historyStore.recordResult(it) },
                                    onBack = { currentScreen = Screen.HOME }
                                )
                            }
                        }

                        if (!adFreeActive) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                            BannerAdBar()
                        }
                    }
                }
            }
        }
    }

    private fun parseIncomingShareIntent(intent: Intent?): Triple<Screen, List<Uri>, Uri?> {
        if (intent == null) return Triple(Screen.HOME, emptyList(), null)
        val type = intent.type.orEmpty()
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = getParcelableUri(intent, Intent.EXTRA_STREAM)
                when {
                    uri != null && type.startsWith("image/") -> Triple(Screen.COMPRESS_IMAGE, listOf(uri), null)
                    uri != null && type == "application/pdf" -> Triple(Screen.COMPRESS_PDF, emptyList(), uri)
                    else -> Triple(Screen.HOME, emptyList(), null)
                }
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = getParcelableUriList(intent, Intent.EXTRA_STREAM)
                when {
                    uris.isNotEmpty() && type.startsWith("image/") -> Triple(Screen.COMPRESS_IMAGE, uris, null)
                    uris.isNotEmpty() && type == "application/pdf" -> Triple(Screen.COMPRESS_PDF, emptyList(), uris.first())
                    else -> Triple(Screen.HOME, emptyList(), null)
                }
            }

            else -> Triple(Screen.HOME, emptyList(), null)
        }
    }

    private fun getParcelableUri(intent: Intent, key: String): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(key, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(key)
        }
    }

    private fun getParcelableUriList(intent: Intent, key: String): List<Uri> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(key, Uri::class.java).orEmpty()
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<Uri>(key).orEmpty()
        }
    }
}
