package com.metatoriworld.metanavigation

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.kakaomobility.knsdk.KNSDK
import com.kakaomobility.knsdk.KNRoutePriority
import com.kakaomobility.knsdk.common.objects.KNError
import com.kakaomobility.knsdk.guidance.knguidance.*
import com.kakaomobility.knsdk.guidance.knguidance.common.KNLocation
import com.kakaomobility.knsdk.guidance.knguidance.locationguide.KNGuide_Location
import com.kakaomobility.knsdk.guidance.knguidance.routeguide.KNGuide_Route
import com.kakaomobility.knsdk.guidance.knguidance.routeguide.objects.KNMultiRouteInfo
import com.kakaomobility.knsdk.guidance.knguidance.safetyguide.KNGuide_Safety
import com.kakaomobility.knsdk.guidance.knguidance.safetyguide.objects.KNSafety
import com.kakaomobility.knsdk.guidance.knguidance.voiceguide.KNGuide_Voice
import com.kakaomobility.knsdk.guidance.knguidance.citsguide.KNGuide_Cits
import com.kakaomobility.knsdk.map.uicustomsupport.renewal.theme.base.KNMapRouteTheme
import com.kakaomobility.knsdk.trip.kntrip.KNTrip
import com.kakaomobility.knsdk.trip.kntrip.knroute.KNRoute
import com.kakaomobility.knsdk.ui.view.KNNaviView
import com.kakaomobility.knsdk.ui.view.KNNaviView_GuideStateDelegate

/**
 * Kakao's published UI SDK owns guidance UI and event policy.
 * META NAV only supplies theme, icon and the outer application header.
 */
