package com.interhost.sizefit.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import com.google.android.play.core.review.ReviewManagerFactory
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.util.Locale

object ConsentAndReview {

    /**
     * Requests GDPR/EEA ad consent via Google UMP SDK when required.
     * Safe no-op in regions where consent is not required.
     */
    fun gatherConsent(activity: Activity, onReadyToInitializeAds: () -> Unit) {
        val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false)
            .build()

        consentInfo.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    if (consentInfo.canRequestAds()) {
                        onReadyToInitializeAds()
                    }
                }
            },
            {
                // On error, proceed gracefully so app remains functional offline/online
                if (consentInfo.canRequestAds()) {
                    onReadyToInitializeAds()
                }
            }
        )
    }

    /**
     * Launches Google Play In-App Review sheet (silently ignored on debug/sideloaded builds).
     */
    fun launchInAppReview(activity: Activity) {
        val manager = ReviewManagerFactory.create(activity)
        manager.requestReviewFlow().addOnCompleteListener { task ->
            if (task.isSuccessful) {
                manager.launchReviewFlow(activity, task.result)
            }
        }
    }

    /**
     * Wraps a Context with the chosen app locale ("en", "ru", "kk", or "" for system).
     */
    fun wrapLocale(base: Context, languageCode: String): Context {
        if (languageCode.isBlank()) return base
        val locale = Locale(languageCode)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
