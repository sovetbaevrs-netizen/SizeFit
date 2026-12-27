package com.sizefit.app

import android.app.Application
import com.google.android.gms.ads.MobileAds
import com.sizefit.app.ads.AdManager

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
