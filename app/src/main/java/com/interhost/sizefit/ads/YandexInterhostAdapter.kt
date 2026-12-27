package com.interhost.sizefit.ads

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.RatingBar
import com.yandex.mobile.ads.appopenad.*
import com.yandex.mobile.ads.banner.*
import com.yandex.mobile.ads.common.*
import com.yandex.mobile.ads.interstitial.*
import com.yandex.mobile.ads.nativeads.*
import com.yandex.mobile.ads.rewarded.*
import kz.interhost.ads.core.Adapter
import kz.interhost.ads.core.Ad
import kz.interhost.ads.core.Request

class YandexInterhostAdapter : Adapter {
    override val provider = "yandex"
    override val formats = setOf("banner","adaptive_banner","native","interstitial","rewarded","app_open")
    private var ready = false
    private var initializing = false
    private val waiters = mutableListOf<() -> Unit>()

    override fun load(request: Request): () -> Unit {
        var cancelled = false
        var stop: (() -> Unit)? = null
        val unit = if (request.debug) when(request.format) {
            "banner","adaptive_banner" -> "demo-banner-yandex"
            "native" -> "demo-native-app-yandex"
            "interstitial" -> "demo-interstitial-yandex"
            "rewarded" -> "demo-rewarded-yandex"
            "app_open" -> "demo-appopenad-yandex"
            else -> ""
        } else request.unit
        val begin = {
            if (!cancelled && request.events.valid()) {
                if(unit.isBlank()) request.events.failed()
                else stop = when(request.format) {
                    "banner","adaptive_banner" -> banner(request,unit)
                    "native" -> native(request,unit)
                    "interstitial" -> interstitial(request,unit)
                    "rewarded" -> rewarded(request,unit)
                    "app_open" -> appOpen(request,unit)
                    else -> { request.events.failed(); {} }
                }
            }
            Unit
        }
        if(ready) begin() else {
            waiters.add(begin)
            if(!initializing) {
                initializing=true
                YandexAds.setUserConsent(false)
                YandexAds.setLocationTracking(false)
                YandexAds.setAppAdAnalyticsReporting(false)
                YandexAds.initialize(request.activity.applicationContext) {
                    request.activity.runOnUiThread {
                        ready=true
                        val pending=waiters.toList();waiters.clear();pending.forEach { it() }
                    }
                }
            }
        }
        return { cancelled=true; waiters.remove(begin); stop?.invoke() }
    }
    private fun banner(r: Request, id:String):()->Unit {
        val box=r.container ?: run { r.events.failed(); return {} }
        val density=r.activity.resources.displayMetrics.density
        val width=(box.width/density).toInt()
        if(width<200 || (r.format=="banner" && width<320)) { r.events.failed();return {} }
        val view=BannerAdView(r.activity)
        var destroyed=false
        fun disposeBanner(){ if(!destroyed){destroyed=true;view.setBannerAdEventListener(null);(view.parent as? ViewGroup)?.removeView(view);view.destroy()} }
        view.setAdSize(if(r.format=="adaptive_banner") BannerAdSize.sticky(r.activity,width) else BannerAdSize.fixed(r.activity,320,50))
        view.setBannerAdEventListener(object:BannerAdEventListener{
            override fun onAdLoaded() {
                if(!r.events.valid()||destroyed){disposeBanner();return}
                r.events.loaded(object:Ad{
                    override fun show(){ box.removeAllViews();box.addView(view,FrameLayout.LayoutParams(-2,-2,android.view.Gravity.CENTER)) }
                    override fun destroy(){disposeBanner()}
                })
            }
            override fun onAdFailedToLoad(error:AdRequestError){ r.events.failed() }
            override fun onAdClicked(){r.events.event("click")}
            override fun onImpression(data:ImpressionData?){r.events.event("impression")}
        })
        view.loadAd(AdRequest.Builder(id).build())
        return {disposeBanner()}
    }
    private class Stars(ctx:android.content.Context):RatingBar(ctx,null,android.R.attr.ratingBarStyleSmall), Rating {
        init {setNumStars(5);setIsIndicator(true)}
    }
    private fun native(r:Request,id:String):()->Unit {
        val box=r.container ?: run {r.events.failed();return {}}
        val loader=NativeAdLoader(r.activity)
        var cancelled=false
        var creative:NativeAd?=null
        var attached:NativeAdView?=null
        fun clear(){creative?.setNativeAdEventListener(null);attached?.let{(it.parent as? ViewGroup)?.removeView(it);it.removeAllViews()};creative=null;attached=null}
        loader.loadAd(AdRequest.Builder(id).build(),NativeAdOptions.Builder().setShouldLoadImagesAutomatically(true).build(), object:NativeAdLoadListener{
            override fun onAdLoaded(ad:NativeAd){
                if(cancelled||!r.events.valid())return
                val ctx=r.activity
                val d=ctx.resources.displayMetrics.density
                fun dp(n:Int)=(n*d).toInt()
                val host=NativeAdView(ctx)
                val col=LinearLayout(ctx).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(10),dp(8),dp(10),dp(8));setBackgroundColor(Color.WHITE)}
                host.addView(col,FrameLayout.LayoutParams(-1,-2))
                fun text(size:Int)=TextView(ctx).apply{setTextSize(size.toFloat());setTextColor(0xff17212a.toInt());col.addView(this,LinearLayout.LayoutParams(-1,-2))}
                text(11).text="Ad"
                val feedback=ImageView(ctx);col.addView(feedback,LinearLayout.LayoutParams(dp(24),dp(24)))
                val title=text(16);val sponsored=text(11);val body=text(14);val icon=ImageView(ctx);col.addView(icon,LinearLayout.LayoutParams(dp(38),dp(38)))
                val media=MediaView(ctx);col.addView(media,LinearLayout.LayoutParams(-1,dp(136)))
                val domain=text(12);val favicon=ImageView(ctx);col.addView(favicon,LinearLayout.LayoutParams(dp(16),dp(16)))
                val age=text(12);val price=text(12);val reviews=text(12);val stars=Stars(ctx);col.addView(stars)
                val cta=text(14).apply{minHeight=dp(40);gravity=android.view.Gravity.CENTER;setTextColor(Color.WHITE);setBackgroundColor(0xff0f766e.toInt())};val warning=text(12)
                val binding=ad.bindNativeAd(NativeAdViewBinder.Builder(host).setFeedbackView(feedback).setTitleView(title)
                    .setIconView(icon).setSponsoredView(sponsored).setBodyView(body).setMediaView(media)
                    .setDomainView(domain).setFaviconView(favicon).setAgeView(age).setPriceView(price)
                    .setReviewCountView(reviews).setRatingView(stars).setCallToActionView(cta).setWarningView(warning).build())
                if(binding !is AdBindingResult.Success){r.events.failed();return}
                ad.setNativeAdEventListener(object:NativeAdEventListener{
                    override fun onAdClicked(){r.events.event("click")}
                    override fun onImpression(data:ImpressionData?){r.events.event("impression")}
                })
                creative=ad;attached=host
                r.events.loaded(object:Ad{
                    override fun show(){box.removeAllViews();box.addView(host,FrameLayout.LayoutParams(-1,-2))}
                    override fun destroy(){clear()}
                })
            }
            override fun onAdFailedToLoad(error:AdRequestError){r.events.failed()}
        })
        return {cancelled=true;loader.cancelLoading();clear()}
    }
    private fun interstitial(r:Request,id:String):()->Unit {
        val loader=InterstitialAdLoader(r.activity)
        loader.loadAd(AdRequest.Builder(id).build(),object:InterstitialAdLoadListener{
            override fun onAdLoaded(ad:InterstitialAd){
                if(!r.events.valid())return
                r.events.loaded(object:Ad{
                    override fun show(){
                        ad.setAdEventListener(object:InterstitialAdEventListener{
                            override fun onAdShown(){}
                            override fun onAdFailedToShow(error:AdError){r.events.event("load_failed")}
                            override fun onAdDismissed(){r.events.event("dismissed")}
                            override fun onAdClicked(){r.events.event("click")}
                            override fun onAdImpression(data:ImpressionData?){r.events.event("impression")}
                        });ad.show(r.activity)
                    }
                    override fun destroy(){ad.setAdEventListener(null)}
                })
            }
            override fun onAdFailedToLoad(error:AdRequestError){r.events.failed()}
        })
        return {loader.cancelLoading()}
    }
    private fun rewarded(r:Request,id:String):()->Unit {
        val loader=RewardedAdLoader(r.activity)
        loader.loadAd(AdRequest.Builder(id).build(),object:RewardedAdLoadListener{
            override fun onAdLoaded(ad:RewardedAd){
                if(!r.events.valid())return
                r.events.loaded(object:Ad{
                    override fun show(){ad.setAdEventListener(object:RewardedAdEventListener{
                        override fun onAdShown(){}
                        override fun onAdFailedToShow(error:AdError){r.events.event("load_failed")}
                        override fun onAdDismissed(){r.events.event("dismissed")}
                        override fun onAdClicked(){r.events.event("click")}
                        override fun onAdImpression(data:ImpressionData?){r.events.event("impression")}
                        override fun onRewarded(reward:Reward){r.events.event("reward")}
                    });ad.show(r.activity)}
                    override fun destroy(){ad.setAdEventListener(null)}
                })
            }
            override fun onAdFailedToLoad(error:AdRequestError){r.events.failed()}
        })
        return {loader.cancelLoading()}
    }
    private fun appOpen(r:Request,id:String):()->Unit {
        val loader=AppOpenAdLoader(r.activity)
        loader.loadAd(AdRequest.Builder(id).build(),object:AppOpenAdLoadListener{
            override fun onAdLoaded(ad:AppOpenAd){
                if(!r.events.valid())return
                r.events.loaded(object:Ad{
                    override fun show(){ad.setAdEventListener(object:AppOpenAdEventListener{
                        override fun onAdShown(){}
                        override fun onAdFailedToShow(error:AdError){r.events.event("load_failed")}
                        override fun onAdDismissed(){r.events.event("dismissed")}
                        override fun onAdClicked(){r.events.event("click")}
                        override fun onAdImpression(data:ImpressionData?){r.events.event("impression")}
                    });ad.show(r.activity)}
                    override fun destroy(){ad.setAdEventListener(null)}
                })
            }
            override fun onAdFailedToLoad(error:AdRequestError){r.events.failed()}
        })
        return {loader.cancelLoading()}
    }
}