class OfficialGuideSession(
    private val activity:Activity,
    private val skin:MetaSkin,
    private val icon:Bitmap?,
    private val voice:Boolean,
    private val onExit:(String)->Unit,
    private val onFailure:(String)->Unit,
    private val onPhase:(String)->Unit
):KNGuidance_GuideStateDelegate,KNGuidance_LocationGuideDelegate,KNGuidance_RouteGuideDelegate,
    KNGuidance_SafetyGuideDelegate,KNGuidance_VoiceGuideDelegate,KNGuidance_CitsGuideDelegate,
    KNNaviView_GuideStateDelegate {
    private var guidance:KNGuidance?=null
    private var closed=false
    private var failed=false
    private val naviView=KNNaviView(activity,null,0)
    private val heading=TextView(activity)
    val container=LinearLayout(activity).apply {
        orientation=LinearLayout.VERTICAL
        setBackgroundColor(skin.shell)
        val header=LinearLayout(activity).apply{
            orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(10),dp(4),dp(10),dp(4))
        }
        heading.apply{
            text="META NAV · ${skin.name} · 시험용"
            setTextColor(Color.WHITE);textSize=14f;setTypeface(null,Typeface.BOLD)
        }
        header.addView(heading,LinearLayout.LayoutParams(0,-2,1f))
        header.addView(Button(activity).apply{
            text="종료";isAllCaps=false
            setOnClickListener{
                android.app.AlertDialog.Builder(activity).setTitle("안내 종료").setMessage("현재 시험 안내를 종료할까요?")
                    .setNegativeButton("취소",null).setPositiveButton("종료"){_,_->onExit("안내 종료")}.show()
            }
        },LinearLayout.LayoutParams(dp(78),dp(48)))
        addView(header,LinearLayout.LayoutParams(-1,-2))
        addView(naviView,LinearLayout.LayoutParams(-1,0,1f))
    }
    private fun dp(x:Int)=(x*activity.resources.displayMetrics.density).toInt()
    private fun fail(label:String,error:Throwable) {
        if(closed||failed)return
        failed=true
        val missing=generateSequence(error){it.cause}.take(8).filterIsInstance<NoClassDefFoundError>().firstOrNull()
        val className=missing?.message?.let{Regex("[A-Za-z0-9_/]+(?:/[A-Za-z0-9_]+)+").find(it)?.value}
        val message="$label · ${error.javaClass.simpleName}"+(className?.let{" · "+it}?:"")
        onPhase(message);onFailure(message)
    }
    private inline fun forward(label:String,block:()->Unit){
        if(closed||failed)return
        try { block() }catch(e:Exception){fail(label,e)}catch(e:LinkageError){fail(label,e)}
    }
    fun start(trip:KNTrip){
        naviView.post {
            if(closed||failed||activity.isFinishing||activity.isDestroyed)return@post
            forward("공식 길안내 초기화"){
                val g=KNSDK.sharedGuidance()?:error("Guidance unavailable")
                guidance=g
                g.guideStateDelegate=this
                g.locationGuideDelegate=this
                g.routeGuideDelegate=this
                g.safetyGuideDelegate=this
                g.voiceGuideDelegate=this
                g.citsGuideDelegate=this
                g.useBackgroundUpdate=false
                g.useDirSound=voice
                naviView.guideStateDelegate=this
                naviView.useDarkMode=skin.night
                naviView.useJcImg=true
                naviView.sndVolume=if(voice)1f else 0f
                // Apply only non-traffic route colors. Leave traffic and safety colors to the SDK.
                val day=KNMapRouteTheme.driveDay().apply { lineColors.normal=skin.color;lineColors.unknown=skin.color }
                val night=KNMapRouteTheme.driveNight().apply { lineColors.normal=skin.color;lineColors.unknown=skin.color }
                naviView.mapComponent.setRouteTheme(day,night,null,null)
                onPhase("공식 SDK 안내 요청")
                naviView.initWithGuidance(g,trip,KNRoutePriority.KNRoutePriority_Recommand,0)
            }
        }
    }
    private fun applyIcon(){
        val bitmap=icon?:return
        try{naviView.mapComponent.mapView.userLocation?.let{if(it.icon!==bitmap)it.icon=bitmap}}
        catch(_:Exception){}catch(_:LinkageError){}
    }
    fun close(){
        if(closed)return
        closed=true
        val g=guidance;guidance=null
        try{naviView.guideStateDelegate=null}catch(_:Exception){}catch(_:LinkageError){}
        if(g!=null){
            try{
                g.guideStateDelegate=null;g.locationGuideDelegate=null;g.routeGuideDelegate=null
                g.safetyGuideDelegate=null;g.voiceGuideDelegate=null;g.citsGuideDelegate=null
            }catch(_:Exception){}catch(_:LinkageError){}
            try{g.stop()}catch(_:Exception){}catch(_:LinkageError){}
        }
        container.removeView(naviView)
    }
    override fun naviViewGuideState(state:KNGuideState)=Unit
    override fun naviViewGuideEnded(){if(!closed)onExit("SDK 안내 종료")}
    override fun guidanceGuideStarted(guidance:KNGuidance)=forward("안내 시작 전달"){
        naviView.guidanceGuideStarted(guidance);applyIcon();onPhase("공식 SDK 안내 시작 완료")
    }
    override fun guidanceGuideEnded(guidance:KNGuidance)=forward("안내 종료 전달"){
        naviView.guidanceGuideEnded(guidance,true)
        heading.text="META NAV · 안내 종료"
    }
    override fun guidanceCheckingRouteChange(guidance:KNGuidance)=forward("경로 확인 전달"){naviView.guidanceCheckingRouteChange(guidance)}
    override fun guidanceOutOfRoute(guidance:KNGuidance)=forward("경로 이탈 전달"){naviView.guidanceOutOfRoute(guidance)}
    override fun guidanceRouteChanged(guidance:KNGuidance,fromRoute:KNRoute,fromLocation:KNLocation,toRoute:KNRoute,toLocation:KNLocation,changeReason:KNGuideRouteChangeReason)=forward("경로 변경 전달"){naviView.guidanceRouteChanged(guidance)}
    override fun guidanceRouteUnchanged(guidance:KNGuidance)=forward("경로 유지 전달"){naviView.guidanceRouteUnchanged(guidance)}
    override fun guidanceRouteUnchangedWithError(guidance:KNGuidance,error:KNError)=forward("경로 오류 전달"){naviView.guidanceRouteUnchangedWithError(guidance,error)}
    override fun guidanceDidUpdateIndoorRoute(guidance:KNGuidance,route:KNRoute?)=Unit
    override fun guidanceDidUpdateRoutes(guidance:KNGuidance,routes:List<KNRoute>,multiRouteInfo:KNMultiRouteInfo?)=forward("경로 데이터 전달"){naviView.guidanceDidUpdateRoutes(guidance,routes,multiRouteInfo)}
    override fun guidanceDidUpdateLocation(guidance:KNGuidance,locationGuide:KNGuide_Location)=forward("GPS 전달"){naviView.guidanceDidUpdateLocation(guidance,locationGuide);applyIcon()}
    override fun guidanceDidUpdateRouteGuide(guidance:KNGuidance,routeGuide:KNGuide_Route)=forward("차선·회전 데이터 전달"){naviView.guidanceDidUpdateRouteGuide(guidance,routeGuide)}
    override fun guidanceDidUpdateSafetyGuide(guidance:KNGuidance,safetyGuide:KNGuide_Safety?)=forward("안전 운행 데이터 전달"){naviView.guidanceDidUpdateSafetyGuide(guidance,safetyGuide)}
    override fun guidanceDidUpdateAroundSafeties(guidance:KNGuidance,safeties:List<KNSafety>?)=forward("주변 안전 정보 전달"){naviView.guidanceDidUpdateAroundSafeties(guidance,safeties)}
    override fun didUpdateCitsGuide(guidance:KNGuidance,citsGuide:KNGuide_Cits)=forward("C-ITS 전달"){naviView.didUpdateCitsGuide(guidance,citsGuide)}
    override fun shouldPlayVoiceGuide(guidance:KNGuidance,voiceGuide:KNGuide_Voice,newData:MutableList<ByteArray>):Boolean{
        if(closed||failed)return false
        return try{naviView.shouldPlayVoiceGuide(guidance,voiceGuide,newData)}
        catch(e:Exception){fail("음성 안내 오류",e);false}catch(e:LinkageError){fail("음성 안내 오류",e);false}
    }
    override fun willPlayVoiceGuide(guidance:KNGuidance,voiceGuide:KNGuide_Voice)=forward("음성 시작 전달"){naviView.willPlayVoiceGuide(guidance,voiceGuide)}
    override fun didFinishPlayVoiceGuide(guidance:KNGuidance,voiceGuide:KNGuide_Voice)=forward("음성 종료 전달"){naviView.didFinishPlayVoiceGuide(guidance,voiceGuide)}
}
