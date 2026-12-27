package kz.interhost.ads.core

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.*
import android.util.Base64
import android.view.ViewGroup
import androidx.lifecycle.*
import kz.interhost.ads.analytics.Metrics
import java.lang.ref.WeakReference
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

interface Ad {
    fun show()
    fun pause() {}
    fun resume() {}
    fun destroy()
}
interface Events {
    fun loaded(ad:Ad)
    fun failed(noFill:Boolean=false)
    fun event(type:String)
    fun valid():Boolean
}
data class Request(val activity:Activity,val container:ViewGroup?,val format:String,val unit:String,
                   val slot:JSONObject,val debug:Boolean,val events:Events,val rewardReference:String?=null)
interface Adapter {
    val provider:String
    val formats:Set<String>
    fun load(request:Request):()->Unit
}
interface Privacy {
    fun request(activity:Activity,onChange:(Boolean)->Unit)
    fun options(activity:Activity,onChange:(Boolean)->Unit)
}
fun interface RewardCallback { fun earned() }

object Interhost {
    private val main=Handler(Looper.getMainLooper())
    private val io=Executors.newSingleThreadExecutor()
    private lateinit var app:Application
    private lateinit var key:String
    private lateinit var base:String
    private lateinit var metrics:Metrics
    private val prefs get()=app.getSharedPreferences("ih_$key",Context.MODE_PRIVATE)
    private val adapters=mutableMapOf<String,Adapter>()
    private val keys=mutableMapOf<String,ByteArray>()
    private var privacy:Privacy?=null
    private var adult=false
    private var premium=true
    private var google=false
    private var consentGeneration=0L
    private var yandex=false
    private var house=false
    private var country=""
    private var config:JSONObject?=null
    private var status="not_initialized"
    private var version=0L
    private var debug=false
    private lateinit var seed:String
    private var full=false
    private var startedAt=0L
    private val actions=mutableMapOf<String,Int>()
    private var shows=0
    private var last=-86400000L
    private val running=mutableMapOf<String,Session>()
    private val now get()=System.currentTimeMillis()/1000
    private fun ui(){check(Looper.myLooper()==Looper.getMainLooper())}
    @JvmStatic fun register(adapter:Adapter){ui();check(!::app.isInitialized);adapters[adapter.provider]=adapter}
    @JvmStatic fun pin(id:String,publicKey:String){
        ui();check(!::app.isInitialized)
        keys[id]=Base64.decode(publicKey,Base64.DEFAULT).also {require(it.size==32)}
    }
    @JvmStatic fun consent(manager:Privacy){ui();privacy=manager}
    @JvmStatic fun initialize(application:Application,appKey:String,configUrl:String){
        ui()
        if(::app.isInitialized){check(key==appKey);return}
        require(appKey.matches(Regex("[a-z0-9_-]{2,64}")))
        require(URL(configUrl).let{it.protocol=="https"&&it.userInfo==null&&it.query==null&&it.ref==null})
        startedAt=SystemClock.elapsedRealtime()
        key=appKey;app=application;base=configUrl.trimEnd('/')+"/apps/$key/"
        metrics=Metrics(app)
        val info=app.packageManager.getPackageInfo(app.packageName,0)
        version=if(Build.VERSION.SDK_INT>=28)info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        debug=(app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE)!=0
        seed=prefs.getString("bucket",null)?:UUID.randomUUID().toString().also{prefs.edit().putString("bucket",it).apply()}
        status="loading"
        refresh()
    }
    private fun verify(wire:String)=Policy.verify(wire,keys,key,app.packageName,prefs.getLong("revision",0),prefs.getLong("issued",0),now){Base64.decode(it,Base64.DEFAULT)}
    private fun applyConfig(p:JSONObject){
        if(p.getLong("revision")!=config?.optLong("revision")||!p.getBoolean("enabled"))cancelAll()
        config=p;status=if(p.getBoolean("enabled"))"ready" else "disabled"
        main.postDelayed({ if(config===p && now>=p.getLong("expires_at")){status="expired";cancelAll()} },(p.getLong("expires_at")-now+1)*1000L)
    }
    private fun refresh(){
        io.execute {
            val cached=prefs.getString("wire",null)
            val old=cached?.let {runCatching{verify(it)}.getOrNull()}
            if(old!=null)main.post {if(config==null)applyConfig(old)}
            runCatching {
                val caps=adapters.keys.joinToString(",")
                val c=URL(base+"config?version=$version&sdk=1.0.0&capabilities="+caps.ifEmpty{"none"}).openConnection() as HttpsURLConnection
                try{
                    c.instanceFollowRedirects=false;c.connectTimeout=5000;c.readTimeout=6000
                    if(old!=null)c.setRequestProperty("If-None-Match",prefs.getString("etag",""))
                    if(c.responseCode==304){require(old!=null && old.getLong("expires_at")>now);return@runCatching}
                    require(c.responseCode==200 && c.contentLength<=196608)
                    val wire=c.inputStream.bufferedReader().use { reader->
                        val buffer=CharArray(4096);val s=StringBuilder()
                        while(true){val n=reader.read(buffer);if(n<0)break;s.append(buffer,0,n);require(s.length<=196608)}
                        s.toString()
                    }
                    val p=verify(wire)
                    check(prefs.edit().putString("wire",wire).putString("etag",c.getHeaderField("ETag"))
                        .putLong("revision",p.getLong("revision")).putLong("issued",p.getLong("issued_at")).commit())
                    main.post{applyConfig(p)}
                } finally {c.disconnect()}
            }.onFailure {main.post{
                status=if(old==null)"config_error" else "offline_cache"
                if(adult&&!premium)config?.optJSONObject("placements")?.let{slots->
                    val slot=slots.keys().asSequence().firstOrNull()
                    if(slot!=null){
                        val net=slots.getJSONObject(slot).optJSONObject("units")?.keys()?.asSequence()?.firstOrNull()?:"house"
                        if(allowed(net))metrics.count(slot,net,"config_error",version,"")
                    }
                }
            }}
            runCatching {metrics.flush(base+"telemetry")}
            main.postDelayed({refresh()},300000L)
        }
    }
    private fun cancelAll(){running.values.toList().forEach{it.close()}}
    @JvmStatic fun setPremiumState(value:Boolean){ui();premium=value;if(value)cancelAll()}
    @JvmStatic fun setPolicy(knownAdult:Boolean,yandexConsent:Boolean,houseConsent:Boolean,countryCode:String){
        ui();cancelAll();consentGeneration++;adult=knownAdult;yandex=adult&&yandexConsent;house=adult&&houseConsent
        if(!adult)google=false
        country=countryCode.takeIf{it.matches(Regex("[A-Z]{2}"))}?:""
    }
    @JvmStatic fun setYandexConsent(value:Boolean){ui();yandex=adult&&value;cancelAll()}
    @JvmStatic fun requestConsent(activity:Activity){ui();google=false;cancelAll();val generation=++consentGeneration
        if(adult&&!premium)privacy?.request(activity){if(generation==consentGeneration)google=adult&&it}}
    @JvmStatic fun showPrivacyOptions(activity:Activity){ui();google=false;cancelAll();val generation=++consentGeneration
        if(adult)privacy?.options(activity){if(generation==consentGeneration)google=adult&&it}}
    @JvmStatic fun frequency():JSONObject {
        ui()
        return JSONObject(if(active())config?.optJSONObject("frequency")?.toString()?:"{}" else "{}")
    }
    @JvmStatic fun rewardEnabled(feature:String):Boolean {
        ui()
        if(!active()||!adult||premium)return false
        val features=config?.optJSONArray("bonus")?:return false
        return (0 until features.length()).any{features.optString(it)==feature}
    }
    private fun dayCount(group:String):Int =
        if(prefs.getLong("day_$group",-1L)==(now+18000L)/86400L)prefs.getInt("count_$group",0) else 0
    private fun recordShow(group:String){
        prefs.edit().putLong("day_$group",(now+18000L)/86400L).putInt("count_$group",dayCount(group)+1).apply()
    }
    @JvmStatic fun diagnostics():String{ui();return "$status / revision="+(config?.optLong("revision")?:0)+" / active="+running.size}
    @JvmStatic fun bindBanner(owner:LifecycleOwner,container:ViewGroup,placement:String){
        start(owner,container,placement,setOf("banner","adaptive_banner","collapsible"),null)
    }
    @JvmStatic fun loadNative(owner:LifecycleOwner,container:ViewGroup,placement:String){
        start(owner,container,placement,setOf("native"),null)
    }
    @JvmStatic fun showInterstitial(activity:Activity,placement:String){start(activity as? LifecycleOwner,null,placement,setOf("interstitial"),null)}
    @JvmStatic fun showAppOpen(activity:Activity){start(activity as? LifecycleOwner,null,"app_open",setOf("app_open"),null)}
    @JvmStatic fun showRewarded(activity:Activity,placement:String,callback:RewardCallback):Boolean {
        if(placement in running) return false
        start(activity as? LifecycleOwner,null,placement,setOf("rewarded","rewarded_interstitial"),callback)
        return placement in running
    }
    @JvmStatic fun unbind(placement:String){ui();running[placement]?.close()}
    @JvmStatic fun cancelPendingInterstitial() {
        ui()
        running.values.toList().filter { it.format == "interstitial" && !it.showing }.forEach { it.close() }
    }

