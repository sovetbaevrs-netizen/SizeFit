package com.interhost.sizefit.ads

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kz.interhost.ads.core.Interhost

/**
 * Native ad card routed EXCLUSIVELY through INTERHOST Ads Center (`native_feed`).
 * Automatically retries binding while async signed config / UMP consent completes.
 */
@Composable
fun NativeAdCard(
    placement: String = "native_feed",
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
        repeat(20) {
            if (container.childCount > 0) return@LaunchedEffect
            val diag = Interhost.diagnostics()
            if (diag.startsWith("disabled")) return@LaunchedEffect
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                container.isAttachedToWindow &&
                container.width > 0
            ) {
                Interhost.loadNative(lifecycleOwner, container, placement)
            }
            delay(1500L)
        }
    }

    DisposableEffect(lifecycleOwner, placement) {
        onDispose {
            Interhost.unbind(placement)
        }
    }

    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { container }
    )
}
