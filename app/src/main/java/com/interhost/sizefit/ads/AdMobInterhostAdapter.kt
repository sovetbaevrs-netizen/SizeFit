package com.interhost.sizefit.ads

import android.app.Activity
import android.view.ViewGroup
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kz.interhost.ads.core.Ad
import kz.interhost.ads.core.Adapter
import kz.interhost.ads.core.Request

/**
 * Single AdMob adapter registered with INTERHOST Ads Center (`Interhost.register(...)`).
 * All placement routing, weights, cooldowns, and switches are controlled exclusively
 * by the signed Ads Center configuration.
 *
 * In debug builds, uses Google's official test unit IDs without bypassing network selection.
 */
class AdMobInterhostAdapter : Adapter {
    override val provider: String = "admob"
    override val formats: Set<String> = setOf(
        "banner",
        "adaptive_banner",
        "collapsible",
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
                "interstitial" -> "ca-app-pub-3940256099942544/1033173712"
                "rewarded" -> "ca-app-pub-3940256099942544/5224354917"
                "app_open" -> "ca-app-pub-3940256099942544/9257395921"
                else -> ""
            }
        }
        return request.unit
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

    private fun loadInterstitial(request: Request, unitId: String): () -> Unit {
        var cancelled = false
        InterstitialAd.load(
            request.activity,
            unitId,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    if (cancelled || !request.events.valid()) return
                    ad.fullScreenContentCallback = fullScreenCallbacks(request, cancelledProvider = { cancelled })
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
                    ad.fullScreenContentCallback = fullScreenCallbacks(request, cancelledProvider = { cancelled })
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
                    ad.fullScreenContentCallback = fullScreenCallbacks(request, cancelledProvider = { cancelled })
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