    private fun allowed(net:String)=adult&&!premium&&when(net){"admob"->google;"yandex"->yandex&&google;"house"->house;else->false}
    private fun active()=config?.let{it.getBoolean("enabled")&&!it.getBoolean("child_directed")&&it.getLong("expires_at")>now}==true
    @JvmStatic fun showVerifiedRewarded(activity:Activity,placement:String,reference:String,completed:RewardCallback){
        require(reference.matches(Regex("[A-Za-z0-9_-]{16,128}")))
        start(activity as? LifecycleOwner,null,placement,setOf("rewarded","rewarded_interstitial"),completed,reference)
    }
    private fun start(owner:LifecycleOwner?,box:ViewGroup?,k:String,formats:Set<String>,reward:RewardCallback?,reference:String?=null){
        ui()
        if(!adult||premium||!active()||owner==null||k in running)return
        val activity=owner as? Activity ?: box?.context?.let{ctx -> generateSequence(ctx){(it as? android.content.ContextWrapper)?.baseContext?.takeIf { b -> b !== it }}.filterIsInstance<Activity>().firstOrNull()} ?: return
        if(!owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)||activity.isFinishing||activity.isDestroyed)return
        if(box!=null&&(!box.isShown||!box.isAttachedToWindow||box.width<=0||box.childCount!=0))return
        val slot=config?.optJSONObject("placements")?.optJSONObject(k)?:return
        val format=slot.optString("format")
        if(format !in formats||!Policy.matches(slot,country,version))return
        val limits=slot.optJSONObject("limits")?:JSONObject()
        if(box==null){
            if(!Policy.canPresent(full,shows,last,SystemClock.elapsedRealtime(),limits))return
        }
        val f=config?.optJSONObject("frequency")
        if(f!=null&&format=="interstitial"){
            if(SystemClock.elapsedRealtime()-startedAt<f.optInt("delay",0)*1000L||dayCount("interstitial")>=f.optInt("daily",50))return
            val steps=(actions[k]?:0)+1
            actions[k]=steps
            if(steps<f.optInt("actions",1))return
        }
        if(f!=null&&format.startsWith("rewarded")&&dayCount("rewarded")>=f.optInt("videos",50))return
        val (route,variant)=runCatching{Policy.routes(slot,seed,k,now)}.getOrNull()?:return
        val alternate=slot.optBoolean("alternate")&&slot.optString("mode")=="split"&&variant.isEmpty()&&
            slot.optJSONObject("weights")?.optInt("admob")==50&&slot.optJSONObject("weights")?.optInt("yandex")==50
        val paths=if(alternate)listOf("admob","yandex") else route
        val available=paths.filter {net->
            val supported=adapters[net]?.formats?.contains(format)==true
            if(supported&&!allowed(net))metrics.count(k,net,"consent_blocked",version,variant)
            supported&&allowed(net)&&(reference==null||net=="admob")
        }
        if(available.isEmpty())return
        val candidates=if(alternate&&available.size==2){
            val next=prefs.getInt("alternate_$k",0).coerceIn(0,1)
            prefs.edit().putInt("alternate_$k",1-next).apply()
            listOf(available[next])
        }else available
        if(box==null)full=true
        val session=Session(WeakReference(activity),WeakReference(owner),WeakReference(box),box==null,k,slot,format,reward,candidates,variant,reference)
        running[k]=session
        owner.lifecycle.addObserver(session)
        session.begin(0)
    }
    private class Session(val activity:WeakReference<Activity>,val owner:WeakReference<LifecycleOwner>,
        val box:WeakReference<ViewGroup?>,val fullscreen:Boolean,val k:String,val slot:JSONObject,val format:String,
        val reward:RewardCallback?,val route:List<String>,val variant:String,val reference:String?):DefaultLifecycleObserver {
        var attempt=Attempt()
        var ad:Ad?=null
        var cancel:(()->Unit)?=null
        var showing=false
        var pendingTimeout:Runnable?=null
        private val detach=object:android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v:android.view.View){}
            override fun onViewDetachedFromWindow(v:android.view.View)=close()
        }
        init { box.get()?.addOnAttachStateChangeListener(detach) }
        var closed=false
        var impressed=false
        fun close(){
            if(closed)return
            closed=true;attempt.close();pendingTimeout?.let{main.removeCallbacks(it)};pendingTimeout=null
            box.get()?.removeOnAttachStateChangeListener(detach)
            owner.get()?.lifecycle?.removeObserver(this)
            running.remove(k)
            if(fullscreen)full=false
            runCatching{cancel?.invoke()};cancel=null
            runCatching{ad?.destroy()};ad=null
        }
        override fun onDestroy(owner:LifecycleOwner)=close()
        override fun onPause(owner:LifecycleOwner){if(!showing)close() else ad?.pause()}
        override fun onResume(owner:LifecycleOwner){if(active())ad?.resume() else close()}
        fun begin(index:Int){
            if(closed)return
            val a=activity.get()
            if(a==null||index>=route.size||a.isDestroyed||a.isFinishing){close();return}
            val net=route[index]
            val current=Attempt();attempt=current
            val listener=object:Events {
                fun count(type:String)=metrics.count(k,net,type,version,variant)
                override fun valid()=!closed&&current===attempt&&active()&&
                    Policy.eligible(adult,premium,allowed(net),
                        owner.get()?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED)==true,
                        config?.optLong("expires_at")?:0,now)&&
                    (fullscreen||box.get()?.isShown==true)
                fun fail(type:String){
                    if(!current.complete(false))return
                    pendingTimeout?.let{main.removeCallbacks(it)};pendingTimeout=null
                    count(type);cancel?.invoke();cancel=null
                    if(index+1<route.size&&!fullscreen)main.postDelayed({begin(index+1)},500L*(index+1))
                    else close()
                }
                override fun failed(noFill:Boolean)=fail(if(noFill)"no_fill" else "load_failed")
                override fun loaded(ad:Ad){
                    if(!valid()||!current.complete(true)){if(this@Session.ad!==ad)ad.destroy();return}
                    pendingTimeout?.let{main.removeCallbacks(it)};pendingTimeout=null
                    count("loaded");this@Session.ad=ad;showing=true
                    runCatching{ad.show()}.onFailure{count("load_failed");close()}
                }
                override fun event(type:String){
                    if(closed||current!==attempt||!showing)return
                    if(type=="reward"){
                        if(!allowed(net)||!active()||!current.reward())return
                        reward?.earned()
                    }
                    if(type=="impression"&&!impressed){
                        impressed=true
                        if(fullscreen){shows++;last=SystemClock.elapsedRealtime()}
                        if(format=="interstitial"){actions[k]=0;recordShow("interstitial")}
                        if(format.startsWith("rewarded"))recordShow("rewarded")
                    }
                    count(type)
                    if(type=="dismissed"||type=="load_failed")close()
                }
            }
            if(!listener.valid()){close();return}
            val timeout=if(format=="app_open")2500L else if(format=="interstitial")1500L else slot.optJSONObject("limits")?.optLong("timeout_ms",7000)?.coerceIn(1000L,15000L)?:7000L
            listener.count("request_started")
            pendingTimeout=Runnable{listener.fail("timeout")}.also{main.postDelayed(it,timeout)}
            val request=Request(a,box.get(),format,slot.optJSONObject("units")?.optString(net)?:"",slot,debug || config?.optBoolean("test_mode", false)==true,listener,reference)
            runCatching{adapters.getValue(net).load(request)}.onSuccess{if(closed||current!==attempt)it() else cancel=it}.onFailure{listener.failed()}
        }
    }
}

