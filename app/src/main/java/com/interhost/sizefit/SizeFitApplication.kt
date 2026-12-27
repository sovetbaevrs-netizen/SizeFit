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
        Interhost.consent(ConsentAndReview)
        Interhost.setPolicy(
            knownAdult = true,
            yandexConsent = false,
            houseConsent = false,
            countryCode = Locale.getDefault().country.uppercase(Locale.US)
        )
        // Explicitly disable default premium=true state in SDK so ads can load for free users
        Interhost.setPremiumState(false)

        // 2. Start INTERHOST Ads Center immediately on main thread
        AdsCenter.start(this)

        // 3. Initialize Google Mobile Ads off the main thread to avoid cold-start stalls / ANRs
        appScope.launch {
            MobileAds.initialize(this@SizeFitApplication)
        }
    }
}
