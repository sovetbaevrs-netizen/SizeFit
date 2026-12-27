package com.interhost.sizefit

import android.app.Application
import com.google.android.gms.ads.MobileAds
import com.interhost.sizefit.ads.AdManager

class SizeFitApplication : Application() {

    lateinit var adManager: AdManager
        private set

    override fun onCreate() {
        super.onCreate()
        adManager = AdManager(this)
        MobileAds.initialize(this) {
            adManager.preloadAll()
        }
    }
}
