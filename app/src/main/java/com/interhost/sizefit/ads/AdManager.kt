package com.interhost.sizefit.ads

import android.app.Activity
import kz.interhost.ads.core.Interhost

/**
 * Thin facade over INTERHOST Ads Center (`Interhost`).
 * All placement rules, network routing, cooldowns, daily limits, and switches
 * are enforced exclusively by `Interhost` from the signed server configuration.
 */
object AdManager {

    fun setAdFreeActive(active: Boolean) {
        Interhost.setPremiumState(active)
    }

    fun showInterstitialAfterTask(activity: Activity) {
        Interhost.showInterstitial(activity, "interstitial")
    }

    fun showAppOpen(activity: Activity) {
        Interhost.showAppOpen(activity)
    }

    fun showRewardedAd(
        activity: Activity,
        onRewardEarned: () -> Unit
    ) {
        Interhost.showRewarded(activity, "rewarded") {
            onRewardEarned()
        }
    }

    fun diagnostics(): String = Interhost.diagnostics()
}
