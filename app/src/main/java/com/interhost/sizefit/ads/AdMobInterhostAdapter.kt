package com.interhost.sizefit.ads

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kz.interhost.ads.core.Ad
import kz.interhost.ads.core.Adapter
import kz.interhost.ads.core.Request

/**
 * Single AdMob adapter registered with INTERHOST Ads Center (`Interhost.register(...)`).
 * Supports ALL 5 placements configured in Ads Center:
 * banner / adaptive_banner / collapsible, native, interstitial, rewarded, app_open.
 *
 * In debug builds, uses Google's official test unit IDs without bypassing network selection.
 */
class AdMobInterhostAdapter : Adapter {
    override val provider: String = "admob"
    override val formats: Set<String> = setOf(
        "banner",
        "adaptive_banner",
        "collapsible",
        "native",
        "interstitial",
        "rewarded",
        "app_open"
    )

    override fun load(request: Request): () -> Unit {
        val unitId = resolveUnitId(request)
        if (unitId.isBlank()) {
            request.events.failed(noFill = false)
            return {}
        }

        return when (request.format) {
            "banner", "adaptive_banner", "collapsible" -> loadBanner(request, unitId)
            "native" -> loadNative(request, unitId)
            "interstitial" -> loadInterstitial(request, unitId)
            "rewarded" -> loadRewarded(request, unitId)
            "app_open" -> loadAppOpen(request, unitId)
            else -> {
                request.events.failed(noFill = false)
                return {}
            }
        }
    }

    private fun resolveUnitId(request: Request): String {
        if (request.debug) {
            return when (request.format) {
                "banner", "adaptive_banner", "collapsible" -> "ca-app-pub-3940256099942544/9214589741"
                "native" -> "ca-app-pub-3940256099942544/2247696110"
                "interstitial" -> "ca-app-pub-3940256099942544/1033173712"
                "rewarded" -> "ca-app-pub-3940256099942544/5224354917"
                "app_open" -> "ca-app-pub-3940256099942544/9257395921"
                else -> ""
            }
        }
        return if (com.interhost.sizefit.BuildConfig.HAS_REAL_ADMOB) request.unit else ""
    }

    private fun loadBanner(request: Request, unitId: String): () -> Unit {
        val container = request.container ?: run {
            request.events.failed(noFill = false)
            return {}
        }
        var cancelled = false
        val adView = AdView(request.activity).apply {
            val widthDp = (container.width / resources.displayMetrics.density).toInt().coerceAtLeast(320)
            setAdSize(
                if (request.format == "adaptive_banner") {
                    AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(request.activity, widthDp)
                } else {
                    AdSize.BANNER
                }
            )
            adUnitId = unitId
        }

        adView.adListener = object : AdListener() {
            override fun onAdLoaded() {
                if (cancelled || !request.events.valid()) {
                    adView.destroy()
                    return
                }
                request.events.loaded(object : Ad {
                    override fun show() {
                        container.removeAllViews()
                        container.addView(
                            adView,
                            ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            )
                        )
                    }

                    override fun pause() = adView.pause()
                    override fun resume() = adView.resume()
                    override fun destroy() {
                        container.removeView(adView)
                        adView.destroy()
                    }
                })
            }

            override fun onAdImpression() {
                if (!cancelled) request.events.event("impression")
            }

            override fun onAdClicked() {
                if (!cancelled) request.events.event("click")
            }

            override fun onAdFailedToLoad(error: LoadAdError) {
                if (!cancelled) request.events.failed(noFill = error.code == AdRequest.ERROR_CODE_NO_FILL)
            }
        }

