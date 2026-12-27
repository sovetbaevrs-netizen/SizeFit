package com.interhost.sizefit

import android.app.Application
import com.google.android.gms.ads.MobileAds
import com.interhost.sizefit.ads.AdManager
import kz.interhost.ads.AdsCenter

class SizeFitApplication : Application() {

    lateinit var adManager: AdManager
        private set

    override fun onCreate() {
        super.onCreate()
        AdsCenter.start(this)
        adManager = AdManager(this)
        MobileAds.initialize(this) {
            adManager.preloadAll()
        }
    }
}
