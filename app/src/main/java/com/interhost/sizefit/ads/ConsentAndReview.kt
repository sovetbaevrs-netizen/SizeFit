package com.interhost.sizefit.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import com.google.android.play.core.review.ReviewManagerFactory
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kz.interhost.ads.core.Privacy
import java.util.Locale

object ConsentAndReview : Privacy {
    private var initialized = false
    private var starting = false
    private val pending = mutableListOf<(Boolean) -> Unit>()

    private fun report(activity: Activity, allowed: Boolean, onChange: (Boolean) -> Unit) {
        if (!allowed) { onChange(false); return }
        if (initialized) { onChange(true); return }
        pending.add(onChange)
        if (starting) return
        starting = true
        Thread {
            try {
                com.google.android.gms.ads.MobileAds.initialize(activity.applicationContext) {
                    activity.runOnUiThread {
                        initialized = true
                        val callbacks = pending.toList()
                        pending.clear()
                        callbacks.forEach { it(true) }
                    }
                }
            } catch (_: Exception) {
                activity.runOnUiThread {
                    starting = false
                    val callbacks = pending.toList()
                    pending.clear()
                    callbacks.forEach { it(false) }
                }
            }
        }.start()
    }

    override fun request(activity: Activity, onChange: (Boolean) -> Unit) {
        val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false)
            .build()

        consentInfo.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    report(activity, consentInfo.canRequestAds(), onChange)
                }
            },
            {
                report(activity, consentInfo.canRequestAds(), onChange)
            }
        )
    }

    override fun options(activity: Activity, onChange: (Boolean) -> Unit) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {
            val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
            report(activity, consentInfo.canRequestAds(), onChange)
        }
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
        val locale = Locale.forLanguageTag(languageCode)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        val localized = base.createConfigurationContext(config)
        return object : ContextWrapper(base) {
            override fun getResources() = localized.resources
            override fun getAssets() = localized.assets
        }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