        adView.loadAd(AdRequest.Builder().build())
        return {
            cancelled = true
            adView.destroy()
        }
    }

    private fun loadNative(request: Request, unitId: String): () -> Unit {
        val container = request.container ?: run {
            request.events.failed(noFill = false)
            return {}
        }
        var cancelled = false
        var loadedNativeAd: NativeAd? = null

        val adLoader = AdLoader.Builder(request.activity, unitId)
            .forNativeAd { nativeAd ->
                if (cancelled || !request.events.valid()) {
                    nativeAd.destroy()
                    return@forNativeAd
                }
                loadedNativeAd = nativeAd
                val nativeView = buildNativeAdView(request, nativeAd)
                request.events.loaded(object : Ad {
                    override fun show() {
                        container.removeAllViews()
                        container.addView(
                            nativeView,
                            ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            )
                        )
                    }

                    override fun destroy() {
                        container.removeView(nativeView)
                        nativeAd.destroy()
                    }
                })
            }
            .withAdListener(object : AdListener() {
                override fun onAdImpression() {
                    if (!cancelled) request.events.event("impression")
                }

                override fun onAdClicked() {
                    if (!cancelled) request.events.event("click")
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    if (!cancelled) request.events.failed(noFill = error.code == AdRequest.ERROR_CODE_NO_FILL)
                }
            })
            .build()

        adLoader.loadAd(AdRequest.Builder().build())
        return {
            cancelled = true
            loadedNativeAd?.destroy()
            loadedNativeAd = null
        }
    }

    private fun buildNativeAdView(request: Request, nativeAd: NativeAd): NativeAdView {
        val ctx = request.activity
        val density = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val adView = NativeAdView(ctx)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#E2E8F0"))
            }
        }

        val badge = TextView(ctx).apply {
            text = "Ad"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setTextColor(Color.parseColor("#0F766E"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), dp(2), dp(6), dp(2))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CCFBF1"))
                cornerRadius = dp(6).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        root.addView(badge)

        val headline = TextView(ctx).apply {
            text = nativeAd.headline
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(Color.parseColor("#0F172A"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(6), 0, dp(2))
        }
        root.addView(headline)
        adView.headlineView = headline

        if (!nativeAd.body.isNullOrBlank()) {
            val body = TextView(ctx).apply {
                text = nativeAd.body
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(Color.parseColor("#475569"))
                maxLines = 2
                setPadding(0, 0, 0, dp(6))
            }
            root.addView(body)
            adView.bodyView = body
        }

        if (nativeAd.mediaContent != null) {
            val mediaView = MediaView(ctx).apply {
                mediaContent = nativeAd.mediaContent
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(120)
                ).apply {
                    bottomMargin = dp(8)
                }
            }
            root.addView(mediaView)
            adView.mediaView = mediaView
        }

        val ctaText = nativeAd.callToAction
        if (!ctaText.isNullOrBlank()) {
            val cta = Button(ctx).apply {
                text = ctaText
                isAllCaps = false
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#0F766E"))
                    cornerRadius = dp(10).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(40)
                )
            }
            root.addView(cta)
            adView.callToActionView = cta
        }

        adView.addView(
            root,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        adView.setNativeAd(nativeAd)
        return adView
    }

    private fun loadInterstitial(request: Request, unitId: String): () -> Unit {
        var cancelled = false
        InterstitialAd.load(
            request.activity,
            unitId,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    if (cancelled || !request.events.valid()) return
                    ad.fullScreenContentCallback = fullScreenCallbacks(request) { cancelled }
                    request.events.loaded(object : Ad {
                        override fun show() = ad.show(request.activity)
                        override fun destroy() {
                            ad.fullScreenContentCallback = null
                        }
                    })
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    if (!cancelled) request.events.failed(noFill = error.code == AdRequest.ERROR_CODE_NO_FILL)
                }
            }
        )
        return { cancelled = true }
    }

    private fun loadRewarded(request: Request, unitId: String): () -> Unit {
        var cancelled = false
        RewardedAd.load(
            request.activity,
            unitId,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    if (cancelled || !request.events.valid()) return
                    ad.fullScreenContentCallback = fullScreenCallbacks(request) { cancelled }
                    request.events.loaded(object : Ad {
                        override fun show() {
                            ad.show(request.activity) {
                                if (!cancelled) request.events.event("reward")
                            }
                        }

                        override fun destroy() {
                            ad.fullScreenContentCallback = null
                        }
                    })
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    if (!cancelled) request.events.failed(noFill = error.code == AdRequest.ERROR_CODE_NO_FILL)
                }
            }
        )
        return { cancelled = true }
    }

    private fun loadAppOpen(request: Request, unitId: String): () -> Unit {
        var cancelled = false
        AppOpenAd.load(
            request.activity,
            unitId,
            AdRequest.Builder().build(),
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    if (cancelled || !request.events.valid()) return
                    ad.fullScreenContentCallback = fullScreenCallbacks(request) { cancelled }
                    request.events.loaded(object : Ad {
                        override fun show() = ad.show(request.activity)
                        override fun destroy() {
                            ad.fullScreenContentCallback = null
                        }
                    })
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    if (!cancelled) request.events.failed(noFill = error.code == AdRequest.ERROR_CODE_NO_FILL)
                }
            }
        )
        return { cancelled = true }
    }

    private fun fullScreenCallbacks(
        request: Request,
        cancelledProvider: () -> Boolean
    ) = object : FullScreenContentCallback() {
        override fun onAdImpression() {
            if (!cancelledProvider()) request.events.event("impression")
        }

        override fun onAdClicked() {
            if (!cancelledProvider()) request.events.event("click")
        }

        override fun onAdDismissedFullScreenContent() {
            if (!cancelledProvider()) request.events.event("dismissed")
        }

        override fun onAdFailedToShowFullScreenContent(error: AdError) {
            if (!cancelledProvider()) request.events.event("load_failed")
        }
    }
}
