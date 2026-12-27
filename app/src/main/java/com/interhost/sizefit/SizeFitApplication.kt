package com.interhost.sizefit

import android.app.Application
import com.google.android.gms.ads.MobileAds
import com.interhost.sizefit.ads.AdMobInterhostAdapter
import com.interhost.sizefit.ads.ConsentAndReview
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kz.interhost.ads.AdsCenter
import kz.interhost.ads.core.Interhost
import java.util.Locale

class SizeFitApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        // 1. Register unified AdMob adapter and UMP consent handler BEFORE starting AdsCenter
        Interhost.register(AdMobInterhostAdapter())
        Interhost.register(com.interhost.sizefit.ads.YandexInterhostAdapter())
        Interhost.consent(ConsentAndReview)
        Interhost.setPolicy(
            knownAdult = getSharedPreferences("ad_privacy", MODE_PRIVATE).getBoolean("adult_confirmed", false),
            yandexConsent = getSharedPreferences("ad_privacy", MODE_PRIVATE).getBoolean("yandex_contextual", false),
            houseConsent = false,
            countryCode = Locale.getDefault().country.uppercase(Locale.US)
        )
        // Explicitly disable default premium=true state in SDK so ads can load for free users
        Interhost.setPremiumState(false)

        // 2. Start INTERHOST Ads Center immediately on main thread
        AdsCenter.start(this)

        appScope.launch {
            val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
            com.interhost.sizefit.util.FileUtils.getOutputCacheDir(this@SizeFitApplication)
                .listFiles()?.filter { it.isFile && it.lastModified() < cutoff }?.forEach { it.delete() }
        }
    }
}
