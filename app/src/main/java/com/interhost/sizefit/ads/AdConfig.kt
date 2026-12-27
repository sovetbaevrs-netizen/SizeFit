package com.interhost.sizefit.ads

/**
 * Official Google AdMob TEST unit IDs.
 * Replace these constants with your real AdMob IDs from admob.google.com before release!
 * Also update com.google.android.gms.ads.APPLICATION_ID in AndroidManifest.xml.
 */
object AdConfig {
    const val BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
    const val REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

    /** Free users can process up to 3 photos in one batch; 4+ unlocks via Rewarded Ad. */
    const val FREE_BATCH_LIMIT = 3

    /** Minimum time between interstitial ads (ms) to keep UX clean & Play-policy safe. */
    const val INTERSTITIAL_COOLDOWN_MS = 45_000L
}
