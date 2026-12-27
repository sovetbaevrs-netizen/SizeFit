package com.interhost.sizefit.ads

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kz.interhost.ads.core.Interhost

/**
 * Policy-safe bottom banner container routed EXCLUSIVELY through INTERHOST Ads Center.
 * Automatically retries binding while async signed config / UMP consent completes,
 * and stops retrying as soon as the ad view is attached.
 */
@Composable
fun BannerAdBar(
    placement: String = "banner_home",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val container = remember(context) {
        FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
    }

    LaunchedEffect(lifecycleOwner, placement, container) {
        // Retry until banner binds (handles async config fetch & UMP consent arrival)
        while (true) {
            val diag = Interhost.diagnostics()
            if (diag.startsWith("disabled")) { delay(15_000L); continue }
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                container.isAttachedToWindow &&
                container.width > 0 && container.childCount == 0
            ) {
                Interhost.bindBanner(lifecycleOwner, container, placement)
            }
            delay(if (diag.startsWith("ready")) 30_000L else 5_000L)
        }
    }

    DisposableEffect(lifecycleOwner, placement) {
        onDispose {
            Interhost.unbind(placement)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)

            .padding(top = 6.dp, bottom = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { container }
        )
    }
}

