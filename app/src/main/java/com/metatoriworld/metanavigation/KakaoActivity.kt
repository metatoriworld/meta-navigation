package com.metatoriworld.metanavigation

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.OnBackPressedCallback
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.Handler
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.MotionEvent
import android.os.SystemClock
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import com.kakaomobility.knsdk.KNSDK
import com.kakaomobility.knsdk.common.objects.KNError
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance_GuideStateDelegate
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance_LocationGuideDelegate
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance_RouteGuideDelegate
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance_SafetyGuideDelegate
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance_VoiceGuideDelegate
import com.kakaomobility.knsdk.guidance.knguidance.safetyguide.KNGuide_Safety
import com.kakaomobility.knsdk.guidance.knguidance.safetyguide.objects.KNSafety
import com.kakaomobility.knsdk.guidance.knguidance.safetyguide.objects.KNSafety_Camera
import com.kakaomobility.knsdk.guidance.knguidance.safetyguide.objects.KNSafety_Section
import com.kakaomobility.knsdk.guidance.knguidance.voiceguide.KNGuide_Voice
import com.kakaomobility.knsdk.guidance.knguidance.KNGuideRouteChangeReason
import com.kakaomobility.knsdk.guidance.knguidance.common.KNLocation
import com.kakaomobility.knsdk.guidance.knguidance.locationguide.KNGuide_Location
import com.kakaomobility.knsdk.guidance.knguidance.routeguide.KNGuide_Route
import com.kakaomobility.knsdk.guidance.knguidance.routeguide.objects.KNDirection
import com.kakaomobility.knsdk.guidance.knguidance.routeguide.objects.KNMultiRouteInfo
import com.kakaomobility.knsdk.trip.kntrip.KNTrip
import com.kakaomobility.knsdk.trip.kntrip.knroute.KNRoute
import com.kakaomobility.knsdk.KNRoutePriority
import com.kakaomobility.knsdk.common.objects.KNPOI
import com.kakaomobility.knsdk.common.util.FloatPoint
import com.kakaomobility.knsdk.map.knmaprenderer.objects.KNMapCameraUpdate
import com.kakaomobility.knsdk.map.knmapview.KNMapView
import com.kakaomobility.knsdk.map.uicustomsupport.renewal.theme.base.KNMapTheme
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

