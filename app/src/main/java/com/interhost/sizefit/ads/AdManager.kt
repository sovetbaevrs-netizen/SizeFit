package com.interhost.sizefit.ads

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

class AdManager(private val appContext: Context) {

    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var lastInterstitialShownAt = 0L
    private var completedActionsCount = 0

    @Volatile
    var isAdFreeActive: Boolean = false

    fun preloadAll() {
        loadInterstitial()
        loadRewarded()
    }

    fun loadInterstitial() {
        if (interstitialAd != null) return
        InterstitialAd.load(
            appContext,
            AdConfig.INTERSTITIAL_AD_UNIT_ID,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                }
            }
        )
    }

    fun loadRewarded() {
        if (rewardedAd != null) return
        RewardedAd.load(
            appContext,
            AdConfig.REWARDED_AD_UNIT_ID,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedAd = null
                }
            }
        )
    }

    /**
     * Shows interstitial at a natural stopping point (after completing a task).
     * Skips the very first task completion and respects cooldown to protect rating & retention.
     */
    fun maybeShowInterstitialAfterTask(activity: Activity, onDone: () -> Unit = {}) {
        completedActionsCount++
        if (isAdFreeActive || completedActionsCount < 2) {
            onDone()
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastInterstitialShownAt < AdConfig.INTERSTITIAL_COOLDOWN_MS) {
            onDone()
            return
        }
        val ad = interstitialAd
        if (ad == null) {
            loadInterstitial()
            onDone()
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
                lastInterstitialShownAt = SystemClock.elapsedRealtime()
                loadInterstitial()
                onDone()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                interstitialAd = null
                loadInterstitial()
                onDone()
            }
        }
        ad.show(activity)
    }

    /**
     * Shows rewarded video ad to unlock batch processing (4+ files).
     * Returns false if the ad is not ready yet so UI can notify user and trigger reload.
     */
    fun showRewardedAd(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onAdNotReady: () -> Unit
    ) {
        val ad = rewardedAd
        if (ad == null) {
            loadRewarded()
            onAdNotReady()
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                loadRewarded()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                rewardedAd = null
                loadRewarded()
            }
        }
        ad.show(activity) {
            onRewardEarned()
        }
    }
}