/** Experimental SDK guidance; no fabricated guidance values. */
class KakaoActivity : AppCompatActivity(), LocationListener, KNGuidance_GuideStateDelegate,
    KNGuidance_LocationGuideDelegate, KNGuidance_RouteGuideDelegate,
    KNGuidance_SafetyGuideDelegate, KNGuidance_VoiceGuideDelegate {
    companion object {
        private var installed = false
        private var authenticated = false
    }
    private val bg=Color.rgb(16,23,32)
    private val fg=Color.rgb(240,245,248)
    private val muted=Color.rgb(160,173,185)
    private val panel=Color.rgb(28,40,52)
    private val mint=Color.rgb(65,226,188)
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var key: EditText
    private lateinit var authButton: Button
    private lateinit var manager: LocationManager
    private var map: KNMapView? = null
    private var fix: Location? = null
    private var ready = false
    private var busy = false
    private var pendingKey: String? = null
    private var foreground = false
    private var gpsStatus: TextView? = null
    private var followRequested = true
    private var plannedTrip: KNTrip? = null
    private var destinationName = ""
    private var guide: KNGuidance? = null
    private var guidanceReady = false
    private var voice = true
    private var rerouting = false
    private var lastGuideFix = 0L
    private var nextTurn: KNDirection? = null
    private var speedText: TextView? = null
    private var directionText: TextView? = null
    private var journeyText: TextView? = null
    private var guideButton: Button? = null
    private var voiceButton: Button? = null
    private var centerMarker: View? = null
    private var latestGps: Location? = null
    private var officialSession: OfficialGuideSession? = null
    private var skinButton: Button? = null
    private val skinPrefs by lazy { getSharedPreferences("meta_skin",MODE_PRIVATE) }
    private val iconFile by lazy { File(filesDir,"vehicle_skin.png") }
    private fun currentSkin():MetaSkin = MetaSkin.ALL.firstOrNull{it.id==skinPrefs.getString("skin","mint_day")}?:MetaSkin.ALL.first()
    private fun updateSkinButton(){skinButton?.text="스킨 · "+currentSkin().name}
    private fun skinSettings(){
        if(guide!=null||officialSession!=null){Toast.makeText(this,"안내 종료 후 스킨 설정",Toast.LENGTH_SHORT).show();return}
        val options=arrayOf("스킨 선택: "+currentSkin().name,"내 차량 PNG 적용","기본 차량 아이콘 복원")
        AlertDialog.Builder(this).setTitle("META NAV 스킨").setItems(options){_,index->
            when(index){
                0->{
                    val values=MetaSkin.ALL
                    AlertDialog.Builder(this).setTitle("스킨 선택").setSingleChoiceItems(values.map{it.name}.toTypedArray(),values.indexOf(currentSkin())){dialog,i->
                        skinPrefs.edit().putString("skin",values[i].id).apply()
                        updateSkinButton();dialog.dismiss()
                        Toast.makeText(this,"다음 안내 시작 시 적용",Toast.LENGTH_SHORT).show()
                    }.setNegativeButton("취소",null).show()
                }
                1->{
                    val intent=Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE);type="image/png" }
                    try{startActivityForResult(intent,410)}catch(_:Exception){Toast.makeText(this,"이미지 선택기를 열 수 없습니다",Toast.LENGTH_SHORT).show()}
                }
                2->{iconFile.delete();Toast.makeText(this,"기본 차량 아이콘 복원",Toast.LENGTH_SHORT).show()}
            }
        }.setNegativeButton("닫기",null).show()
    }
    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode!=410||resultCode!=Activity.RESULT_OK)return
        val uri=data?.data?:return
        try{
            val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,bounds)}
            if(bounds.outWidth<=0||bounds.outHeight<=0||bounds.outMimeType!="image/png")error("PNG required")
            var sample=1
            while(maxOf(bounds.outWidth,bounds.outHeight)/sample>512)sample*=2
            val source=contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("decode failed")
            val scale=(112f/maxOf(source.width,source.height)).coerceAtMost(1f)
            val resized=Bitmap.createScaledBitmap(source,(source.width*scale).roundToInt().coerceAtLeast(1),(source.height*scale).roundToInt().coerceAtLeast(1),true)
            val temp=File(filesDir,"vehicle_skin.tmp")
            temp.outputStream().use{if(!resized.compress(Bitmap.CompressFormat.PNG,100,it))error("write failed")}
            if(!temp.renameTo(iconFile))error("save failed")
            if(resized!==source)resized.recycle()
            source.recycle()
            Toast.makeText(this,"차량 아이콘 저장 · 다음 안내에서 적용",Toast.LENGTH_SHORT).show()
        }catch(_:Exception){Toast.makeText(this,"PNG 불러오기 실패",Toast.LENGTH_SHORT).show()}
    }
    private fun startOfficialGuide(){
        val trip=plannedTrip
        if(trip==null||!foreground||officialSession!=null||guide!=null||usableFix()==null){
            status.text="공식 안내 시작 대기 · 경로와 정확한 GPS를 확인하세요"
            Toast.makeText(this,status.text,Toast.LENGTH_LONG).show()
            return
        }
        status.text="공식 SDK 주행 화면 생성 중"
        tts?.stop();ttsTesting=false
        phase("공식 SDK 주행 화면 생성")
        val skin=currentSkin()
        val session=try{
            OfficialGuideSession(this,skin,if(iconFile.isFile) BitmapFactory.decodeFile(iconFile.absolutePath) else null,voice,
                onExit={message->endOfficialGuide(message)},
                onFailure={message->handler.post{
                    endOfficialGuide(message)
                    if(!isFinishing&&!isDestroyed){
                        status.text=message
                        AlertDialog.Builder(this).setTitle("공식 안내 연결 실패").setMessage(message+"\n정차 상태에서 다시 시도해 주세요.").setPositiveButton("확인",null).show()
                    }
                }},
                onPhase={label->phase(label)})
        }catch(e:Exception){officialStartFailed("공식 주행 화면 생성 실패",e);return}
        catch(e:LinkageError){officialStartFailed("공식 주행 화면 로딩 실패",e);return}
        officialSession=session
        // The official guidance view owns the GPS/map/presentation while it is visible.
        handler.removeCallbacks(tick);manager.removeUpdates(this)
        setContentView(session.container)
        session.start(trip)
    }
    private fun officialStartFailed(label:String,error:Throwable){
        failure(label,error)
        val missing=generateSequence(error){it.cause}.take(8).filterIsInstance<NoClassDefFoundError>().firstOrNull()
        val className=missing?.message?.let{Regex("[A-Za-z0-9_/]+(?:/[A-Za-z0-9_]+)+").find(it)?.value}
        val detail=status.text.toString()+(className?.let{"\n누락 클래스: "+it}?:"")
        status.text=detail
        AlertDialog.Builder(this).setTitle("공식 안내 연결 실패").setMessage(detail).setPositiveButton("확인",null).show()
    }
    private fun endOfficialGuide(message:String,restore:Boolean=true){
        val session=officialSession?:return
        officialSession=null
        session.close()
        plannedTrip=null;displayedRoute=null
        if(restore&&foreground&&!isFinishing&&!isDestroyed){
            map=null;ready=false
            showMap()
            Toast.makeText(this,message,Toast.LENGTH_LONG).show()
        }
    }
    private var displayedRoute: KNRoute? = null
    private var safetyText: TextView? = null
    private var voiceStatus: TextView? = null
    private var safetyData: List<KNSafety> = emptyList()
    private var sdkVoiceEvents = 0
    private var voicePlaying = false
    private var voiceMessage = "SDK 음성 대기"
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsTesting = false
    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private fun refreshVoiceStatus() {
        val audio=getSystemService(AUDIO_SERVICE) as AudioManager
        val volume=audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        voiceStatus?.text=(if(!voice&&!voiceMessage.startsWith("기기")&&!ttsTesting) "SDK 음성 꺼짐" else voiceMessage)+" · 미디어 "+(if(volume==0) "음소거" else "$volume/${audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)}")
    }
    private fun testDeviceVoice() {
        if(guide!=null){Toast.makeText(this,"안내 종료 후 정차 상태에서 음성 테스트",Toast.LENGTH_SHORT).show();return}
        if(!foreground||ttsTesting)return
        ttsTesting=true
        voiceMessage="기기 음성 준비 중";refreshVoiceStatus()
        if(ttsReady) { speakTest();return }
        tts?.shutdown();tts=null
        tts=TextToSpeech(this) { result ->
            handler.post {
                if(isFinishing||isDestroyed||!foreground){ttsTesting=false;return@post}
                if(result!=TextToSpeech.SUCCESS) {
                    ttsTesting=false;voiceMessage="기기 음성 엔진 초기화 실패";refreshVoiceStatus();return@post
                }
                val engine=tts
                if(engine==null||engine.setLanguage(Locale.KOREA)<TextToSpeech.LANG_AVAILABLE) {
                    ttsTesting=false;voiceMessage="한국어 TTS 설정 필요";refreshVoiceStatus();return@post
                }
                engine.setAudioAttributes(audioAttributes)
                engine.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
                    override fun onStart(id:String?){handler.post{voiceMessage="기기 음성 재생 중";refreshVoiceStatus()}}
                    override fun onDone(id:String?){handler.post{ttsTesting=false;voiceMessage="기기 음성 재생 완료 (SDK 별도)";refreshVoiceStatus()}}
                    @Deprecated("Deprecated in Java")
                    override fun onError(id:String?){handler.post{ttsTesting=false;voiceMessage="기기 음성 재생 오류";refreshVoiceStatus()}}
                })
                ttsReady=true;speakTest()
            }
        }
        handler.postDelayed({if(ttsTesting&&!ttsReady){ttsTesting=false;voiceMessage="기기 음성 준비 지연";refreshVoiceStatus()}},10000L)
    }
    private fun speakTest(){
        if(!foreground||guide!=null){ttsTesting=false;return}
        val result=tts?.speak("메타 내비, 음성 테스트입니다.",TextToSpeech.QUEUE_FLUSH,null,"meta-nav-test")
        if(result!=TextToSpeech.SUCCESS){ttsTesting=false;voiceMessage="기기 음성 재생 실패";refreshVoiceStatus()}
    }
    private fun clearSafety() {
        safetyData=emptyList()
        safetyText?.visibility=View.GONE
        safetyText?.setTextColor(fg)
    }
    private fun refreshSafety(loc: KNLocation) {
        // The SDK exposes enforcement-point limits, not a universal current-road speed limit.
        val candidates=safetyData.filterIsInstance<KNSafety_Camera>().filter {
            !it.passed && it.speedLimit>0 && it.location.route===loc.route && loc.route!=null
        }.map { it to (it.location.distFromS-loc.distFromS) }
            .filter { it.second in 0..1000 }.sortedBy { it.second }
        val item=candidates.firstOrNull()
        if(item==null) {
            safetyText?.visibility=View.GONE;safetyText?.setTextColor(fg);return
        }
        safetyText?.visibility=View.VISIBLE
        val(camera,dist)=item
        val type=if(camera is KNSafety_Section) "구간 단속" else "앞 단속"
        safetyText?.text=if(camera.isVariableSpeedLimit) "$type · 가변 제한 · "+metres(dist)
            else "$type ${camera.speedLimit} km/h · "+metres(dist)
        safetyText?.setTextColor(if(camera.onViolation) Color.rgb(255,128,120) else fg)
    }
    private fun displayRoute(route:KNRoute,force:Boolean=false) {
        if(force||displayedRoute!==route){
            if(sdkAction("SDK 경로 표시"){map?.setRoute(route)})displayedRoute=route
        }
    }
    private fun clearRoute() {
        sdkAction("경로선 제거"){map?.removeRoutesAll()}
        displayedRoute=null
    }
    override fun guidanceDidUpdateSafetyGuide(guidance:KNGuidance,safetyGuide:KNGuide_Safety?) {
        if(guide!==guidance||rerouting)return
        safetyData=safetyGuide?.safetiesOnGuide.orEmpty()
        if(safetyData.isEmpty())clearSafety()
    }
    override fun guidanceDidUpdateAroundSafeties(guidance:KNGuidance,safeties:List<KNSafety>?) = Unit
    override fun shouldPlayVoiceGuide(guidance:KNGuidance,voiceGuide:KNGuide_Voice,newData:MutableList<ByteArray>):Boolean {
        if(guide!==guidance||!foreground||!voice)return false
        sdkVoiceEvents++
        voiceMessage="SDK 음성 요청 $sdkVoiceEvents 회"
        refreshVoiceStatus()
        // Keep Kakao's original recorded data and use device navigation/media audio routing.
        try { voiceGuide.setAudioAttribute(audioAttributes) } catch(_:Exception){} catch(_:LinkageError){}
        return true
    }
    override fun willPlayVoiceGuide(guidance:KNGuidance,voiceGuide:KNGuide_Voice) {
        if(guide!==guidance)return
        voicePlaying=true;voiceMessage="SDK 음성 재생 중 ($sdkVoiceEvents)";refreshVoiceStatus()
    }
    override fun didFinishPlayVoiceGuide(guidance:KNGuidance,voiceGuide:KNGuide_Voice) {
        if(guide!==guidance)return
        voicePlaying=false;voiceMessage="SDK 음성 재생 완료 ($sdkVoiceEvents)";refreshVoiceStatus()
    }
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            if (!foreground || isFinishing || isDestroyed) return
            refreshTelemetry()
            refreshVoiceStatus()
            if (guide != null && !guideFresh()) {
                safetyText?.visibility=View.GONE;safetyText?.setTextColor(fg)
            }
            if (guide != null && !rerouting && !guideFresh()) {
                directionText?.text = "GPS 안내 신호 대기"
                journeyText?.text = destinationName + " · 남은 거리/시간 대기"
            }
            handler.postDelayed(this,1000L)
        }
    }
    private fun guideFresh() = !rerouting && lastGuideFix > 0 && SystemClock.elapsedRealtime()-lastGuideFix <= 5000L
    private fun refreshTelemetry() {
        val f = latestGps?.takeIf { fresh(it) && SystemClock.elapsedRealtimeNanos()-it.elapsedRealtimeNanos <= 5_000_000_000L }
        val kph = f?.takeIf { it.hasSpeed() && it.speed.isFinite() && it.speed >= 0f }?.speed?.times(3.6f)?.roundToInt()
        speedText?.text = (kph?.toString() ?: "—") + " km/h"
        if (usableFix()==null) gpsStatus?.text="GPS: 정확한 위치 수신 대기"
    }
    private fun updateGuideButton() {
        guideButton?.isEnabled = guide != null || (plannedTrip != null && !busy && ready)
        guideButton?.text = if (guide != null) "안내 종료" else "공식 안내 시작"
        voiceButton?.text = if (voice) "음성 켜짐" else "음성 꺼짐"
        refreshVoiceStatus()
        centerMarker?.visibility = if (followRequested) View.GONE else View.VISIBLE
    }
    private fun turnLabel(direction: KNDirection):String = when(direction.rgCode.value.toInt()) {
        0 -> "↑ 직진"
        1 -> "↰ 좌회전"
        2 -> "↱ 우회전"
        3 -> "↶ 유턴"
        5 -> "↖ 왼쪽 갈림길"
        6 -> "↗ 오른쪽 갈림길"
        7,8,9 -> "도로 진출"
        10,11,12 -> "도로 진입"
        14 -> "고가도로"
        15 -> "지하차도"
        16,17 -> "측면도로"
        101 -> "목적지"
        1000 -> "경유지"
        else -> "다음 안내 확인"
    }
    private fun metres(m:Int):String=if(m<1000) "$m m" else String.format(Locale.KOREA,"%.1f km",m/1000f)
    private fun requestGuide() {
        if (guide != null) { stopGuide("시험 안내 종료"); return }
        if (plannedTrip==null || busy || !ready) { status.text="경로 검색과 지도 로딩을 먼저 완료하세요"; return }
        if (usableFix()==null) { status.text="정확한 위치 수신을 기다려 주세요"; return }
        AlertDialog.Builder(this).setTitle("공식 안내 시작")
            .setMessage("아직 실차 안전 검증이 끝나지 않았습니다. 정차한 상태에서 테스트하고 실제 운전은 검증된 내비게이션을 이용하세요.")
            .setNegativeButton("취소",null).setNeutralButton("기존 시험 화면"){_,_->startGuide()}
            .setPositiveButton("공식 안내 시작"){_,_-> startOfficialGuide()}.show()
    }
    private fun startGuide() {
        val trip=plannedTrip ?: return
        if(!foreground||guide!=null||usableFix()==null)return
        lastGuideFix=0L;nextTurn=null;guidanceReady=false;rerouting=false
        tts?.stop();ttsTesting=false;clearSafety()
        sdkVoiceEvents=0;voicePlaying=false;voiceMessage="SDK 음성 대기"
        directionText?.text="안내 준비 중"
        journeyText?.text=destinationName+" · 안내 데이터 대기"
        val ok=sdkAction("시험 안내 시작") {
            val g=KNSDK.sharedGuidance() ?: error("SDK guidance unavailable")
            guide=g
            g.guideStateDelegate=this
            g.locationGuideDelegate=this
            g.routeGuideDelegate=this
            g.safetyGuideDelegate=this
            g.voiceGuideDelegate=this
            g.useBackgroundUpdate=false
            g.useDirSound=voice
            followRequested=true
            centerOnFix()
            status.text="시험 안내 · SDK 응답 대기"
            g.startWithTrip(trip,KNRoutePriority.KNRoutePriority_Recommand,0)
        }
        if (!ok) stopGuide("시험 안내 시작 실패 · 다시 경로를 검색하세요")
        updateGuideButton()
    }
    private fun stopGuide(message:String, stopSdk:Boolean=true) {
        val g=guide
        guide=null;guidanceReady=false;rerouting=false;lastGuideFix=0L;nextTurn=null
        if(g!=null) {
            try { g.guideStateDelegate=null;g.locationGuideDelegate=null;g.routeGuideDelegate=null;g.safetyGuideDelegate=null;g.voiceGuideDelegate=null } catch(_:Exception){} catch(_:LinkageError){}
            if(stopSdk) try { g.stop() } catch(_:Exception){} catch(_:LinkageError){}
        }
        plannedTrip=null
        clearSafety();clearRoute();voicePlaying=false;voiceMessage="SDK 음성 대기"
        directionText?.text="목적지를 다시 검색하세요"
        journeyText?.text="경로 미선택"
        status.text=message
        updateGuideButton()
    }
    override fun guidanceGuideStarted(guidance:KNGuidance) {
        if(guide!==guidance)return
        guidanceReady=true
        guidance.routesOnGuide?.firstOrNull()?.let{displayRoute(it,true)}
        status.text="시험 안내 중 · 실차 검증 전"
        updateGuideButton()
    }
    override fun guidanceGuideEnded(guidance:KNGuidance) {
        if(guide===guidance)stopGuide("SDK 안내 종료",false)
    }
    override fun guidanceCheckingRouteChange(guidance:KNGuidance) {
        if(guide!==guidance)return
        rerouting=true;nextTurn=null;lastGuideFix=0L;clearSafety()
        directionText?.text="경로 재확인 중";journeyText?.text="거리/시간 갱신 대기"
        status.text="SDK 경로 변경 확인 중"
    }
    override fun guidanceDidUpdateIndoorRoute(guidance:KNGuidance,route:KNRoute?) = Unit
    override fun guidanceDidUpdateRoutes(guidance:KNGuidance,routes:List<KNRoute>,multiRouteInfo:KNMultiRouteInfo?) {
        if(guide!==guidance)return
        routes.firstOrNull()?.let { route -> displayRoute(route) }
    }
    override fun guidanceOutOfRoute(guidance:KNGuidance) {
        if(guide!==guidance)return
        rerouting=true;nextTurn=null;lastGuideFix=0L;clearSafety()
        directionText?.text="경로 이탈 · 안내 대기";journeyText?.text="거리/시간 갱신 대기"
        status.text="SDK 경로 이탈 감지"
    }
    override fun guidanceRouteChanged(guidance:KNGuidance,fromRoute:KNRoute,fromLocation:KNLocation,toRoute:KNRoute,toLocation:KNLocation,changeReason:KNGuideRouteChangeReason) {
        if(guide!==guidance)return
        clearSafety()
        displayRoute(toRoute,true)
        rerouting=false;nextTurn=null;lastGuideFix=0L
        status.text="SDK 경로 변경 완료"
    }
    override fun guidanceRouteUnchanged(guidance:KNGuidance) {
        if(guide!==guidance)return
        rerouting=false;nextTurn=null;lastGuideFix=0L;clearSafety()
        status.text="SDK 기존 경로 유지"
    }
    override fun guidanceRouteUnchangedWithError(guidance:KNGuidance,error:KNError) {
        if(guide!==guidance)return
        rerouting=true;nextTurn=null;lastGuideFix=0L;clearSafety()
        status.text="경로 갱신 실패 (${error.code})"
        directionText?.text="정차 후 경로를 다시 검색하세요"
    }
    override fun guidanceDidUpdateRouteGuide(guidance:KNGuidance,routeGuide:KNGuide_Route) {
        if(guide!==guidance||rerouting)return
        nextTurn=routeGuide.curDirection
    }
    override fun guidanceDidUpdateLocation(guidance:KNGuidance,locationGuide:KNGuide_Location) {
        if(guide!==guidance||!foreground||!guidanceReady)return
        sdkAction("SDK 위치 안내 갱신") {
            val matched=locationGuide.gpsMatched
            val raw=locationGuide.gpsOrigin
            if(!matched.valid||!matched.posTrust||!raw.valid||!raw.posTrust)return
            val p=matched.pos
            if(followRequested) showPosition(FloatPoint(p.x.toFloat(),p.y.toFloat()), if(matched.angleTrust)matched.angle.toFloat() else null)
            if(rerouting)return
            val loc=locationGuide.locationForPrimaryRoute ?: return
            lastGuideFix=SystemClock.elapsedRealtime()
            // Only trim the route with trustworthy, SDK-matched progress on the primary route.
            if(loc.route!=null&&loc.route===displayedRoute) {
                sdkAction("통과 경로 제거"){map?.cullPassedRoute(loc,false)}
            }
            safetyData=guidance.safetyGuide?.safetiesOnGuide.orEmpty()
            refreshSafety(loc)
            val direction=nextTurn
            val dist=direction?.takeIf{loc.route!=null&&it.location.route===loc.route}?.let { loc.distToLocation(it.location).toInt() }
            directionText?.text=if(direction!=null&&dist!=null&&dist>=0) metres(dist)+" · "+turnLabel(direction) else "SDK 다음 안내 대기"
            val trip=guidance.trip
            val remaining=trip?.remainDist()?.toInt()
            val time=trip?.remainTime()?.toInt()
            journeyText?.text=if(remaining!=null&&remaining>=0&&time!=null&&time>=0)
                destinationName+" · "+metres(remaining)+" · 약 "+((time+59)/60)+"분"
                else destinationName+" · 남은 거리/시간 대기"
        }
    }
    private fun showPosition(point:FloatPoint,angle:Float?) {
        val view=map?:return
        try {
            view.userLocation?.apply {
                coordinate=point
                isVisible=true
                if(angle!=null&&angle.isFinite())this.angle=angle
            }
        } catch(_:Exception){} catch(_:LinkageError){}
        if(followRequested)moveTo(point)
    }
    private fun phase(label:String){KakaoDiagnostics.record(this,label)}
    private fun failure(label:String,e:Throwable){
        val missing=if(e is NoClassDefFoundError) Regex("L[A-Za-z0-9_/$]+;").find(e.message.orEmpty())?.value?.removeSuffix(";")?.substringAfterLast('/') else null
        val detail="$label · ${e.javaClass.simpleName}"+(missing?.let{" · $it"}?:"")
        phase(detail)
        if(::status.isInitialized)status.text=detail
    }
    private inline fun sdkAction(label:String,block:()->Unit):Boolean{
        phase(label)
        return try{block();true}catch(e:Exception){failure(label,e);false}catch(e:LinkageError){failure(label,e);false}
    }
    private fun dp(x:Int)=(x*resources.displayMetrics.density).roundToInt()
    private fun background(c:Int)=GradientDrawable().apply{setColor(c);cornerRadius=dp(14).toFloat()}
    private fun txt(s:String,size:Float,color:Int=fg,bold:Boolean=false)=TextView(this).apply{
        text=s;textSize=size;setTextColor(color);setPadding(dp(8),dp(5),dp(8),dp(5))
        if(bold) typeface=Typeface.DEFAULT_BOLD
    }
    private fun btn(s:String,accent:Boolean=false,action:()->Unit)=Button(this).apply{
        text=s;textSize=14f;isAllCaps=false;setTextColor(if(accent) bg else fg)
        background=background(if(accent)mint else panel);minimumHeight=dp(48)
        setOnClickListener{action()}
    }
    private fun add(v:View){root.addView(v,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(8)})}
    private fun layout() {
        root=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL;setBackgroundColor(bg)
            setPadding(dp(12),dp(8),dp(12),dp(10))
        }
        setContentView(root)
        window.statusBarColor=bg;window.navigationBarColor=bg
        val h=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL }
        h.addView(btn("‹ 뒤로"){closeMap()},LinearLayout.LayoutParams(dp(86),dp(48)))
        h.addView(txt("META NAV · v0.4.1",20f,fg,true),LinearLayout.LayoutParams(0,-2,1f))
        add(h)
        status=txt("",14f,mint,true).apply{background=background(panel)}
        add(status)
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this,object:OnBackPressedCallback(true){
            override fun handleOnBackPressed(){
                if(officialSession!=null)endOfficialGuide("안내 종료") else closeMap()
            }
        })
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream=AudioManager.STREAM_MUSIC
        manager=getSystemService(LOCATION_SERVICE) as LocationManager
        phase("카카오 연결 화면 열기")
        if(authenticated && hasPermission()) showAuthenticated() else showConnect()
    }
    private fun showConnect(){
        layout()
        status.text="카카오 SDK 인증 · 정차 상태에서 설정"
        add(txt("앱 키는 GitHub로 보내지 않습니다. 지금 입력한 키는 카카오 SDK 인증에 사용됩니다.",14f,muted))
        key=EditText(this).apply{
            hint="네이티브 앱 키";setHintTextColor(muted);setTextColor(fg)
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        add(key)
        val hash=signingHash()
        add(txt("Android 패키지명\n$packageName",14f,fg,true))
        add(btn("패키지명 복사"){copy(packageName)})
        add(txt("현재 설치 APK 키 해시\n$hash",14f,fg,true))
        add(btn("키 해시 복사"){copy(hash)})
        add(txt("카카오 개발자센터의 해당 네이티브 앱 키에서 위 패키지명과 키 해시를 등록해야 합니다. 새 APK 서명에 따라 해시가 다를 수 있습니다.",13f,muted))
        authButton=btn("카카오 SDK 인증 및 지도 열기",true) {
            val value=key.text.toString().trim()
            if(!authenticated && value.isBlank()){
                status.text="네이티브 앱 키를 입력하세요";return@btn
            }
            if(!hasPermission()){
                pendingKey=value
                requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION),201)
            }else if(authenticated){key.text.clear();showAuthenticated()}else connect(value)
        }
        add(authButton)
        add(txt("인증 및 지도 사용 시 카카오모빌리티에 지도 요청과 위치 정보가 전달될 수 있습니다. 실제 주행 안내 기능은 시험 단계이며 운전용으로 사용하지 마세요.",12f,muted))
    }
    private fun copy(s:String){
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("META NAV",s))
        Toast.makeText(this,"복사되었습니다",Toast.LENGTH_SHORT).show()
    }
    @Suppress("DEPRECATION")
    private fun signingHash():String=try{
        val info=if(Build.VERSION.SDK_INT>=28)
            packageManager.getPackageInfo(packageName,PackageManager.GET_SIGNING_CERTIFICATES)
        else packageManager.getPackageInfo(packageName,PackageManager.GET_SIGNATURES)
        val signature=if(Build.VERSION.SDK_INT>=28) info.signingInfo?.apkContentsSigners?.firstOrNull()
            else info.signatures?.firstOrNull()
        if(signature==null) "확인 실패" else Base64.encodeToString(MessageDigest.getInstance("SHA-1").digest(signature.toByteArray()),Base64.NO_WRAP)
    }catch(e:Exception){"확인 실패"}
    private fun hasPermission()=checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray){
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==201){
            val value=pendingKey;pendingKey=null
            if(!hasPermission())status.text="정확한 위치 권한을 허용해야 합니다"
            else if(authenticated)showAuthenticated()
            else if(!value.isNullOrBlank())connect(value)
        }
    }
    private fun connect(value:String){
        if(busy)return
        busy=true;authButton.isEnabled=false;status.text="카카오 SDK 인증 중…"
        try{
            if(!installed){
                phase("SDK 설치")
                val sdkDir=java.io.File(filesDir,"kakao-navigation").apply{mkdirs()}
                KNSDK.install(application,sdkDir.absolutePath)
                installed=true
            }
            val prefs=getSharedPreferences("kakao_settings",MODE_PRIVATE)
            val userId=prefs.getString("installation_id",null) ?: UUID.randomUUID().toString().also{
                prefs.edit().putString("installation_id",it).apply()
            }
            phase("SDK 인증 요청")
            KNSDK.initializeWithAppKey(value,"0.4.0",userId){error->
                runOnUiThread{
                    busy=false
                    if(isFinishing||isDestroyed)return@runOnUiThread
                    authButton.isEnabled=true
                    if(error!=null){
                        phase("SDK 인증 실패 (${error.code})")
                        status.text="인증 실패 (${error.code}) · 키 및 패키지/키 해시 확인"
                    }else{
                        authenticated=true
                        phase("SDK 인증 성공")
                        try{
                            key.text.clear()
                            // No synthetic foreground/resume calls during first authentication.
                            // The actual activity lifecycle handles transitions after the map is opened.
                            showAuthenticated()
                        }catch(e:Exception){failure("인증 후 화면 전환",e)}
                        catch(e:LinkageError){failure("인증 후 화면 전환",e)}
                    }
                }
            }
        }catch(e:Exception){
            busy=false;authButton.isEnabled=true;failure("SDK 초기화 실패",e)
        }catch(e:LinkageError){
            busy=false;authButton.isEnabled=true;failure("SDK 로딩 실패",e)
        }
    }
    private fun showAuthenticated(){
        layout()
        phase("SDK 인증 완료 · 지도 열기 대기")
        status.text="카카오 SDK 인증 성공"
        add(txt("인증과 지도 표시를 분리했습니다. 정차한 상태에서 실제 지도를 여세요.",14f,muted))
        add(btn("실제 지도 열기",true){sdkAction("지도 화면 전환"){showMap()}})
        add(btn("뒤로"){closeMap()})
    }
    private fun closeMap(){
        if(officialSession!=null)endOfficialGuide("안내 종료",false)
        if(guide!=null)stopGuide("시험 안내 종료")
        KakaoDiagnostics.clear(this)
        finish()
    }
    private fun showMap(){
        layout()
        ready=false;busy=false;followRequested=true
        status.text="v0.4.1 · 카카오 지도 로딩 중"
        directionText=txt("목적지를 검색하세요",20f,fg,true).apply{background=background(panel)}
        add(directionText!!)
        val frame=FrameLayout(this)
        root.addView(frame,LinearLayout.LayoutParams(-1,0,1f).apply{bottomMargin=dp(8)})
        val controls=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        fun control(label:String,action:()->Unit){
            controls.addView(btn(label,false,action),LinearLayout.LayoutParams(0,dp(48),1f).apply{marginEnd=dp(4)})
        }
        control("내 위치"){
            if(!ready){status.text="지도 엔진 연결 대기 중";return@control}
            followRequested=true
            updateGuideButton()
            if(usableFix()!=null)centerOnFix() else startGps()
        }
        control("주소 검색"){if(guide!=null)status.text="안내를 종료하고 검색하세요" else searchDialog()}
        control("중심 경로"){if(guide!=null)status.text="안내를 종료하고 검색하세요" else planCenter()}
        add(controls)
        gpsStatus=txt("GPS: 대기 중",13f,muted)
        add(gpsStatus!!)
        journeyText=txt("경로 미선택",14f,fg,true)
        add(journeyText!!)
        val guideControls=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        guideButton=btn("공식 안내 시작",true){requestGuide()}
        voiceButton=btn("음성 켜짐"){voice=!voice;sdkAction("음성 설정"){guide?.useDirSound=voice};updateGuideButton()}
        guideControls.addView(guideButton,LinearLayout.LayoutParams(0,dp(52),1.6f).apply{marginEnd=dp(4)})
        guideControls.addView(voiceButton,LinearLayout.LayoutParams(0,dp(52),1f))
        add(guideControls)
        val audioRow=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        voiceStatus=txt("SDK 음성 대기",12f,muted)
        audioRow.addView(voiceStatus,LinearLayout.LayoutParams(0,-2,1f))
        audioRow.addView(btn("음성 테스트"){testDeviceVoice()},LinearLayout.LayoutParams(dp(100),dp(48)))
        skinButton=btn("스킨 설정"){skinSettings()}
        audioRow.addView(skinButton,LinearLayout.LayoutParams(dp(128),dp(48)).apply{marginStart=dp(4)})
        updateSkinButton()
        add(audioRow)
        add(txt("시험용 · 단속 지점 정보만 표시 · 표지판 우선 · 정차 테스트",12f,muted))
        updateGuideButton()
        handler.removeCallbacks(tick);handler.post(tick)
        try{
            phase("지도 뷰 생성")
            val view=layoutInflater.inflate(R.layout.kakao_map,frame,false) as KNMapView
            map=view
            frame.addView(view,FrameLayout.LayoutParams(-1,-1))
            val center=txt("+",28f,mint,true).apply{gravity=Gravity.CENTER;setShadowLayer(3f,0f,0f,bg)}
            frame.addView(center,FrameLayout.LayoutParams(dp(50),dp(50),Gravity.CENTER))
            centerMarker=center
            speedText=txt("— km/h",23f,fg,true).apply{background=background(bg)}
            frame.addView(speedText,FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM or Gravity.START).apply{leftMargin=dp(10);bottomMargin=dp(10)})
            safetyText=txt("",15f,fg,true).apply{
                visibility=View.GONE
                background=GradientDrawable().apply{setColor(bg);cornerRadius=dp(10).toFloat();setStroke(dp(2),Color.rgb(225,89,86))}
            }
            frame.addView(safetyText,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.END).apply{rightMargin=dp(10);topMargin=dp(10)})
            view.setOnTouchListener { _,event ->
                if(event.actionMasked==MotionEvent.ACTION_DOWN){followRequested=false;updateGuideButton()}
                false
            }
            updateGuideButton()
            // Use the immediate binding order that reached the map in v0.2.0.
            bindMap(view)
        }catch(e:Exception){failure("지도 뷰 생성 실패",e)}
        catch(e:LinkageError){failure("지도 뷰 로딩 실패",e)}
    }
    private fun bindMap(view:KNMapView){
        if(isFinishing||isDestroyed||map!==view)return
        try{
            phase("지도 엔진 연결 요청")
            KNSDK.bindingMapView(view,KNMapTheme.driveDay()){error->
                runOnUiThread{
                    if(isFinishing||isDestroyed||map!==view)return@runOnUiThread
                    if(error==null){
                        ready=true
                        phase("지도 엔진 연결 성공")
                        status.text="실제 지도 · 목적지를 검색하세요"
                        // Let the renderer settle before sending any camera/GPS commands.
                        view.postDelayed({
                            if(isFinishing||isDestroyed||map!==view||!ready)return@postDelayed
                            showTestPoint()
                            if(foreground)startGps()
                        },500L)
                    }else{
                        phase("지도 초기화 실패 (${error.code})")
                        status.text="지도 초기화 실패 (${error.code})"
                    }
                }
            }
        }catch(e:Exception){failure("지도 바인딩 실패",e)}
        catch(e:LinkageError){failure("지도 엔진 로딩 실패",e)}
        view.postDelayed({
            if(!ready&&!isFinishing&&!isDestroyed&&map===view&&status.text=="v0.4.1 · 카카오 지도 로딩 중"){
                status.text="지도 연결 지연 · 앱을 다시 실행하세요"
            }
        },15000L)
    }
    private fun moveTo(point:FloatPoint):Boolean{
        val view=map?:return false
        return try{
            phase("지도 카메라 이동 요청")
            val camera=KNMapCameraUpdate.targetTo(point).zoomTo(4f).tiltTo(0f)
            // Do not synchronize with the SDK's own user location before its fix is ready.
            // Explicit third parameter avoids the SDK's absent Kotlin default-argument bridge.
            view.moveCamera(camera,false,false)
            phase("지도 카메라 명령 전달 완료")
            true
        }catch(e:Exception){
            failure("지도 이동 실패",e)
            false
        }catch(e:LinkageError){failure("지도 이동 실패",e);false}
    }
    private fun showTestPoint(){
        if(moveTo(FloatPoint(321408f,532832f)))status.text="지도 연결 완료 · 기본 테스트 위치 표시 요청"
    }
    @SuppressLint("MissingPermission")
    private fun startGps(){
        if(!ready)return
        if(!hasPermission()){
            gpsStatus?.text="GPS: 정확한 위치 권한을 확인하세요";return
        }
        if(!foreground||isFinishing||isDestroyed)return
        try{
            phase("GPS 수신 시작")
            manager.removeUpdates(this)
            val providers=listOf(LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER).filter{
                manager.allProviders.contains(it)&&manager.isProviderEnabled(it)
            }
            if(providers.isEmpty()){
                gpsStatus?.text="GPS: 위치 서비스 꺼짐 · 휴대전화 위치를 켜세요";return
            }
            gpsStatus?.text="GPS: 수신 중 (${providers.joinToString()})"
            providers.forEach { provider ->
                manager.requestLocationUpdates(provider,1000L,0f,this,Looper.getMainLooper())
                manager.getLastKnownLocation(provider)?.let{onLocationChanged(it)}
            }
            if(followRequested&&usableFix()!=null)centerOnFix()
        }catch(e:Exception){gpsStatus?.text="GPS 오류: ${e.javaClass.simpleName}"}
    }
    private fun fresh(location:Location):Boolean{
        val age=SystemClock.elapsedRealtimeNanos()-location.elapsedRealtimeNanos
        return age in 0L..30_000_000_000L
    }
    private fun usableFix():Location?=fix?.takeIf{fresh(it)&&it.hasAccuracy()&&it.accuracy<=100f}
    private fun centerOnFix(){
        val f=usableFix()?:return
        try{
            val p=KNSDK.convertWGS84ToKATEC(f.longitude,f.latitude)
            val point=FloatPoint(p.x.toFloat(),p.y.toFloat())
            if(guide==null||!guideFresh()) {
                showPosition(point,if(f.hasBearing()&&f.hasSpeed()&&f.speed>1f) f.bearing else null)
            }
        }catch(e:Exception){failure("현재 위치 표시 실패",e)}
        catch(e:LinkageError){failure("현재 위치 표시 실패",e)}
    }
    override fun onLocationChanged(location:Location){
        if(!fresh(location)||!location.hasAccuracy())return
        if(location.provider==LocationManager.GPS_PROVIDER&&location.accuracy<=50f)latestGps=location
        refreshTelemetry()
        val previous=usableFix()
        if(previous==null||location.accuracy<=previous.accuracy||location.provider==previous.provider)fix=location
        val selected=usableFix()
        gpsStatus?.text=if(selected!=null)"GPS: 수신 완료 · 오차 약 ${selected.accuracy.roundToInt()}m" else "GPS: 정확도 개선 대기 · 약 ${location.accuracy.roundToInt()}m"
        if(ready&&followRequested&&selected!=null&&guide==null)centerOnFix()
    }
    override fun onProviderDisabled(provider:String){if(fix?.provider==provider)fix=null;gpsStatus?.text="GPS: 위치 제공자 변경 · $provider"}
    override fun onProviderEnabled(provider:String){if(ready)startGps()}
    @Deprecated("Deprecated in Android")
    override fun onStatusChanged(provider:String?,status:Int,extras:Bundle?)=Unit
    private fun planCenter(){
        followRequested=false;updateGuideButton()
        if(!ready){status.text="지도 준비 중입니다";return}
        val p=map?.getMapToCenter()?:return
        plan("지도 중심",p.x.roundToInt(),p.y.roundToInt())
    }
    private fun searchDialog(){
        if(!ready||busy){status.text="지도가 준비될 때까지 기다려 주세요";return}
        val field=EditText(this).apply{hint="도로명 주소 또는 장소";setSingleLine(true)}
        AlertDialog.Builder(this).setTitle("목적지 검색").setView(field)
            .setNegativeButton("취소",null).setPositiveButton("검색"){_,_->
                val query=field.text.toString().trim()
                if(query.isBlank())return@setPositiveButton
                busy=true;status.text="주소 검색 중…"
                Thread {
                    @Suppress("DEPRECATION")
                    val results:List<Address> = try{Geocoder(this,Locale.KOREA).getFromLocationName(query,5)?:emptyList()}catch(e:Exception){emptyList()}
                    runOnUiThread {
                        busy=false
                        if(isFinishing||isDestroyed)return@runOnUiThread
                        val matches=results.filter{it.hasLatitude()&&it.hasLongitude()}
                        if(matches.isEmpty()){
                            status.text="검색 결과 없음 · 지도 중심 경로를 이용하세요"
                        }else{
                            val labels=matches.map{it.getAddressLine(0)?:it.featureName?:query}.toTypedArray()
                            AlertDialog.Builder(this).setTitle("목적지를 선택하세요").setItems(labels){_,i->
                                val a=matches[i]
                                val p=KNSDK.convertWGS84ToKATEC(a.longitude,a.latitude)
                                followRequested=false;updateGuideButton()
                                if(moveTo(FloatPoint(p.x.toFloat(),p.y.toFloat()))){
                                    if(usableFix()!=null) plan(labels[i],p.x.roundToInt(),p.y.roundToInt())
                                    else status.text="목적지 지도 이동 · GPS 수신 후 중심 경로를 누르세요"
                                }
                            }.setNegativeButton("취소",null).show()
                        }
                    }
                }.start()
            }.show()
    }
    private fun plan(name:String,x:Int,y:Int){
        if(!ready||busy)return
        val f=usableFix()
        if(f==null){status.text="정확한 GPS 수신을 기다려 주세요";return}
        clearRoute();clearSafety();plannedTrip=null;busy=true;updateGuideButton();directionText?.text="경로 검색 중";journeyText?.text="경로 미선택";status.text="카카오 추천 경로 탐색 중…"
        val pos=KNSDK.convertWGS84ToKATEC(f.longitude,f.latitude)
        val start=KNPOI("현재 위치",pos.x.roundToInt(),pos.y.roundToInt())
        val goal=KNPOI(name,x,y)
        try{
            KNSDK.makeTripWithStart(start,goal,null){error,trip->
                if(error!=null||trip==null){
                    runOnUiThread{busy=false;directionText?.text="경로 요청 실패";status.text="경로 요청 실패";updateGuideButton()}
                }else{
                    trip.routeWithPriority(KNRoutePriority.KNRoutePriority_Recommand,0){routeError,routes->
                        runOnUiThread{
                            busy=false
                            if(isFinishing||isDestroyed)return@runOnUiThread
                            val route=routes?.firstOrNull()
                            if(routeError!=null||route==null){
                                status.text="경로를 찾지 못했습니다"
                            }else{
                                displayRoute(route,true)
                                if(displayedRoute===route) {
                                    plannedTrip=trip;destinationName=name
                                    directionText?.text="경로 선택 완료"
                                    journeyText?.text=String.format(Locale.KOREA,"%s · %.1f km · 약 %d분",name,route.totalDist/1000f,(route.totalTime+59)/60)
                                    status.text="경로 미리보기 · 안내 시작 전"
                                }
                            }
                            updateGuideButton()
                        }
                    }
                }
            }
        }catch(e:Exception){busy=false;status.text="경로 요청 실패";updateGuideButton()}catch(e:LinkageError){busy=false;failure("경로 요청 오류",e);updateGuideButton()}
    }
    override fun onStart(){
        super.onStart();foreground=true
        if(map!=null){handler.removeCallbacks(tick);handler.post(tick)}
        if(authenticated&&map!=null){
            sdkAction("지도 포그라운드 복귀"){KNSDK.handleWillEnterForeground()}
            if(ready)startGps()
        }
    }
    override fun onResume(){
        super.onResume()
        if(authenticated&&map!=null)sdkAction("지도 화면 재개"){KNSDK.handleDidBecomeActive()}
    }
    override fun onPause(){
        if(authenticated&&map!=null&&!isFinishing)sdkAction("지도 화면 일시 정지"){KNSDK.handleWillResignActive()}
        else if(authenticated&&map!=null)try{KNSDK.handleWillResignActive()}catch(_:Exception){}catch(_:LinkageError){}
        super.onPause()
    }
    override fun onStop(){
        foreground=false
        handler.removeCallbacks(tick)
        tts?.stop();ttsTesting=false
        if(officialSession!=null){endOfficialGuide("화면 이탈로 안내 종료",false);finish()}
        if(guide!=null)stopGuide("화면 이탈로 안내 종료 · 경로 다시 검색")
        manager.removeUpdates(this);fix=null;latestGps=null
        gpsStatus?.text="GPS: 일시 중지"
        if(authenticated&&map!=null&&!isFinishing)sdkAction("지도 백그라운드 전환"){KNSDK.handleDidEnterBackground()}
        else if(authenticated&&map!=null)try{KNSDK.handleDidEnterBackground()}catch(_:Exception){}catch(_:LinkageError){}
        super.onStop()
    }
    override fun onDestroy(){
        if(officialSession!=null)endOfficialGuide("안내 종료",false)
        tts?.shutdown();tts=null;ttsReady=false;ttsTesting=false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
