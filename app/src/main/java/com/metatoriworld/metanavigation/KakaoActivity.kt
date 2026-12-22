package com.metatoriworld.metanavigation

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.OnBackPressedCallback
import android.content.Intent
import android.content.res.Configuration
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
import android.location.GnssStatus
import com.kakaomobility.knsdk.common.gps.KNGPSManager
import com.kakaomobility.knsdk.common.gps.KNGPSData
import com.kakaomobility.knsdk.common.gps.KNGPSReceiver
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.Handler
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.MotionEvent
import android.view.ViewConfiguration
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
import com.kakaomobility.knsdk.guidance.knguidance.KNDriveGuidance
import com.kakaomobility.knsdk.guidance.knguidance.KNGuideState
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
import com.kakaomobility.knsdk.KNRouteAvoidOption
import com.kakaomobility.knsdk.KNSafetyZoneType
import com.kakaomobility.knsdk.guidance.knguidance.safetyguide.objects.KNSafety_Caution
import com.kakaomobility.knsdk.map.knmaprenderer.objects.KNMapCoordinateRegion
import android.graphics.RectF
import com.kakaomobility.knsdk.common.objects.KNPOI
import com.kakaomobility.knsdk.common.util.FloatPoint
import com.kakaomobility.knsdk.map.knmaprenderer.objects.KNMapCameraUpdate
import com.kakaomobility.knsdk.map.knmapview.KNMapView
import com.kakaomobility.knsdk.map.knmapview.idl.KNMapRouteProperties
import com.kakaomobility.knsdk.map.uicustomsupport.renewal.theme.base.KNMapRouteTheme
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
    private var selectedSkin=MetaSkin.ALL.first()
    private var selectedLayout=MetaLayout.MAP
    private var selectedPanel=MetaPanel.ROUNDED
    private var speedAtRight=false
    private var journeyAtTop=false
    private var screenHeader:LinearLayout?=null
    private var mapWorkspace:LinearLayout?=null
    private var mapFrame:FrameLayout?=null
    private var guidanceStack:LinearLayout?=null
    private var controlsStack:LinearLayout?=null
    private var sideScroll:ScrollView?=null
    private var sideStack:LinearLayout?=null
    private var sideHost:LinearLayout?=null
    private var splitScreen:Boolean?=null
    private var diagnosticsButton:Button?=null
    private var searchControls:LinearLayout?=null
    private var actionControls:LinearLayout?=null
    private var recenterButton:Button?=null
    private val compactButtons=mutableListOf<Button>()
    private val mainGuideButtons=mutableListOf<Button>()
    private val bg get()=selectedSkin.shell
    private val fg get()=selectedSkin.foreground
    private val muted get()=selectedSkin.muted
    private val panel get()=selectedSkin.panel
    private val mint get()=selectedSkin.accent
    private val themedViews=mutableListOf<()->Unit>()
    private val setupOnly=mutableListOf<View>()
    private var nextDirectionText:TextView?=null
    private var laneRow:LinearLayout?=null
    private var junctionImage:ImageView?=null
    private var routeExtras:KNGuide_Route?=null
    private var laneSignature=""
    private var headingUp=true
    private var lastTrustedHeading:Float?=null
    private var drivingOverlay=false
    private var driveInfoRow:LinearLayout?=null
    private var drivePoint:FloatPoint?=null
    private var driveAngle=0f
    private var driveTarget:FloatPoint?=null
    private var driveFrom:FloatPoint?=null
    private var driveFromAngle=0f
    private var driveTargetAngle=0f
    private var driveStart=0L
    private var driveDuration=0L
    private var lastDisplayFix=0L
    private val driveFrame=object:Runnable{
        override fun run(){
            if(guide==null||!foreground||!guideFresh())return
            val from=driveFrom?:return
            val target=driveTarget?:return
            val t=DriveMotion.progress(SystemClock.elapsedRealtime()-driveStart,driveDuration)
            val point=FloatPoint(DriveMotion.mix(from.x.toFloat(),target.x.toFloat(),t),
                DriveMotion.mix(from.y.toFloat(),target.y.toFloat(),t))
            val angle=DriveMotion.mixHeading(driveFromAngle,driveTargetAngle,t)
            if(renderDrivePoint(point,angle)&&t<1f)handler.postDelayed(this,32L)
        }
    }
    private var vehicleBitmap:Bitmap?=null
    private var vehicleIconDirty=true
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
    private var resumed = false
    private var sdkForeground = false
    private var sdkActive = false
    private var sdkLocationCount = 0
    private var sdkRouteCount = 0
    private var sdkLastLocationCallback = 0L
    private var sdkLocationStage = "SDK 위치 콜백 대기"
    private var sdkFixFlags = "원본/매칭/경로 대기"
    private var initialTripPreview = ""
    private var guideStartedAt = 0L
    private var sdkGpsManager: KNGPSManager?=null
    private var sdkGpsCount=0
    private var sdkGpsStage="SDK GPS 연결 전"
    private var sdkRawPoint:FloatPoint?=null
    private var sdkRawAt=0L
    private var satellitesSeen=0
    private var satellitesUsed=0
    private var gnssListening=false
    private var mockDetected=false
    private var satelliteFix:Location?=null
    private var networkFix:Location?=null
    private val sdkGpsReceiver=object:KNGPSReceiver{
        override fun didReceiveGpsData(gpsData:KNGPSData){
            val timestamp=SystemClock.elapsedRealtime()
            val valid=gpsData.valid
            val trusted=gpsData.posTrust
            val p=gpsData.pos
            val age=System.currentTimeMillis()-gpsData.timestamp.timeInMillis
            val point=if(GuidanceHealth.usablePosition(valid,trusted,p.x.toDouble(),p.y.toDouble(),age))
                FloatPoint(p.x.toFloat(),p.y.toFloat()) else null
            runOnUiThread{
                if(!foreground||sdkGpsManager==null)return@runOnUiThread
                sdkGpsCount++
                sdkGpsStage=when{
                    !valid -> "무효"
                    !trusted -> "미신뢰"
                    age !in -5000L..10000L -> "오래된 위치"
                    point==null -> "좌표 무효"
                    else -> "정상"
                }
                sdkRawPoint=point?.takeIf{sdkGpsStage=="정상"}
                sdkRawAt=timestamp
            }
        }
    }
    private val gnssCallback=object:GnssStatus.Callback(){
        override fun onSatelliteStatusChanged(status:GnssStatus){
            satellitesSeen=status.satelliteCount
            satellitesUsed=(0 until status.satelliteCount).count{status.usedInFix(it)}
        }
        override fun onStopped(){satellitesSeen=0;satellitesUsed=0}
    }
    private var gpsStatus: TextView? = null
    private var followRequested = true
    private var safetyMode=false
    private var homeMenuButton:Button?=null
    private var homeSearchButton:Button?=null
    private var testFooter:TextView?=null
    private var plannedTrip: KNTrip? = null
    private data class Destination(val name:String,val x:Int,val y:Int)
    private data class RouteChoice(val trip:KNTrip,val route:KNRoute,val priority:KNRoutePriority,val avoid:Int)
    private val navPrefs by lazy{getSharedPreferences("navigation_options",MODE_PRIVATE)}
    private val priorities=listOf(
        KNRoutePriority.KNRoutePriority_Recommand to "추천 경로",
        KNRoutePriority.KNRoutePriority_Time to "시간 우선",
        KNRoutePriority.KNRoutePriority_Distance to "거리 우선",
        KNRoutePriority.KNRoutePriority_HighWay to "고속도로 우선",
        KNRoutePriority.KNRoutePriority_WideWay to "큰길 우선"
    )
    private fun priorityLabel(p:KNRoutePriority)=priorities.firstOrNull{it.first==p}?.second?:"경로"
    private val preferredPriority get()=priorities.firstOrNull{it.first.name==navPrefs.getString("priority",null)}?.first?:priorities.first().first
    private val avoidOptions get()=if(navPrefs.getBoolean("avoid_toll",false))KNRouteAvoidOption.KNRouteAvoidOption_Fare.value.toInt() else 0
    private var selectedPriority=KNRoutePriority.KNRoutePriority_Recommand
    private var selectedAvoid=0
    private var currentDestination:Destination?=null
    private var routeRequestId=0L
    private var routeRequestRunning=false
    private var noticeText:TextView?=null
    private val trafficColors get()=navPrefs.getBoolean("traffic_colors",true)
    private var destinationName = ""
    private var guide: KNGuidance? = null
    private val health = GuidanceHealth()
    private val guidanceReady get() = health.hasStarted()
    private val rerouting get() = health.blockedByRoute(SystemClock.elapsedRealtime())
    private var voice = true
    private var sdkSpeedKph:Int?=null
    private var hadLiveFix=false
    private var routeFailureMessage:String?=null
    private var retryButton:Button?=null
    private val guideState get()=health.state(SystemClock.elapsedRealtime())
    private var nextTurn: KNDirection? = null
    private var speedText: TextView? = null
    private var directionText: TextView? = null
    private var journeyText: TextView? = null
    private var guideButton: Button? = null
    private var voiceButton: Button? = null
    private var centerMarker: View? = null
    private var latestGps: Location? = null
    private var skinButton: Button? = null
    private val skinPrefs by lazy { getSharedPreferences("meta_skin",MODE_PRIVATE) }
    private val iconFile by lazy { File(filesDir,"vehicle_skin.png") }
    private fun currentSkin():MetaSkin {
        val base=MetaSkin.ALL.firstOrNull{it.id==skinPrefs.getString("skin","mint_day")}?:MetaSkin.ALL.first()
        return if(skinPrefs.contains("route_color"))base.copy(color=skinPrefs.getInt("route_color",base.color)) else base
    }
    private fun updateSkinButton(){skinButton?.text="스킨 · "+selectedSkin.name}
    // Pixel dimensions sent to the SDK, independently of the imported PNG resolution.
    private val vehicleSizes=listOf(112,168,224,280,336)
    private val vehicleSize get()=skinPrefs.getInt("vehicle_size_px",224).let{if(it in vehicleSizes)it else 224}
    private fun vehicleSizeLabel(px:Int=vehicleSize)="${px*100/112}%"
    // Remove empty transparent canvas so the visible vehicle actually fills the chosen size.
    private fun trimVehicle(source:Bitmap):Bitmap?{
        var left=source.width
        var top=source.height
        var right=-1
        var bottom=-1
        val row=IntArray(source.width)
        for(y in 0 until source.height){
            source.getPixels(row,0,source.width,0,y,source.width,1)
            for(x in row.indices){
                if((row[x] ushr 24)>8){
                    left=minOf(left,x);right=maxOf(right,x)
                    top=minOf(top,y);bottom=maxOf(bottom,y)
                }
            }
        }
        if(right<left||bottom<top)return null
        // Preserve a small border for soft alpha edges.
        left=(left-2).coerceAtLeast(0);top=(top-2).coerceAtLeast(0)
        right=(right+2).coerceAtMost(source.width-1);bottom=(bottom+2).coerceAtMost(source.height-1)
        return Bitmap.createBitmap(source,left,top,right-left+1,bottom-top+1)
    }
    private fun scaleVehicle(source:Bitmap,maxPixels:Int):Bitmap {
        val scale=maxPixels.toFloat()/maxOf(source.width,source.height)
        return Bitmap.createScaledBitmap(source,(source.width*scale).roundToInt().coerceAtLeast(1),
            (source.height*scale).roundToInt().coerceAtLeast(1),true)
    }
    private fun loadVehicleIcon(){
        // Old versions stored only a small bitmap; these can be enlarged too.
        // Import the original again for sharp rendering at a larger size.
        val source=if(iconFile.isFile)BitmapFactory.decodeFile(iconFile.absolutePath) else null
        val trimmed=source?.let{trimVehicle(it)}
        val rendered=trimmed?.let{scaleVehicle(it,vehicleSize)}
        if(trimmed!=null&&trimmed!==source&&trimmed!==rendered)trimmed.recycle()
        if(source!=null&&source!==rendered)source.recycle()
        // The SDK may still hold the previously applied bitmap; don't recycle it here.
        vehicleBitmap=rendered
        vehicleIconDirty=true
    }
    private fun vehicleSizeDialog(){
        if(!iconFile.isFile){
            Toast.makeText(this,"먼저 내 차량 PNG를 적용하세요",Toast.LENGTH_SHORT).show();return
        }
        AlertDialog.Builder(this).setTitle("차량 아이콘 크기")
            .setSingleChoiceItems(vehicleSizes.map{vehicleSizeLabel(it)}.toTypedArray(),
                vehicleSizes.indexOf(vehicleSize)){dialog,index->
                skinPrefs.edit().putInt("vehicle_size_px",vehicleSizes[index]).apply()
                loadVehicleIcon()
                val applied=applyVehicleIcon()
                dialog.dismiss()
                Toast.makeText(this,if(applied)"차량 크기 ${vehicleSizeLabel()} 적용" else "차량 크기 저장 · 지도 준비 후 적용",Toast.LENGTH_SHORT).show()
            }.setNegativeButton("취소",null).show()
    }
    private fun applyVehicleIcon():Boolean{
        if(!ready)return false
        if(!vehicleIconDirty)return true
        val location=map?.userLocation?:return false
        return try{
            location.icon=vehicleBitmap
            vehicleIconDirty=false
            true
        }catch(e:Exception){failure("차량 아이콘 적용 실패",e);false}
        catch(e:LinkageError){failure("차량 아이콘 적용 실패",e);false}
    }
    private fun mapTheme()=if(selectedSkin.night)KNMapTheme.driveNight() else KNMapTheme.driveDay()
    private fun applyMapSkin():Boolean{
        val view=map?:return false
        if(!ready)return false
        return try{
            view.mapTheme=mapTheme()
            val theme=if(trafficColors){
                if(selectedSkin.night)KNMapRouteTheme.trafficNight() else KNMapRouteTheme.trafficDay()
            }else{
                (if(selectedSkin.night)KNMapRouteTheme.driveNight() else KNMapRouteTheme.driveDay()).apply{
                    // Fixed color mode is explicit; never replace SDK road-closure colors.
                    lineColors.apply{
                        normal=selectedSkin.color;unknown=selectedSkin.color
                        trafficJamModerate=selectedSkin.color;trafficJamHeavy=selectedSkin.color;trafficJamVeryHeavy=selectedSkin.color
                    }
                }
            }
            val properties=view.routeProperties?:KNMapRouteProperties()
            properties.theme=theme
            properties.isVisibleFullRoute=false
            view.routeProperties=properties
            vehicleIconDirty=true;applyVehicleIcon()
            true
        }catch(e:Exception){failure("지도 스킨 적용 실패",e);false}
        catch(e:LinkageError){failure("지도 스킨 적용 실패",e);false}
    }
    private fun refreshSkin():Boolean{
        selectedSkin=currentSkin()
        if(::root.isInitialized){
            root.setBackgroundColor(bg)
            themedViews.forEach{it()}
            window.statusBarColor=bg;window.navigationBarColor=bg
            updateSystemBars()
        }
        laneSignature=""
        applyDisplaySettings()
        updateSkinButton()
        val applied=applyMapSkin()
        if(!applied&&ready)Toast.makeText(this,"화면 테마 변경 · 지도 스킨 적용 실패. 화면 상태를 확인하세요.",Toast.LENGTH_LONG).show()
        return applied
    }
    @Suppress("DEPRECATION")
    private fun updateSystemBars(){
        window.decorView.systemUiVisibility=if(selectedSkin.night)0 else
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }
    private fun skinSettings(){
        if(guide!=null){Toast.makeText(this,"안내 종료 후 스킨을 변경하세요",Toast.LENGTH_SHORT).show();return}
        val customColor=if(trafficColors)"교통정보" else String.format(Locale.US,"#%06X",selectedSkin.color and 0xFFFFFF)
        val options=arrayOf("테마: "+selectedSkin.name,"경로 색상: "+customColor,
            "내 차량 PNG 적용","차량 아이콘 크기: "+vehicleSizeLabel(),
            if(iconFile.isFile)"내 차량 아이콘 미리보기 / 복원" else "기본 차량 아이콘",
            if(headingUp)"지도 방향: 진행 방향" else "지도 방향: 북쪽 고정",
            "화면 구성 · "+selectedLayout.label,"안내판 스타일 · "+selectedPanel.label,
            if(speedAtRight)"속도계 위치: 오른쪽" else "속도계 위치: 왼쪽",
            if(journeyAtTop)"도착 정보 위치: 상단" else "도착 정보 위치: 하단")
        AlertDialog.Builder(this).setTitle("META NAV v0.8.2 스킨").setItems(options){_,index->
            when(index){
                0->{
                    val values=MetaSkin.ALL
                    val selected=values.indexOfFirst{it.id==selectedSkin.id}.coerceAtLeast(0)
                    AlertDialog.Builder(this).setTitle("스킨 선택").setSingleChoiceItems(values.map{it.name}.toTypedArray(),selected){dialog,i->
                        skinPrefs.edit().putString("skin",values[i].id).remove("route_color").apply()
                        val applied=refreshSkin();dialog.dismiss()
                        if(applied)Toast.makeText(this,"화면·지도 스킨 적용",Toast.LENGTH_SHORT).show()
                        else if(!ready)Toast.makeText(this,"지도 준비 후 스킨 적용",Toast.LENGTH_SHORT).show()
                    }.setNegativeButton("취소",null).show()
                }
                1->routeColorDialog()
                2->{
                    val intent=Intent(Intent.ACTION_OPEN_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="image/png"}
                    try{startActivityForResult(intent,410)}catch(_:Exception){Toast.makeText(this,"이미지 선택기를 열 수 없습니다",Toast.LENGTH_SHORT).show()}
                }
                3->vehicleSizeDialog()
                4->{
                    val image=ImageView(this).apply{
                        adjustViewBounds=true;scaleType=ImageView.ScaleType.FIT_CENTER
                        setImageBitmap(vehicleBitmap);setBackgroundColor(panel)
                        minimumHeight=dp(100);setPadding(dp(16),dp(16),dp(16),dp(16))
                    }
                    val builder=AlertDialog.Builder(this).setTitle("차량 아이콘").setMessage(if(vehicleBitmap!=null)"현재 저장된 PNG" else "SDK 기본 위치 아이콘 사용 중")
                    if(vehicleBitmap!=null)builder.setView(image)
                    builder.setPositiveButton("닫기",null).setNeutralButton("기본 복원"){_,_->
                        iconFile.delete();loadVehicleIcon();applyVehicleIcon()
                    }.show()
                }
                5->{
                    headingUp=!headingUp
                    skinPrefs.edit().putBoolean("heading_up",headingUp).apply()
                    lastTrustedHeading=null
                    if(usableFix()!=null)centerOnFix()
                    Toast.makeText(this,if(headingUp)"진행 방향 모드" else "북쪽 고정 모드",Toast.LENGTH_SHORT).show()
                }
                6->selectLayoutDialog()
                7->selectPanelDialog()
                8->{speedAtRight=!speedAtRight;saveDisplaySettings()}
                9->{journeyAtTop=!journeyAtTop;saveDisplaySettings()}
            }
        }.setNegativeButton("닫기",null).show()
    }
    private fun readDisplaySettings(){
        selectedLayout=MetaLayout.values().firstOrNull{it.name==skinPrefs.getString("screen_layout",null)}?:MetaLayout.MAP
        selectedPanel=MetaPanel.values().firstOrNull{it.name==skinPrefs.getString("panel_style",null)}?:MetaPanel.ROUNDED
        speedAtRight=skinPrefs.getBoolean("speed_right",false)
        journeyAtTop=skinPrefs.getBoolean("journey_top",false)
    }
    private fun saveDisplaySettings(){
        skinPrefs.edit().putString("screen_layout",selectedLayout.name)
            .putString("panel_style",selectedPanel.name).putBoolean("speed_right",speedAtRight)
            .putBoolean("journey_top",journeyAtTop).apply()
        applyDisplaySettings()
        updateGuideButton()
    }
    private fun selectLayoutDialog(){
        if(guide!=null)return
        val values=MetaLayout.values()
        AlertDialog.Builder(this).setTitle("화면 구성")
            .setSingleChoiceItems(values.map{it.label+" · "+it.detail}.toTypedArray(),selectedLayout.ordinal){d,i->
                selectedLayout=values[i];saveDisplaySettings();d.dismiss()
            }.setNegativeButton("취소",null).show()
    }
    private fun selectPanelDialog(){
        if(guide!=null)return
        val values=MetaPanel.values()
        AlertDialog.Builder(this).setTitle("안내판 스타일")
            .setSingleChoiceItems(values.map{it.label}.toTypedArray(),selectedPanel.ordinal){d,i->
                selectedPanel=values[i];saveDisplaySettings();d.dismiss()
            }.setNegativeButton("취소",null).show()
    }
    private fun showDiagnostics(){
        refreshVoiceStatus()
        val dialog=AlertDialog.Builder(this).setTitle("지도 · 안내 진단")
            .setMessage(listOf(gpsStatus?.text,voiceStatus?.text,status.text,
                "SDK 화면: ${if(sdkForeground) "전경" else "대기"} / ${if(sdkActive) "활성" else "비활성"}",
                "위치 콜백 ${sdkLocationCount}회 · 경로 콜백 ${sdkRouteCount}회",
                androidGpsSummary(),sdkGpsSummary(),sdkFixFlags,sdkLocationStage).filterNotNull().joinToString("\n"))
            .setNegativeButton("닫기",null)
        if(guide==null){
            dialog.setNeutralButton("GPS 다시 연결"){_,_->restartGps()}
            dialog.setPositiveButton("음성 테스트"){_,_->testDeviceVoice()}
        }
        dialog.show()
    }
    private fun routeColorDialog(){
        val field=EditText(this).apply{
            setSingleLine(true);hint="#RRGGBB"
            setText(String.format(Locale.US,"#%06X",selectedSkin.color and 0xFFFFFF))
            inputType=InputType.TYPE_CLASS_TEXT
        }
        val dialog=AlertDialog.Builder(this).setTitle("경로선 색상").setMessage("고정 표시 색상입니다. 교통 혼잡도를 의미하지 않습니다.")
            .setView(field).setNegativeButton("취소",null)
            .setNeutralButton("교통정보 색상"){_,_->navPrefs.edit().putBoolean("traffic_colors",true).apply();refreshSkin()}
            .setPositiveButton("적용",null).create()
        dialog.setOnShowListener{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener{
                val hex=field.text.toString().trim()
                if(!Regex("#[0-9A-Fa-f]{6}").matches(hex)){field.error="예: #00D6B0";return@setOnClickListener}
                val color=Color.parseColor(hex)
                // Reject very low-contrast route colors for the current map background.
                val mapBackground=if(selectedSkin.night)Color.rgb(26,32,40) else Color.rgb(237,237,237)
                if(androidx.core.graphics.ColorUtils.calculateContrast(color,mapBackground)<3.0){
                    field.error="지도에서 잘 보이는 색상을 선택하세요";return@setOnClickListener
                }
                skinPrefs.edit().putInt("route_color",color).apply()
                navPrefs.edit().putBoolean("traffic_colors",false).apply()
                refreshSkin();dialog.dismiss()
            }
        }
        dialog.show()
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
            while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1024)sample*=2
            val source=contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample;inPreferredConfig=Bitmap.Config.ARGB_8888})}?:error("decode failed")
            var trimmed:Bitmap?=null
            var resized:Bitmap?=null
            val temp=File(filesDir,"vehicle_skin.tmp")
            try{
                val cropped=trimVehicle(source)?:error("empty PNG")
                trimmed=cropped
                // Keep a higher-resolution copy for later resizing; do not save the rendered icon.
                val master=if(maxOf(cropped.width,cropped.height)>512)scaleVehicle(cropped,512) else cropped
                resized=master
                temp.outputStream().use{if(!master.compress(Bitmap.CompressFormat.PNG,100,it))error("write failed")}
                if(!temp.renameTo(iconFile))error("save failed")
            }finally{
                if(resized!=null&&resized!==trimmed&&resized!==source)resized.recycle()
                if(trimmed!=null&&trimmed!==source)trimmed.recycle()
                source.recycle()
                temp.delete()
            }
            loadVehicleIcon()
            val applied=applyVehicleIcon()
            Toast.makeText(this,if(applied)"차량 아이콘 적용" else "차량 PNG 저장 · 위치 아이콘 준비 후 적용",Toast.LENGTH_LONG).show()
        }catch(_:Exception){Toast.makeText(this,"PNG 불러오기 실패",Toast.LENGTH_SHORT).show()}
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
            .filter { it.second >= 0 }.sortedBy { it.second }
        val item=candidates.firstOrNull()
        if(item==null) {
            safetyText?.visibility=View.GONE;safetyText?.setTextColor(fg);return
        }
        val(camera,dist)=item
        // Keep active section warnings and violations visible; only distant ordinary points are deferred.
        val lookAhead=if((sdkSpeedKph?:0)>=80)1000 else 550
        if(dist>lookAhead && camera !is KNSafety_Section && !camera.onViolation){
            safetyText?.visibility=View.GONE;return
        }
        safetyText?.visibility=View.VISIBLE
        val type=if(camera is KNSafety_Section) "구간 단속" else "앞 단속"
        val extra=if(camera is KNSafety_Section && camera.sectionAvrSpeed>0) "\n구간 평균 ${camera.sectionAvrSpeed} km/h" else ""
        safetyText?.text=(if(camera.isVariableSpeedLimit) "$type · 가변 제한 · "+metres(dist)
            else "$type ${camera.speedLimit} km/h · "+metres(dist))+extra
        safetyText?.setTextColor(if(camera.onViolation) selectedSkin.warning else fg)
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
        if(safetyMode&&guideFresh())refreshSafetyMode()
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
            if (guide != null && !guideFresh()) showWaitingGuidance()
            handler.postDelayed(this,1000L)
        }
    }
    private fun guideFresh() = health.fresh(SystemClock.elapsedRealtime())
    private fun showWaitingGuidance(){
        handler.removeCallbacks(driveFrame)
        safetyText?.visibility=View.GONE;safetyText?.setTextColor(fg)
        hideExtraGuidance()
        sdkSpeedKph=null
        val state=guideState
        retryButton?.visibility=if(state==GuidanceHealth.State.RETRY_REQUIRED)View.VISIBLE else View.GONE
        val now=SystemClock.elapsedRealtime()
        val stale=sdkLastLocationCallback>0 && now-sdkLastLocationCallback>5000L
        directionText?.text=when{
            safetyMode&&state==GuidanceHealth.State.STARTING -> "안전운전 준비 중"
            safetyMode -> "안전운전 · GPS 수신 대기"
            state==GuidanceHealth.State.RETRY_REQUIRED -> "경로 재탐색 필요"
            state==GuidanceHealth.State.REROUTING -> "경로 재탐색 중"
            !sdkActive -> "SDK 활성화 대기"
            state==GuidanceHealth.State.STARTING -> "안내 시작 응답 대기"
            sdkLocationCount==0 -> "GPS 위치 수신 대기"
            stale -> "GPS 위치 신호 끊김"
            else -> sdkLocationStage
        }
        journeyText?.text=when{
            safetyMode -> ""
            state==GuidanceHealth.State.RETRY_REQUIRED -> destinationName+" · "+(routeFailureMessage?:"경로 갱신 시간 초과")+"\n정차 후 경로 다시 검색"
            state==GuidanceHealth.State.REROUTING -> destinationName+" · 거리/시간 갱신 대기"
            hadLiveFix -> destinationName+" · 실시간 거리/시간 갱신 대기"
            initialTripPreview.isNotBlank() -> "출발 전 경로 예상 · 실시간 아님\n"+initialTripPreview
            else -> destinationName+" · 남은 거리/시간 대기"
        }
        val elapsed=((now-guideStartedAt).coerceAtLeast(0L))/1000L
        status.text=androidGpsSummary()+"\n"+sdkGpsSummary()+" · 안내 $sdkLocationCount · ${elapsed}s\n"+sdkFixFlags
    }
    private fun resetGuideDiagnostics(){
        sdkLocationCount=0;sdkRouteCount=0;sdkLastLocationCallback=0L
        sdkLocationStage="SDK 위치 콜백 대기";sdkFixFlags="원본/매칭/경로 대기"
        guideStartedAt=SystemClock.elapsedRealtime()
    }
    private fun refreshTelemetry() {
        val f = latestGps?.takeIf { fresh(it) && SystemClock.elapsedRealtimeNanos()-it.elapsedRealtimeNanos <= 5_000_000_000L }
        val kph = sdkSpeedKph?.takeIf{guide!=null&&guideFresh()}
            ?: f?.takeIf { it.hasSpeed() && it.speed.isFinite() && it.speed >= 0f }?.speed?.times(3.6f)?.roundToInt()
        speedText?.text = (kph?.toString() ?: "—") + " km/h"
        gpsStatus?.text=androidGpsSummary()+"\n"+sdkGpsSummary()
    }
    private fun updateGuideButton() {
        retryButton?.visibility=if(guide!=null&&guideState==GuidanceHealth.State.RETRY_REQUIRED)View.VISIBLE else View.GONE
        guideButton?.isEnabled = guide != null || (!busy && ready)
        guideButton?.text = when{
            guide!=null&&safetyMode -> "안전운전 종료"
            guide!=null -> "안내 종료"
            plannedTrip!=null -> "안내 시작"
            else -> "안전운전 시작"
        }
        setupOnly.forEach{it.visibility=if(guide!=null)View.GONE else View.VISIBLE}
        voiceButton?.text = if (voice) "음성 켜짐" else "음성 꺼짐"
        refreshVoiceStatus()
        centerMarker?.visibility = if (followRequested) View.GONE else View.VISIBLE
        if(mapFrame!=null && drivingOverlay!=(guide!=null))applyDisplaySettings()
        else updateMapVisibility()
    }
    private fun turnLabel(direction: KNDirection):String = when(direction.rgCode.value.toInt()) {
        0 -> "↑ 직진"
        1 -> "↰ 좌회전"
        2 -> "↱ 우회전"
        3 -> "↶ 유턴"
        5 -> "↖ 왼쪽 갈림길"
        6 -> "↗ 오른쪽 갈림길"
        7 -> "고속도로 진출"
        8 -> "↖ 왼쪽 진출"
        9 -> "↗ 오른쪽 진출"
        10 -> "고속도로 진입"
        11 -> "↖ 왼쪽 진입"
        12 -> "↗ 오른쪽 진입"
        14 -> "고가도로"
        15 -> "지하차도"
        16 -> "고가도로 옆길"
        17 -> "지하차도 옆길"
        in 18..29 -> "${direction.rgCode.value.toInt()-17}시 방향"
        in 30..41 -> "회전 교차로 · ${direction.rgCode.value.toInt()-29}시 방향"
        42 -> "도시고속도로 진출"
        43 -> "↖ 왼쪽 도시고속도로 진출"
        44 -> "↗ 오른쪽 도시고속도로 진출"
        45 -> "도시고속도로 진입"
        46 -> "↖ 왼쪽 도시고속도로 진입"
        47 -> "↗ 오른쪽 도시고속도로 진입"
        48 -> "↖ 왼쪽 고속도로 분기"
        49 -> "↗ 오른쪽 고속도로 분기"
        61 -> "페리 진입"
        62 -> "페리 진출"
        in 70..81 -> "회전교차로 · ${direction.rgCode.value.toInt()-69}시 방향"
        82 -> "왼쪽 도로 직진"
        83 -> "오른쪽 도로 직진"
        84 -> "요금소"
        85 -> "하이패스 요금소"
        86 -> "분기 후 합류"
        100 -> "출발지"
        101 -> "목적지"
        1000 -> "경유지"
        else -> "다음 안내 확인"
    }
    private fun metres(m:Int):String=if(m<1000) "$m m" else String.format(Locale.KOREA,"%.1f km",m/1000f)
    private fun tripSummary(name:String,remaining:Int,seconds:Int):String{
        val eta=android.text.format.DateFormat.getTimeFormat(this)
            .format(java.util.Date(System.currentTimeMillis()+seconds.toLong()*1000L))
        return name.take(36)+"\n"+metres(remaining)+" · 약 "+((seconds.toLong()+59L)/60L)+"분 · "+eta+" 도착 예정"
    }
    private fun requestGuide() {
        if (guide != null) { stopGuide(if(safetyMode)"안전운전 종료" else "시험 안내 종료"); return }
        if(busy||!ready){status.text="지도 로딩을 먼저 완료하세요";return}
        if(plannedTrip==null){requestSafetyMode();return}
        if (usableFix()==null&&trustedSdkPoint()==null) { status.text="정확한 위치 수신을 기다려 주세요\n"+androidGpsSummary(); restartGps();return }
        AlertDialog.Builder(this).setTitle("META NAV 안내 시작")
            .setMessage("아직 실차 안전 검증이 끝나지 않았습니다. 정차한 상태에서 테스트하고 실제 운전은 검증된 내비게이션을 이용하세요.")
            .setNegativeButton("취소",null).setPositiveButton("안내 시작"){_,_->startGuide()}.show()
    }
    private fun requestSafetyMode(){
        if(!ready||busy||guide!=null||!foreground)return
        AlertDialog.Builder(this).setTitle("안전운전 모드")
            .setMessage("목적지 없이 현재 위치, 속도와 SDK의 안전운전 안내를 표시합니다. 시험 버전이므로 정차 상태에서만 확인하세요.")
            .setNegativeButton("취소",null).setPositiveButton("시작"){_,_->startGuide(true)}.show()
    }
    private fun startGuide(safe:Boolean=false) {
        val trip=if(safe)null else (plannedTrip?:return)
        if(!foreground||guide!=null||!ready||!hasPermission()||(!safe&&usableFix()==null&&trustedSdkPoint()==null))return
        nextTurn=null;sdkSpeedKph=null;routeFailureMessage=null;hadLiveFix=false
        resetGuideDiagnostics()
        val preview=if(safe)null else displayedRoute
        initialTripPreview=if(preview!=null)tripSummary(destinationName,preview.totalDist,preview.totalTime) else ""
        if(!syncSdkLifecycle()||!sdkActive){
            status.text="SDK 화면 활성화 실패 · 앱을 다시 열어 주세요";return
        }
        startSdkGps()
        safetyMode=safe
        if(safe){plannedTrip=null;currentDestination=null;destinationName="";clearRoute()}
        lastTrustedHeading=null;resetDriveMotion();clearExtraGuidance()
        tts?.stop();ttsTesting=false;clearSafety()
        sdkVoiceEvents=0;voicePlaying=false;voiceMessage="SDK 음성 대기"
        directionText?.text=if(safe)"안전운전 준비 중" else "안내 준비 중"
        journeyText?.text=if(initialTripPreview.isNotBlank())"출발 전 경로 예상 · 실시간 아님\n"+initialTripPreview else destinationName+" · 안내 데이터 대기"
        val ok=sdkAction("시험 안내 시작") {
            val g=KNSDK.sharedGuidance() ?: error("SDK guidance unavailable")
            health.begin()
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
            if(safe){
                val drive=g as? KNDriveGuidance ?: error("SDK safe driving unavailable")
                drive.startWithoutTrip()
                if(g.guideState==KNGuideState.KNGuideState_OnSafetyGuide)health.started()
            }else g.startWithTrip(trip!!,selectedPriority,selectedAvoid)
            val startedAt=guideStartedAt
            handler.postDelayed({
                if(guide===g&&guideStartedAt==startedAt&&!guidanceReady){
                    // Keep the selected destination and route options for a manual retry.
                    if(safe&&g.guideState==KNGuideState.KNGuideState_OnSafetyGuide)health.started()
                    else stopGuide(if(safe)"안전운전 시작 응답 지연 · 다시 시작하세요" else "SDK 안내 시작 응답 지연 · 경로를 다시 검색하세요",keepDestination=!safe)
                }
            },20000L)
        }
        if (!ok) stopGuide(if(safe)"안전운전 시작 실패 · 다시 시작하세요" else "시험 안내 시작 실패 · 다시 경로를 검색하세요",keepDestination=!safe)
        updateGuideButton()
    }
    private fun stopGuide(message:String, stopSdk:Boolean=true, keepDestination:Boolean=false) {
        val g=guide
        guide=null;safetyMode=false;health.end();nextTurn=null;sdkSpeedKph=null;routeFailureMessage=null
        lastTrustedHeading=null;resetDriveMotion();clearExtraGuidance()
        if(g!=null) {
            try { g.guideStateDelegate=null;g.locationGuideDelegate=null;g.routeGuideDelegate=null;g.safetyGuideDelegate=null;g.voiceGuideDelegate=null } catch(_:Exception){} catch(_:LinkageError){}
            if(stopSdk) try { g.stop() } catch(_:Exception){} catch(_:LinkageError){}
        }
        plannedTrip=null
        if(!keepDestination)currentDestination=null
        clearSafety();clearRoute();voicePlaying=false;voiceMessage="SDK 음성 대기"
        directionText?.text=if(keepDestination&&currentDestination!=null)"경로 다시 검색 가능" else "목적지를 다시 검색하세요"
        journeyText?.text=if(keepDestination)destinationName+" · 경로 미선택" else "경로 미선택"
        status.text=message
        updateGuideButton()
    }
    override fun guidanceGuideStarted(guidance:KNGuidance) {
        if(guide!==guidance)return
        health.started()
        if(!safetyMode)guidance.routesOnGuide?.firstOrNull()?.let{
            displayRoute(it,true)
            initialTripPreview=tripSummary(destinationName,it.totalDist,it.totalTime)
        }
        status.text="시험 안내 중 · 실차 검증 전"
        if(!guideFresh())showWaitingGuidance()
        updateGuideButton()
    }
    override fun guidanceGuideEnded(guidance:KNGuidance) {
        if(guide!==guidance)return
        if(safetyMode){stopGuide("안전운전 종료",false);return}
        val completed=guideFresh()
        val name=destinationName
        stopGuide("SDK 안내 종료",false)
        directionText?.text=if(completed)"목적지 안내 완료" else "SDK 안내 종료"
        journeyText?.text=name+" · 안내 종료"
    }
    override fun guidanceCheckingRouteChange(guidance:KNGuidance) {
        if(guide!==guidance||safetyMode)return
        health.reroute(SystemClock.elapsedRealtime());nextTurn=null;clearSafety();clearExtraGuidance()
        showWaitingGuidance()
    }
    override fun guidanceDidUpdateIndoorRoute(guidance:KNGuidance,route:KNRoute?) = Unit
    override fun guidanceDidUpdateRoutes(guidance:KNGuidance,routes:List<KNRoute>,multiRouteInfo:KNMultiRouteInfo?) {
        if(guide!==guidance||safetyMode)return
        routes.firstOrNull()?.let { route ->
            if(displayedRoute!==route){health.invalidateFix();nextTurn=null;clearSafety();clearExtraGuidance()}
            displayRoute(route,true)
            if(!guideFresh())showWaitingGuidance()
        }
    }
    override fun guidanceOutOfRoute(guidance:KNGuidance) {
        if(guide!==guidance||safetyMode)return
        health.reroute(SystemClock.elapsedRealtime());nextTurn=null;clearSafety();clearExtraGuidance()
        showWaitingGuidance()
    }
    override fun guidanceRouteChanged(guidance:KNGuidance,fromRoute:KNRoute,fromLocation:KNLocation,toRoute:KNRoute,toLocation:KNLocation,changeReason:KNGuideRouteChangeReason) {
        if(guide!==guidance||safetyMode)return
        clearSafety()
        displayRoute(toRoute,true)
        health.resolved();routeFailureMessage=null;nextTurn=null;clearExtraGuidance()
        sdkLocationStage="새 경로 위치 대기";showWaitingGuidance()
    }
    override fun guidanceRouteUnchanged(guidance:KNGuidance) {
        if(guide!==guidance||safetyMode)return
        health.resolved();routeFailureMessage=null;nextTurn=null;clearSafety();clearExtraGuidance()
        sdkLocationStage="기존 경로 위치 대기";showWaitingGuidance()
    }
    override fun guidanceRouteUnchangedWithError(guidance:KNGuidance,error:KNError) {
        if(guide!==guidance||safetyMode)return
        health.routeError();nextTurn=null;clearSafety();clearExtraGuidance()
        routeFailureMessage="경로 갱신 실패 (${error.code})"
        showWaitingGuidance()
    }
    override fun guidanceDidUpdateRouteGuide(guidance:KNGuidance,routeGuide:KNGuide_Route) {
        if(guide!==guidance||safetyMode)return
        sdkRouteCount++
        if(rerouting)return
        nextTurn=routeGuide.curDirection
        routeExtras=routeGuide
    }
    private fun hideExtraGuidance(){
        laneRow?.visibility=View.GONE
        nextDirectionText?.visibility=View.GONE
        noticeText?.visibility=View.GONE
        junctionImage?.visibility=View.GONE
        junctionImage?.setImageDrawable(null)
    }
    private fun clearExtraGuidance(){
        routeExtras=null;laneSignature="";laneRow?.removeAllViews();hideExtraGuidance()
    }
    private fun onRouteAhead(loc:KNLocation,point:KNLocation):Boolean=
        loc.route!=null&&point.route===loc.route&&point.distFromS>=loc.distFromS
    private fun laneArrows(mask:Int):String {
        val arrows=listOf("↶","↰","↖","↑","↗","↱")
        return arrows.filterIndexed{i,_->mask and (1 shl i)!=0}.joinToString(" ").ifEmpty{"—"}
    }
    private fun cautionLabel(safety:KNSafety_Caution):String{
        return when(safety.code.value.toInt()){
            0,16,21,22,23->"사고 다발 구간"
            1->"급커브 주의"
            2->"낙석 주의"
            3,31->"안개 주의"
            4->"추락 위험 주의"
            5->"미끄러운 도로"
            6->"과속방지턱"
            10->"철길 건널목"
            11->"어린이 보호구역"
            12->"도로 폭 좁아짐"
            13->"급경사 내리막"
            14->"야생동물 주의"
            15->"졸음쉼터"
            17->"오르막 구간"
            18->"주의 신호"
            20->"무정차 요금소"
            24,32->"결빙 주의"
            28->if(safety.limit>0)"높이 제한 "+String.format(Locale.KOREA,"%.2f m",safety.limit/100f) else "높이 제한"
            29->if(safety.limit>0)"중량 제한 "+String.format(Locale.KOREA,"%.1f t",safety.limit/10f) else "중량 제한"
            40->"지하차도 침수 주의"
            else->"안전운행 주의"
        }
    }
    private fun showRoadNotices(loc:KNLocation){
        val messages=mutableListOf<String>()
        val extras=routeExtras
        val zone=extras?.safetyZones.orEmpty().filter{
            it.fromLocation.route===loc.route&&it.toLocation.route===loc.route&&
                it.toLocation.distFromS>=loc.distFromS&&it.fromLocation.distFromS-loc.distFromS<=500
        }.minByOrNull{it.fromLocation.distFromS}
        if(zone!=null){
            val label=when(zone.safetyZoneType){
                KNSafetyZoneType.KNSafetyZoneType_SchoolZone->"어린이 보호구역"
                KNSafetyZoneType.KNSafetyZoneType_SilverZone->"노인 보호구역"
                KNSafetyZoneType.KNSafetyZoneType_HandicappedZone->"장애인 보호구역"
                else->"보호구역"
            }
            val distance=zone.fromLocation.distFromS-loc.distFromS
            messages.add(if(distance<=0)"현재 $label · 표지판 준수" else "${metres(distance)} 앞 $label")
        }
        val lookAhead=if((sdkSpeedKph?:0)>=80)1200 else 600
        val caution=safetyData.filterIsInstance<KNSafety_Caution>().filter{!it.passed&&onRouteAhead(loc,it.location)&&it.location.distFromS-loc.distFromS<=lookAhead}
            .minByOrNull{it.location.distFromS}
        if(caution!=null){
            val label=cautionLabel(caution)
            if(messages.none{it.contains(label)})messages.add(metres(caution.location.distFromS-loc.distFromS)+" 앞 "+label)
        }
        val event=extras?.roadEvents.orEmpty().filter{onRouteAhead(loc,it.location)&&it.location.distFromS-loc.distFromS<=lookAhead}.minByOrNull{it.location.distFromS}
        if(event!=null){
            val label=when(event.code){0->"사고";1->"공사";2->"행사";3->"통제";else->"도로 상황"}
            val restriction=when(event.type){1->" · 전면 통제";2->" · 부분 통제";else->""}
            val message=metres(event.location.distFromS-loc.distFromS)+" 앞 "+label+restriction
            if(event.type==1||event.type==2)messages.add(0,message) else messages.add(message)
        }
        // Safety notices take priority; show highway info only when space remains.
        if(messages.isEmpty()){
            val hi=extras?.hipassInfo?.takeIf{onRouteAhead(loc,it.location)&&it.location.distFromS-loc.distFromS<=lookAhead}
            if(hi!=null)messages.add(metres(hi.location.distFromS-loc.distFromS)+" 앞 하이패스 요금소 · 차로 표지 확인")

        }
        noticeText?.apply{
            text=messages.take(2).joinToString("\n")
            visibility=if(messages.isEmpty())View.GONE else View.VISIBLE
        }
    }
    private fun directionDistance(loc:KNLocation,direction:KNDirection?):Int? =
        direction?.takeIf{onRouteAhead(loc,it.location)}?.let{it.location.distFromS-loc.distFromS}
    private fun selectedDirections(loc:KNLocation):Pair<KNDirection?,KNDirection?>{
        val current=nextTurn
        val next=routeExtras?.nextDirection
        val curDist=directionDistance(loc,current)
        val nextDist=directionDistance(loc,next)
        val choice=GuidePresentation.primary(current?.rgCode?.value?.toInt()?:-1,curDist?:-1,
            next?.rgCode?.value?.toInt()?:-1,nextDist?:-1)
        return when(choice){
            0 -> current to next?.takeIf{GuidePresentation.secondary(current!!.rgCode.value.toInt(),curDist?:-1,it.rgCode.value.toInt(),nextDist?:-1)}
            1 -> next to null
            else -> null to null
        }
    }
    private fun showExtraGuidance(loc:KNLocation,direction:KNDirection?,secondary:KNDirection?){
        val extras=routeExtras
        if(extras==null){hideExtraGuidance();return}
        val approach=if((sdkSpeedKph?:0)>=80)700 else 300
        val currentNear=directionDistance(loc,direction)?.let{it<=approach}==true
        val next=secondary?.takeIf{resources.configuration.screenHeightDp>=480&&currentNear&&onRouteAhead(loc,it.location)&&it.location.distFromS-loc.distFromS<=approach*2}
        nextDirectionText?.apply{
            visibility=if(next==null)View.GONE else View.VISIBLE
            text=next?.let{"다음  "+metres(it.location.distFromS-loc.distFromS)+" · "+turnLabel(it)}.orEmpty()
        }
        val lane=extras.lane?.takeIf{onRouteAhead(loc,it.location)&&it.location.distFromS-loc.distFromS<=approach}
        val infos=lane?.laneInfos.orEmpty()
        val row=laneRow
        if(row!=null){
            if(infos.isEmpty()||infos.size>16){
                row.visibility=View.GONE
            }else{
                val signature=infos.joinToString("|"){"${it.turnType}:${it.highlightType}:${it.suggest}:${it.busType}"}
                if(signature!=laneSignature){
                    row.removeAllViews()
                    val highlights=listOf("","↶","↰","↖","↑","↗","↱")
                    infos.forEach{info->
                        val highlight=info.highlightType.toInt()
                        val recommended=info.suggest.toInt()==1
                        val direction=highlights.getOrNull(highlight).orEmpty()
                        val active=recommended||direction.isNotEmpty()
                        val cell=TextView(this).apply{
                            val turns=laneArrows(info.turnType.toInt() and 63)
                            text=turns+(if(direction.isNotEmpty()&&direction!=turns)"\n"+direction else if(info.busType.toInt()!=0)"\n버스" else "")
                            gravity=Gravity.CENTER;setPadding(dp(2),dp(5),dp(2),dp(5))
                            textSize=if(infos.size>7)11f else 14f
                            setTextColor(if(active)selectedSkin.actionText else fg)
                            background=background(if(active)mint else panel)
                            typeface=Typeface.DEFAULT_BOLD
                        }
                        row.addView(cell,LinearLayout.LayoutParams(0,-1,1f).apply{marginEnd=dp(2)})
                    }
                    laneSignature=signature
                }
                row.visibility=View.VISIBLE
            }
        }
        val bitmap=extras.imgDirection?.takeIf{infos.isEmpty()&&onRouteAhead(loc,it.location)&&it.location.distFromS-loc.distFromS<=approach&&resources.configuration.screenHeightDp>=600}?.directionImg?.takeIf{!it.isRecycled}
        junctionImage?.apply{
            if(bitmap==null){visibility=View.GONE;setImageDrawable(null)}
            else{setImageBitmap(bitmap);visibility=View.VISIBLE}
        }
    }
    private fun sdkPositionUsable(gps:KNGPSData):Boolean =
        GuidanceHealth.usablePosition(gps.valid,gps.posTrust,gps.pos.x.toDouble(),gps.pos.y.toDouble(),
            System.currentTimeMillis()-gps.timestamp.timeInMillis)
    private fun waitForFix(reason:String){
        sdkLocationStage=reason;health.invalidateFix();showWaitingGuidance()
    }
    // Only SDK's actively guided warnings are presented here. Without a route, do not
    // invent a road distance or label nearby cameras on other roads as "ahead".
    private fun refreshSafetyMode(){
        if(!guideFresh())return
        val active=safetyData.filter{!it.passed}
        val camera=active.filterIsInstance<KNSafety_Camera>().firstOrNull{it.speedLimit>0||it.isVariableSpeedLimit}
        safetyText?.apply{
            visibility=if(camera==null)View.GONE else View.VISIBLE
            if(camera!=null){
                val label=if(camera is KNSafety_Section)"구간 단속" else "단속 안내"
                text=if(camera.isVariableSpeedLimit)"$label · 가변 제한" else "$label ${camera.speedLimit} km/h"
                setTextColor(if(camera.onViolation)selectedSkin.warning else fg)
            }
        }
        val caution=active.filterIsInstance<KNSafety_Caution>().firstOrNull()
        noticeText?.apply{
            visibility=if(caution==null)View.GONE else View.VISIBLE
            text=caution?.let{cautionLabel(it)}.orEmpty()
        }
    }
    override fun guidanceDidUpdateLocation(guidance:KNGuidance,locationGuide:KNGuide_Location) {
        if(guide!==guidance||!foreground)return
        sdkLocationCount++
        sdkLastLocationCallback=SystemClock.elapsedRealtime()
        val ok=sdkAction("SDK 위치 안내 갱신") {
            val matched=locationGuide.gpsMatched
            val raw=locationGuide.gpsOrigin
            val loc=locationGuide.locationForPrimaryRoute
            val rawFlag=if(!raw.valid)"무효" else if(!raw.posTrust)"미신뢰" else "정상"
            val matchedFlag=if(!matched.valid)"무효" else if(!matched.posTrust)"미신뢰" else "정상"
            sdkFixFlags="원본 $rawFlag · 매칭 $matchedFlag · 경로 ${if(loc?.route!=null)"있음" else "없음"}"
            if(safetyMode&&guidance.guideState==KNGuideState.KNGuideState_OnSafetyGuide)health.started()
            if(!guidanceReady){waitForFix("SDK 안내 시작 대기");return}
            if(rerouting){showWaitingGuidance();return}
            // Never publish live route data from an invalid, stale, or different-route SDK fix.
            if(!sdkPositionUsable(raw)){waitForFix("GPS 정확한 위치 수신 대기");return}
            if(safetyMode){
                if(!GuidePresentation.canShowSafetyData(true,guidance.guideState==KNGuideState.KNGuideState_OnSafetyGuide)){
                    waitForFix("안전운전 SDK 응답 대기");return
                }
                if(!health.acceptFix(SystemClock.elapsedRealtime())){showWaitingGuidance();return}
                // SDK's matched position equals the raw position when no route exists.
                val gps=matched.takeIf{it.valid&&it.posTrust&&it.pos.x.isFinite()&&it.pos.y.isFinite()}?:raw
                hadLiveFix=true;sdkLocationStage="안전운전 위치 정상"
                sdkSpeedKph=raw.speed.takeIf{raw.speedTrust&&it>=0}
                animateDrivePosition(FloatPoint(gps.pos.x.toFloat(),gps.pos.y.toFloat()),if(gps.angleTrust)gps.angle.toFloat() else Float.NaN,sdkSpeedKph)
                directionText?.text="안전운전 모드"
                status.text="안전운전 시험 안내 중"
                nextDirectionText?.visibility=View.GONE;laneRow?.visibility=View.GONE;junctionImage?.visibility=View.GONE
                safetyData=guidance.safetyGuide?.safetiesOnGuide.orEmpty()
                refreshSafetyMode()
                return
            }
            if(!matched.valid||!matched.posTrust||!matched.pos.x.isFinite()||!matched.pos.y.isFinite()){
                waitForFix("도로 위치 매칭 대기");return
            }
            if(loc==null||loc.route==null){waitForFix("경로 위치 확인 대기");return}
            val primary=guidance.routesOnGuide?.firstOrNull()
            if(primary!=null&&loc.route===primary&&displayedRoute!==primary)displayRoute(primary,true)
            if(!GuidanceHealth.canShowRouteData(true,primary==null||loc.route===primary,loc.route===displayedRoute)){
                waitForFix("현재 안내 경로 확인 대기");return
            }
            if(!health.acceptFix(SystemClock.elapsedRealtime())){showWaitingGuidance();return}
            sdkLocationStage="SDK 안내 위치 정상"
            hadLiveFix=true
            sdkSpeedKph=raw.speed.takeIf{raw.speedTrust&&it>=0}
            val p=matched.pos
            animateDrivePosition(FloatPoint(p.x.toFloat(),p.y.toFloat()),if(matched.angleTrust)matched.angle.toFloat() else Float.NaN,sdkSpeedKph)
            retryButton?.visibility=View.GONE
            status.text="시험 안내 중 · 실차 검증 전"
            // Only trim the route with trustworthy, SDK-matched progress on the primary route.
            if(loc.route!=null&&loc.route===displayedRoute) {
                sdkAction("통과 경로 제거"){map?.cullPassedRoute(loc,false)}
            }
            safetyData=guidance.safetyGuide?.safetiesOnGuide.orEmpty()
            refreshSafety(loc)
            val (direction,secondary)=selectedDirections(loc)
            showExtraGuidance(loc,direction,secondary)
            showRoadNotices(loc)
            val dist=directionDistance(loc,direction)
            directionText?.text=if(direction!=null&&dist!=null&&dist>=0) {
                val name=direction.directionNames?.firstOrNull()?.take(36).orEmpty()
                metres(dist)+" · "+turnLabel(direction)+(if(name.isNotBlank())"\n"+name else "")
            } else "SDK 다음 안내 대기"
            val trip=guidance.trip
            val remaining=trip?.remainDist()?.toInt()
            val time=trip?.remainTime()?.toInt()
            journeyText?.text=if(remaining!=null&&remaining>=0&&time!=null&&time>=0)
                shortTripSummary(remaining,time)
                else destinationName+" · 남은 거리/시간 대기"
        }
        if(!ok){
            sdkLocationStage="SDK 위치 처리 오류"
            sdkFixFlags=status.text.toString()
            health.invalidateFix();showWaitingGuidance()
        }
    }
    private fun shortTripSummary(remaining:Int,seconds:Int):String{
        val eta=android.text.format.DateFormat.getTimeFormat(this)
            .format(java.util.Date(System.currentTimeMillis()+seconds.toLong()*1000L))
        return metres(remaining)+" · "+((seconds.toLong()+59L)/60L)+"분\n"+eta+" 도착"
    }
    private fun resetDriveMotion(){
        handler.removeCallbacks(driveFrame)
        drivePoint=null;driveTarget=null;driveFrom=null;lastDisplayFix=0L;driveAngle=0f
    }
    private fun animateDrivePosition(point:FloatPoint,angle:Float,speed:Int?){
        val now=SystemClock.elapsedRealtime()
        val previous=drivePoint
        val heading=DriveMotion.stableHeading(lastTrustedHeading?:Float.NaN,angle,speed)
        if(heading.isFinite())lastTrustedHeading=heading
        val targetAngle=lastTrustedHeading?:driveAngle
        handler.removeCallbacks(driveFrame)
        if(previous==null||lastDisplayFix==0L||now-lastDisplayFix>5000L){
            renderDrivePoint(point,targetAngle)
        }else{
            driveFrom=previous
            driveTarget=if(DriveMotion.holdStationary(point.x.toFloat()-previous.x.toFloat(),point.y.toFloat()-previous.y.toFloat(),speed))previous else point
            driveFromAngle=driveAngle;driveTargetAngle=targetAngle
            driveStart=now;driveDuration=DriveMotion.duration(now-lastDisplayFix)
            handler.post(driveFrame)
        }
        lastDisplayFix=now
    }
    private fun renderDrivePoint(point:FloatPoint,angle:Float):Boolean{
        val view=map?:return false
        drivePoint=point;driveAngle=angle
        try{
            view.userLocation?.apply{coordinate=point;isVisible=true;this.angle=angle}
            applyVehicleIcon()
            if(followRequested){
                // One frame updates both marker and camera from the same interpolated position.
                val camera=KNMapCameraUpdate.targetTo(point).zoomTo(4f).tiltTo(0f)
                    .bearingTo(if(headingUp)angle else 0f).anchorTo(FloatPoint(.5f,.36f))
                view.moveCamera(camera,false,false)
            }
            return true
        }catch(e:Exception){failure("주행 화면 이동 실패",e);handler.removeCallbacks(driveFrame);return false}
        catch(e:LinkageError){failure("주행 화면 이동 실패",e);handler.removeCallbacks(driveFrame);return false}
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
        if(angle!=null&&angle.isFinite())lastTrustedHeading=((angle%360f)+360f)%360f
        applyVehicleIcon()
        if(followRequested)moveTo(point,if(guide!=null&&headingUp)lastTrustedHeading else null)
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
    private fun guidePanelBackground()=GradientDrawable().apply{
        setColor(if(selectedPanel==MetaPanel.ACCENT)mint else panel)
        cornerRadius=dp(if(selectedPanel==MetaPanel.SQUARE)3 else 14).toFloat()
        if(selectedPanel==MetaPanel.OUTLINE)setStroke(dp(2),mint)
    }
    private fun styleGuidePanel(view:TextView,size:Float){
        view.textSize=size
        view.setTextColor(if(selectedPanel==MetaPanel.ACCENT)selectedSkin.actionText else fg)
        view.background=guidePanelBackground()
        val pad=dp(if(guide!=null)4 else 6)
        view.includeFontPadding=guide==null
        view.setPadding(dp(if(guide!=null)8 else 10),pad,dp(if(guide!=null)8 else 10),pad)
    }
    private fun updateMapVisibility(){
        if(mapWorkspace==null)return
        val driving=guide!=null
        status.visibility=if(driving)View.GONE else View.VISIBLE
        screenHeader?.visibility=View.GONE
        gpsStatus?.visibility=View.GONE
        voiceStatus?.visibility=View.GONE
        diagnosticsButton?.visibility=View.GONE
        homeMenuButton?.visibility=if(driving)View.GONE else View.VISIBLE
        directionText?.visibility=if(driving||plannedTrip!=null||busy)View.VISIBLE else View.GONE
        journeyText?.visibility=if((driving&&!safetyMode)||(!driving&&(plannedTrip!=null||busy)))View.VISIBLE else View.GONE
        voiceButton?.visibility=if(driving)View.VISIBLE else View.GONE
        val searches=searchControls
        val actions=actionControls
        val recenter=recenterButton
        if(searches!=null&&actions!=null&&recenter!=null){
            val target=if(driving)actions else searches
            if(recenter.parent!==target){
                (recenter.parent as? android.view.ViewGroup)?.removeView(recenter)
                target.addView(recenter,0)
            }
            recenter.layoutParams=LinearLayout.LayoutParams(-2,dp(48)).apply{marginEnd=dp(4)}
            searches.visibility=if(driving)View.GONE else View.VISIBLE
        }
    }
    private fun applyDisplaySettings(){
        val workspace=mapWorkspace?:return
        val frame=mapFrame?:return
        val top=guidanceStack?:return
        val bottom=controlsStack?:return
        val side=sideStack?:return
        val host=sideHost?:return
        val config=resources.configuration
        val driving=guide!=null
        val split=!driving&&config.screenWidthDp>=600&&config.screenWidthDp>config.screenHeightDp
        val compact=selectedLayout==MetaLayout.MAP||driving
        val margin=dp(if(compact)4 else 8)
        val cap=(config.screenWidthDp*.60f).roundToInt().coerceIn(156,320)
        bottom.gravity=Gravity.CENTER_HORIZONTAL
        val overlayChanged=driving!=drivingOverlay
        drivingOverlay=driving
        root.setPadding(dp(if(compact)4 else 12),dp(if(compact)4 else 8),dp(if(compact)4 else 12),dp(if(compact)4 else 10))
        (status.layoutParams as? LinearLayout.LayoutParams)?.let{it.bottomMargin=margin;status.layoutParams=it}
        // Only move the information panels, keeping the bound map frame attached.
        if(split!=splitScreen||overlayChanged){
            fun detach(v:View){(v.parent as? android.view.ViewGroup)?.removeView(v)}
            detach(top);detach(bottom);detach(host)
            if(driving){
                workspace.orientation=LinearLayout.VERTICAL
                frame.addView(top,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.START).apply{marginStart=dp(8);topMargin=dp(8)})
                frame.addView(bottom,FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM).apply{marginStart=dp(8);marginEnd=dp(8);bottomMargin=dp(4)})
            }else if(split){
                workspace.orientation=LinearLayout.HORIZONTAL
                side.addView(top,LinearLayout.LayoutParams(-1,-2))
                host.addView(bottom,LinearLayout.LayoutParams(-1,-2))
                workspace.addView(host,LinearLayout.LayoutParams(dp(300),-1))
            }else{
                workspace.orientation=LinearLayout.VERTICAL
                workspace.addView(top,0,LinearLayout.LayoutParams(-1,-2))
                workspace.addView(bottom,LinearLayout.LayoutParams(-1,-2))
            }
            splitScreen=split
        }
        frame.layoutParams=if(split)LinearLayout.LayoutParams(0,-1,1f) else LinearLayout.LayoutParams(-1,0,1f).apply{bottomMargin=if(driving)0 else margin}
        if(driving){
            root.setPadding(0,0,0,0)
            top.layoutParams=FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.START).apply{marginStart=dp(8);topMargin=dp(8)}
        }
        if(split)host.layoutParams=LinearLayout.LayoutParams(dp((config.screenWidthDp*0.40f).roundToInt().coerceIn(270,380)),-1).apply{marginStart=margin}
        val infoRow=driveInfoRow
        if(infoRow!=null){infoRow.visibility=if(driving)View.VISIBLE else View.GONE;infoRow.layoutParams=LinearLayout.LayoutParams(-2,-2).apply{bottomMargin=dp(4)}}
        journeyText?.let{journey->
            val target=if(driving&&infoRow!=null)infoRow else if(journeyAtTop)top else bottom
            if(journey.parent!==target){
                (journey.parent as? android.view.ViewGroup)?.removeView(journey)
                if(target===infoRow)target.addView(journey,LinearLayout.LayoutParams(-2,-2).apply{marginStart=dp(4)})
                else target.addView(journey,if(journeyAtTop)1 else 0,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=margin})
            }
        }
        directionText?.let{
            styleGuidePanel(it,if(driving)20f else selectedLayout.directionSp)
            it.maxLines=if(driving)3 else 5
        }
        speedText?.let{
            styleGuidePanel(it,if(driving)19f else selectedLayout.speedSp)
            if(driving&&infoRow!=null){
                if(it.parent!==infoRow){(it.parent as? android.view.ViewGroup)?.removeView(it);infoRow.addView(it,0,LinearLayout.LayoutParams(-2,-2))}
            }else{
                if(it.parent!==frame){(it.parent as? android.view.ViewGroup)?.removeView(it);frame.addView(it)}
                it.layoutParams=FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM or (if(speedAtRight)Gravity.END else Gravity.START)).apply{
                    marginStart=dp(10);marginEnd=dp(10);bottomMargin=dp(10)
                }
            }
        }
        journeyText?.let{
            styleGuidePanel(it,if(driving)13f else selectedLayout.journeySp)
            it.maxLines=if(driving)3 else 8
            it.maxWidth=if(driving)dp((config.screenWidthDp-122).coerceAtLeast(112)) else Int.MAX_VALUE
            if(driving)it.layoutParams=LinearLayout.LayoutParams(-2,-2).apply{marginStart=dp(4)}
        }
        listOfNotNull(directionText,nextDirectionText,noticeText).forEach{
            it.maxWidth=if(driving)dp(cap) else Int.MAX_VALUE
            it.layoutParams=LinearLayout.LayoutParams(if(driving)-2 else -1,-2).apply{bottomMargin=dp(3)}
            if(driving){it.includeFontPadding=false;it.setPadding(dp(8),dp(4),dp(8),dp(4))}
        }
        testFooter?.let{
            it.layoutParams=LinearLayout.LayoutParams(-2,-2).apply{bottomMargin=dp(2)}
            it.setPadding(dp(6),dp(2),dp(6),dp(2))
        }
        safetyText?.let{
            it.maxWidth=if(driving)dp((config.screenWidthDp*.38f).roundToInt()-12) else Int.MAX_VALUE
            it.textSize=if(driving)13f else 15f
        }
        nextDirectionText?.let{it.background=if(driving)background(panel) else null}
        noticeText?.maxLines=if(driving)3 else 8
        nextDirectionText?.textSize=if(selectedLayout==MetaLayout.LARGE)18f else 15f
        laneRow?.let{it.layoutParams=LinearLayout.LayoutParams(if(driving)dp(cap) else -1,dp(if(driving)42 else if(compact)48 else 58)).apply{bottomMargin=margin}}
        junctionImage?.let{it.layoutParams=LinearLayout.LayoutParams(if(driving)dp(cap) else -1,dp(if(driving)66 else if(compact)88 else 112)).apply{bottomMargin=margin}}
        compactButtons.forEach{button->
            button.layoutParams?.let{it.height=dp(if(compact)48 else 52);button.layoutParams=it}
        }
        mainGuideButtons.forEach{button->
            button.layoutParams?.let{it.height=dp(if(driving)48 else if(selectedLayout==MetaLayout.LARGE)58 else 52);button.layoutParams=it}
        }
        updateMapVisibility()
    }
    override fun onConfigurationChanged(newConfig:Configuration){
        super.onConfigurationChanged(newConfig)
        applyDisplaySettings()
    }
    private fun txt(s:String,size:Float,color:Int=fg,bold:Boolean=false)=TextView(this).apply{
        val role=when(color){mint->1;muted->2;fg->3;else->0}
        text=s;textSize=size;setTextColor(color);setPadding(dp(8),dp(5),dp(8),dp(5))
        if(bold) typeface=Typeface.DEFAULT_BOLD
        themedViews.add{setTextColor(when(role){1->mint;2->muted;3->fg;else->color})}
    }
    private fun btn(s:String,accent:Boolean=false,action:()->Unit)=Button(this).apply{
        text=s;textSize=14f;isAllCaps=false;minimumHeight=dp(48)
        fun style(){setTextColor(if(accent)selectedSkin.actionText else fg);background=background(if(accent)mint else panel);backgroundTintList=null}
        style();themedViews.add{style()}
        setOnClickListener{action()}
    }
    private fun add(v:View){root.addView(v,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(8)})}
    private fun layout() {
        themedViews.clear();setupOnly.clear()
        mapWorkspace=null;mapFrame=null;guidanceStack=null;controlsStack=null;sideScroll=null;sideStack=null;sideHost=null
        splitScreen=null;drivingOverlay=false;driveInfoRow=null;compactButtons.clear();mainGuideButtons.clear()
        diagnosticsButton=null;skinButton=null;searchControls=null;actionControls=null;recenterButton=null;homeMenuButton=null;homeSearchButton=null;testFooter=null
        root=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL;setBackgroundColor(bg)
            setPadding(dp(12),dp(8),dp(12),dp(10))
        }
        setContentView(root)
        window.statusBarColor=bg;window.navigationBarColor=bg;updateSystemBars()
        val h=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL }
        h.addView(btn("‹ 뒤로"){closeMap()},LinearLayout.LayoutParams(dp(86),dp(48)))
        h.addView(txt("META NAV · v0.8.2",20f,fg,true),LinearLayout.LayoutParams(0,-2,1f))
        screenHeader=h
        add(h)
        status=txt("",12f,mint,true).apply{
            background=background(panel);themedViews.add{background=background(panel)}
            setOnClickListener{if(map!=null)showDiagnostics()}
        }
        add(status)
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this,object:OnBackPressedCallback(true){
            override fun handleOnBackPressed(){
                if(guide!=null)stopGuide("안내 종료") else closeMap()
            }
        })
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream=AudioManager.STREAM_MUSIC
        selectedSkin=currentSkin();headingUp=skinPrefs.getBoolean("heading_up",true);readDisplaySettings();loadVehicleIcon()
        manager=getSystemService(LOCATION_SERVICE) as LocationManager
        KakaoDiagnostics.installHandler(this)
        val interrupted=KakaoDiagnostics.last(this)
        KakaoDiagnostics.clear(this)
        phase("카카오 연결 화면 열기")
        if(authenticated && hasPermission()) showAuthenticated() else showConnect()
        if(interrupted!=null)AlertDialog.Builder(this).setTitle("이전 실행 기록").setMessage("마지막 단계: "+interrupted).setPositiveButton("확인",null).show()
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
            KNSDK.initializeWithAppKey(value,"0.7.2",userId){error->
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
                            // Authentication can finish after Activity.onResume; synchronize on map binding.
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
        if(guide!=null)stopGuide("시험 안내 종료")
        KakaoDiagnostics.clear(this)
        finish()
    }
    private fun showHomeMenu(){
        if(guide!=null||!foreground)return
        val anchor=homeMenuButton?:return
        PopupMenu(this,anchor).apply{
            menu.add(0,1,0,"지도 중심 경로")
            menu.add(0,2,1,"경로 설정")
            menu.add(0,3,2,"스킨 설정")
            menu.add(0,4,3,if(voice)"음성 끄기" else "음성 켜기")
            menu.add(0,5,4,"진단 / 음성 테스트")
            menu.add(0,6,5,"안전운전 시작")
            menu.add(0,7,6,"뒤로")
            setOnMenuItemClickListener{item->
                when(item.itemId){
                    1->planCenter()
                    2->routeOptionsDialog()
                    3->skinSettings()
                    4->{voice=!voice;updateGuideButton()}
                    5->showDiagnostics()
                    6->requestSafetyMode()
                    7->closeMap()
                }
                true
            }
            show()
        }
    }
    private fun compactControl(button:Button){
        button.minimumWidth=dp(48);button.minWidth=dp(48)
        button.setPadding(dp(10),0,dp(10),0)
        button.minHeight=dp(48)
    }
    private fun showMap(){
        layout()
        ready=false;busy=false;followRequested=true
        status.text="v0.8.2 · 카카오 지도 로딩 중"
        val workspace=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        root.addView(workspace,LinearLayout.LayoutParams(-1,0,1f));mapWorkspace=workspace
        val top=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        val bottom=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_HORIZONTAL}
        guidanceStack=top;controlsStack=bottom
        val frame=FrameLayout(this);mapFrame=frame
        workspace.addView(frame,LinearLayout.LayoutParams(-1,0,1f))
        val side=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        sideStack=side
        val scroll=ScrollView(this).apply{isFillViewport=true;addView(side,FrameLayout.LayoutParams(-1,-2))}
        sideScroll=scroll
        sideHost=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;addView(scroll,LinearLayout.LayoutParams(-1,0,1f))}
        fun put(parent:LinearLayout,v:View){parent.addView(v,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(4)})}
        directionText=txt("목적지를 검색하세요",24f,fg,true).apply{background=background(panel);themedViews.add{styleGuidePanel(this,selectedLayout.directionSp)}}
        put(top,directionText!!)
        nextDirectionText=txt("",15f,muted,true).apply{visibility=View.GONE}
        put(top,nextDirectionText!!)
        noticeText=txt("",13f,fg,true).apply{
            visibility=View.GONE;background=background(panel)
            themedViews.add{background=background(panel)}
        }
        put(top,noticeText!!)
        laneRow=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;visibility=View.GONE}
        top.addView(laneRow,LinearLayout.LayoutParams(-1,dp(58)).apply{bottomMargin=dp(6)})
        junctionImage=ImageView(this).apply{visibility=View.GONE;scaleType=ImageView.ScaleType.FIT_CENTER;contentDescription="SDK 교차로 확대 이미지";setBackgroundColor(panel);themedViews.add{setBackgroundColor(panel)}}
        top.addView(junctionImage,LinearLayout.LayoutParams(-1,dp(112)).apply{bottomMargin=dp(6)})
        journeyText=txt("경로 미선택",14f,fg,true).apply{themedViews.add{styleGuidePanel(this,selectedLayout.journeySp)}}
        put(bottom,journeyText!!)
        driveInfoRow=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;visibility=View.GONE}
        bottom.addView(driveInfoRow,0,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(4)})
        val controls=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        searchControls=controls
        fun control(label:String,onlySetup:Boolean=false,action:()->Unit):Button{
            val button=btn(label,false,action)
            compactControl(button)
            controls.addView(button,LinearLayout.LayoutParams(-2,dp(48)).apply{marginEnd=dp(4)})
            compactButtons.add(button)
            if(onlySetup)setupOnly.add(button)
            return button
        }
        recenterButton=control("내 위치"){
            if(!ready){status.text="지도 엔진 연결 대기 중";return@control}
            followRequested=true
            updateGuideButton()
            if(drivePoint!=null||usableFix()!=null||trustedSdkPoint()!=null)centerOnFix() else startGps()
            if(guide==null&&trustedSdkPoint()==null)restartGps()
        }
        homeSearchButton=control("목적지 검색",true){if(guide!=null)status.text="안내를 종료하고 검색하세요" else searchDialog()}
        bottom.addView(controls,LinearLayout.LayoutParams(-2,-2).apply{bottomMargin=dp(4)})
        gpsStatus=txt("GPS: 대기 중",13f,muted)
        put(bottom,gpsStatus!!);setupOnly.add(gpsStatus!!)
        val guideControls=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        actionControls=guideControls
        guideButton=btn("안전운전 시작",true){requestGuide()}
        voiceButton=btn("음성 켜짐"){voice=!voice;sdkAction("음성 설정"){guide?.useDirSound=voice};updateGuideButton()}
        compactControl(guideButton!!);compactControl(voiceButton!!)
        guideControls.addView(guideButton,LinearLayout.LayoutParams(-2,dp(48)).apply{marginEnd=dp(4)})
        guideControls.addView(voiceButton,LinearLayout.LayoutParams(-2,dp(48)))
        mainGuideButtons.add(guideButton!!);mainGuideButtons.add(voiceButton!!)
        bottom.addView(guideControls,LinearLayout.LayoutParams(-2,-2).apply{bottomMargin=dp(4)})
        retryButton=btn("경로 다시 검색"){retryCurrentRoute()}.apply{visibility=View.GONE}
        put(bottom,retryButton!!)
        voiceStatus=txt("SDK 음성 대기",12f,muted)
        voiceStatus?.visibility=View.GONE
        testFooter=txt("시험용 · 표지판 우선 · 정차 상태에서만 테스트",10f,fg).apply{background=background(panel);themedViews.add{background=background(panel)}}
        bottom.addView(testFooter,LinearLayout.LayoutParams(-2,-2))
        applyDisplaySettings()
        updateGuideButton()
        handler.removeCallbacks(tick);handler.post(tick)
        try{
            phase("지도 뷰 생성")
            val view=layoutInflater.inflate(R.layout.kakao_map,frame,false) as KNMapView
            map=view
            frame.addView(view,FrameLayout.LayoutParams(-1,-1))
            homeMenuButton=btn("☰"){showHomeMenu()}.apply{
                textSize=24f;contentDescription="메뉴";compactControl(this)
            }
            frame.addView(homeMenuButton,FrameLayout.LayoutParams(dp(48),dp(48),Gravity.TOP or Gravity.START).apply{marginStart=dp(8);topMargin=dp(8)})
            val center=txt("+",28f,mint,true).apply{gravity=Gravity.CENTER;setShadowLayer(3f,0f,0f,bg);themedViews.add{setShadowLayer(3f,0f,0f,bg)}}
            frame.addView(center,FrameLayout.LayoutParams(dp(50),dp(50),Gravity.CENTER))
            centerMarker=center
            speedText=txt("— km/h",23f,fg,true).apply{themedViews.add{styleGuidePanel(this,selectedLayout.speedSp)}}
            frame.addView(speedText,FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM or Gravity.START).apply{leftMargin=dp(10);bottomMargin=dp(10)})
            safetyText=txt("",15f,fg,true).apply{
                visibility=View.GONE
                fun style(){background=GradientDrawable().apply{setColor(panel);cornerRadius=dp(10).toFloat();setStroke(dp(2),selectedSkin.warning)}}
                style();themedViews.add{style()}
            }
            frame.addView(safetyText,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.END).apply{rightMargin=dp(10);topMargin=dp(10)})
            var touchX=0f;var touchY=0f
            val slop=ViewConfiguration.get(this).scaledTouchSlop
            view.setOnTouchListener { _,event ->
                when(event.actionMasked){
                    MotionEvent.ACTION_DOWN->{touchX=event.x;touchY=event.y}
                    MotionEvent.ACTION_MOVE,MotionEvent.ACTION_POINTER_DOWN->{
                        if(followRequested&&(event.actionMasked==MotionEvent.ACTION_POINTER_DOWN||kotlin.math.abs(event.x-touchX)>slop||kotlin.math.abs(event.y-touchY)>slop)){
                            followRequested=false;updateGuideButton()
                        }
                    }
                }
                false
            }
            applyDisplaySettings()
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
            KNSDK.bindingMapView(view,mapTheme()){error->
                runOnUiThread{
                    if(isFinishing||isDestroyed||map!==view)return@runOnUiThread
                    if(error==null){
                        ready=true
                        phase("지도 엔진 연결 성공")
                        status.text="실제 지도 · 안전운전 또는 목적지 검색"
                        updateGuideButton()
                        // Let the renderer settle before sending any camera/GPS commands.
                        view.postDelayed({
                            if(isFinishing||isDestroyed||map!==view||!ready)return@postDelayed
                            applyMapSkin()
                            if(usableFix()!=null)centerOnFix() else showTestPoint()
                            if(foreground){
                                syncSdkLifecycle()
                                startGps()
                            }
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
            if(!ready&&!isFinishing&&!isDestroyed&&map===view&&status.text=="v0.8.2 · 카카오 지도 로딩 중"){
                status.text="지도 연결 지연 · 앱을 다시 실행하세요"
            }
        },15000L)
    }
    private fun moveTo(point:FloatPoint,heading:Float?=null):Boolean{
        val view=map?:return false
        return try{
            phase("지도 카메라 이동 요청")
            val camera=KNMapCameraUpdate.targetTo(point).zoomTo(4f).tiltTo(0f).bearingTo(heading?:0f).anchorTo(FloatPoint(.5f,.5f))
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
    private fun trustedSdkPoint()=sdkRawPoint?.takeIf{
        SystemClock.elapsedRealtime()-sdkRawAt in 0L..5000L
    }
    private fun sdkGpsSummary():String{
        val age=if(sdkRawAt>0)(SystemClock.elapsedRealtime()-sdkRawAt)/1000L else -1
        return "SDK GPS $sdkGpsCount · "+(if(age>5)"끊김" else sdkGpsStage)
    }
    private fun androidGpsSummary():String{
        val satellite=satelliteFix?.takeIf{fresh(it)}
        val network=networkFix?.takeIf{fresh(it)}
        val sat=if(satellite!=null)"위성 ±${satellite.accuracy.roundToInt()}m" else "위성 대기"
        val net=if(network!=null)"통신 ±${network.accuracy.roundToInt()}m" else "통신 대기"
        return "$sat · $net · 위성 $satellitesUsed/$satellitesSeen"+(if(mockDetected)" · 모의 위치 제외" else "")
    }
    private fun startSdkGps(){
        if(sdkGpsManager!=null||!ready||!foreground||!sdkForeground||!hasPermission())return
        sdkGpsStage="연결 요청";sdkGpsCount=0;sdkRawPoint=null;sdkRawAt=0L
        try{
            val gps=KNSDK.sharedGpsManager()?:error("GPS manager unavailable")
            sdkGpsManager=gps
            gps.requestUpdate(sdkGpsReceiver)
            // Request our own stream before starting guidance, as in the SDK map sample.
            if(sdkGpsCount==0)sdkGpsStage="수신 대기"
        }catch(e:Exception){
            sdkGpsManager=null;sdkGpsStage="연결 오류 ${e.javaClass.simpleName}"
        }catch(e:LinkageError){
            sdkGpsManager=null;sdkGpsStage="연결 오류 ${e.javaClass.simpleName}"
        }
    }
    private fun stopSdkGps(){
        val gps=sdkGpsManager
        sdkGpsManager=null;sdkRawPoint=null;sdkRawAt=0L;sdkGpsStage="일시 중지"
        if(gps!=null)try{gps.stopUpdate(sdkGpsReceiver)}catch(_:Exception){}catch(_:LinkageError){}
    }
    private fun restartGps(){
        if(guide!=null)return
        stopSdkGps();syncSdkLifecycle();startGps()
        status.text="GPS 재연결 요청 · "+sdkGpsSummary()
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
            startSdkGps()
            manager.removeUpdates(this)
            if(!gnssListening)try{
                gnssListening=manager.registerGnssStatusCallback(gnssCallback,handler)
            }catch(_:Exception){}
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
    private fun usableFix():Location?=
        satelliteFix?.takeIf{fresh(it)&&it.hasAccuracy()&&it.accuracy<=50f}
            ?: fix?.takeIf{fresh(it)&&it.hasAccuracy()&&it.accuracy<=100f}
    private fun centerOnFix(){
        if(guide!=null&&drivePoint!=null){
            drivePoint?.let{renderDrivePoint(it,driveAngle)}
            return
        }
        val f=usableFix()
        try{
            val point=trustedSdkPoint()?:f?.let{
                val p=KNSDK.convertWGS84ToKATEC(it.longitude,it.latitude)
                FloatPoint(p.x.toFloat(),p.y.toFloat())
            }?:return
            if(guide!=null){
                // Do not alternate between a coarse Android fix and a trusted SDK road fix.
                if(guideFresh())drivePoint?.let{renderDrivePoint(it,driveAngle)}
                else if(!hadLiveFix&&drivePoint==null&&f!=null&&f.provider==LocationManager.GPS_PROVIDER&&f.accuracy<=25f)
                    showPosition(point,if(f.hasBearing()&&f.hasSpeed()&&f.speed>2f)f.bearing else null)
            }else showPosition(point,if(f!=null&&f.hasBearing()&&f.hasSpeed()&&f.speed>1f) f.bearing else null)
        }catch(e:Exception){failure("현재 위치 표시 실패",e)}
        catch(e:LinkageError){failure("현재 위치 표시 실패",e)}
    }
    override fun onLocationChanged(location:Location){
        if(!fresh(location)||!location.hasAccuracy()||!location.accuracy.isFinite()||location.accuracy<0f)return
        @Suppress("DEPRECATION")
        val isMock=if(Build.VERSION.SDK_INT>=31)location.isMock else location.isFromMockProvider
        mockDetected=isMock
        if(isMock)return
        if(location.provider==LocationManager.GPS_PROVIDER){
            satelliteFix=location
            latestGps=location.takeIf{it.accuracy<=50f}
        }else if(location.provider==LocationManager.NETWORK_PROVIDER)networkFix=location
        refreshTelemetry()
        val previous=usableFix()
        if(previous==null||location.accuracy<=previous.accuracy||location.provider==previous.provider)fix=location
        val selected=usableFix()
        gpsStatus?.text=androidGpsSummary()+"\n"+sdkGpsSummary()
        if(ready&&followRequested&&selected!=null&&guide==null)centerOnFix()
    }
    override fun onProviderDisabled(provider:String){
        if(fix?.provider==provider)fix=null
        if(provider==LocationManager.GPS_PROVIDER){satelliteFix=null;latestGps=null}
        if(provider==LocationManager.NETWORK_PROVIDER)networkFix=null
        gpsStatus?.text="GPS: 위치 제공자 변경 · $provider"
    }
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
                                    if(usableFix()!=null||trustedSdkPoint()!=null) plan(labels[i],p.x.roundToInt(),p.y.roundToInt())
                                    else status.text="목적지 지도 이동 · GPS 수신 후 중심 경로를 누르세요"
                                }
                            }.setNegativeButton("취소",null).show()
                        }
                    }
                }.start()
            }.show()
    }
    private fun routeOptionsDialog(){
        if(guide!=null||busy){status.text="안내 종료 또는 경로 검색 완료 후 설정하세요";return}
        val items=arrayOf("추천 · 시간 · 거리 경로 비교",
            "기본 경로: "+priorityLabel(preferredPriority),
            if(avoidOptions!=0)"유료도로 회피: 켜짐" else "유료도로 회피: 꺼짐",
            if(trafficColors)"경로 교통색: 켜짐" else "경로 교통색: 꺼짐",
            "전체 경로 보기","같은 목적지 다시 검색")
        AlertDialog.Builder(this).setTitle("길안내 설정").setItems(items){_,i->
            when(i){
                0->currentDestination?.let{plan(it.name,it.x,it.y,true)}?:Toast.makeText(this,"먼저 목적지를 검색하세요",Toast.LENGTH_SHORT).show()
                1->AlertDialog.Builder(this).setTitle("기본 경로 유형")
                    .setSingleChoiceItems(priorities.map{it.second}.toTypedArray(),priorities.indexOfFirst{it.first==preferredPriority}){d,j->
                        navPrefs.edit().putString("priority",priorities[j].first.name).apply();d.dismiss()
                        currentDestination?.let{plan(it.name,it.x,it.y)}
                    }.setNegativeButton("취소",null).show()
                2->{
                    navPrefs.edit().putBoolean("avoid_toll",avoidOptions==0).apply()
                    Toast.makeText(this,if(avoidOptions!=0)"유료도로 회피 요청" else "유료도로 회피 해제",Toast.LENGTH_SHORT).show()
                    currentDestination?.let{plan(it.name,it.x,it.y)}
                }
                3->{navPrefs.edit().putBoolean("traffic_colors",!trafficColors).apply();applyMapSkin()}
                4->displayedRoute?.let{showWholeRoute(it)}?:Toast.makeText(this,"먼저 경로를 검색하세요",Toast.LENGTH_SHORT).show()
                5->currentDestination?.let{plan(it.name,it.x,it.y,priorityOverride=selectedPriority,avoidOverride=selectedAvoid)}?:Toast.makeText(this,"먼저 목적지를 검색하세요",Toast.LENGTH_SHORT).show()
            }
        }.setNegativeButton("닫기",null).show()
    }
    private fun showWholeRoute(route:KNRoute){
        val view=map?:return
        if(!ready||view.width<=dp(40)||view.height<=dp(40))return
        followRequested=false;updateGuideButton()
        sdkAction("전체 경로 지도 표시"){
            val region=KNMapCoordinateRegion.initWithRoute(listOf(route))
            val padding=dp(20).toFloat()
            val rect=RectF(padding,padding,view.width-padding,view.height-padding)
            view.moveCamera(KNMapCameraUpdate.fitTo(region,rect).tiltTo(0f).bearingTo(0f).anchorTo(FloatPoint(.5f,.5f)),false,false)
        }
    }
    private fun activateRoute(destination:Destination,choice:RouteChoice){
        plannedTrip=null
        displayRoute(choice.route,true)
        if(displayedRoute!==choice.route){
            status.text="경로 표시 오류 · 다시 검색하세요";updateGuideButton();return
        }
        plannedTrip=choice.trip;destinationName=destination.name
        selectedPriority=choice.priority;selectedAvoid=choice.avoid
        directionText?.text=priorityLabel(choice.priority)+" · 선택 완료"
        val cost=if(choice.route.totalCost>=0)" · 통행료 "+String.format(Locale.KOREA,"%,d원",choice.route.totalCost) else ""
        journeyText?.text=tripSummary(destination.name,choice.route.totalDist,choice.route.totalTime)+cost
        status.text="경로 미리보기 · 안내 시작 전"
        updateGuideButton()
        showWholeRoute(choice.route)
    }
    private fun retryCurrentRoute(){
        val destination=currentDestination?:return
        if(!foreground||busy||guideState!=GuidanceHealth.State.RETRY_REQUIRED)return
        if(usableFix()==null&&trustedSdkPoint()==null){
            Toast.makeText(this,"정확한 위치가 수신되면 다시 시도하세요",Toast.LENGTH_SHORT).show();return
        }
        AlertDialog.Builder(this).setTitle("경로 다시 검색")
            .setMessage("정차 상태에서 현재 위치부터 같은 목적지까지 다시 탐색합니다.")
            .setNegativeButton("취소",null).setPositiveButton("다시 검색"){_,_->
                val priority=selectedPriority;val avoid=selectedAvoid
                stopGuide("경로 재탐색 준비",keepDestination=true)
                plan(destination.name,destination.x,destination.y,priorityOverride=priority,avoidOverride=avoid)
            }.show()
    }
    private fun plan(name:String,x:Int,y:Int,compare:Boolean=false,
                     priorityOverride:KNRoutePriority?=null,avoidOverride:Int?=null){
        if(!ready||busy||guide!=null||!foreground)return
        val f=usableFix()
        val sdkStart=trustedSdkPoint()
        if(f==null&&sdkStart==null){status.text="정확한 GPS 수신을 기다려 주세요";return}
        val destination=Destination(name,x,y)
        currentDestination=destination
        val avoid=avoidOverride?:avoidOptions
        val priorityToUse=priorityOverride?:preferredPriority
        val requested=if(compare)listOf(priorityToUse,
            KNRoutePriority.KNRoutePriority_Recommand,KNRoutePriority.KNRoutePriority_Time,
            KNRoutePriority.KNRoutePriority_Distance).distinct() else listOf(priorityToUse)
        val candidates=mutableListOf<RouteChoice>()
        clearRoute();clearSafety();plannedTrip=null;busy=true;routeRequestRunning=true
        val token=++routeRequestId
        updateGuideButton();directionText?.text="경로 검색 중";journeyText?.text="경로 미선택"
        fun valid()=routeRequestRunning&&token==routeRequestId&&foreground&&!isFinishing&&!isDestroyed
        fun finish(){
            if(!valid())return
            routeRequestRunning=false;routeRequestId++;busy=false
            if(candidates.isEmpty()){
                directionText?.text="경로 선택 없음";status.text="경로 검색 실패 · 다시 시도하세요";updateGuideButton();return
            }
            val result=candidates.toList()
            activateRoute(destination,result.first())
            if(compare){
                val labels=result.map{choice->
                    val r=choice.route
                    priorityLabel(choice.priority)+" · "+metres(r.totalDist)+" · 약 "+((r.totalTime.toLong()+59L)/60L)+"분"+
                        (if(r.totalCost>=0)"\n통행료 "+String.format(Locale.KOREA,"%,d원",r.totalCost) else "\n통행료 확인 불가")
                }.toTypedArray()
                AlertDialog.Builder(this).setTitle("경로 비교 (${result.size}개)")
                    .setSingleChoiceItems(labels,0){dialog,index->
                        if(foreground&&guide==null&&!busy&&currentDestination==destination)activateRoute(destination,result[index])
                        dialog.dismiss()
                    }.setNegativeButton("닫기",null).show()
            }
        }
        handler.postDelayed({if(valid())finish()},if(compare)60000L else 25000L)
        val position=try{
            sdkStart?:f?.let{val p=KNSDK.convertWGS84ToKATEC(it.longitude,it.latitude);FloatPoint(p.x.toFloat(),p.y.toFloat())}
                ?:error("no position")
        }catch(e:Exception){finish();return}catch(e:LinkageError){finish();return}
        fun query(index:Int){
            if(!valid())return
            if(index>=requested.size){finish();return}
            val priority=requested[index]
            status.text=priorityLabel(priority)+" 탐색 중 ("+(index+1)+"/"+requested.size+")"
            try{
                // Separate trips make the preview and subsequent startWithTrip use the same selected priority.
                val start=KNPOI("현재 위치",position.x.roundToInt(),position.y.roundToInt())
                val goal=KNPOI(destination.name,destination.x,destination.y)
                KNSDK.makeTripWithStart(start,goal,null){error,trip->
                    runOnUiThread{
                        if(!valid())return@runOnUiThread
                        if(error!=null||trip==null){query(index+1);return@runOnUiThread}
                        try{
                            trip.routeWithPriority(priority,avoid){routeError,routes->
                                runOnUiThread{
                                    if(valid()){
                                        val route=routes?.firstOrNull()
                                        if(routeError==null&&route!=null&&route.totalDist>=0&&route.totalTime>=0)
                                            candidates.add(RouteChoice(trip,route,priority,avoid))
                                        query(index+1)
                                    }
                                }
                            }
                        }catch(e:Exception){query(index+1)}catch(e:LinkageError){query(index+1)}
                    }
                }
            }catch(e:Exception){query(index+1)}catch(e:LinkageError){query(index+1)}
        }
        query(0)
    }
    // Sync once per real lifecycle state, including the first authenticated map.
    private fun syncSdkLifecycle():Boolean{
        if(!authenticated||!ready||map==null||!foreground)return false
        if(!sdkForeground){
            if(!sdkAction("SDK 포그라운드 진입"){KNSDK.handleWillEnterForeground()})return false
            sdkForeground=true
        }
        if(resumed&&!sdkActive){
            if(!sdkAction("SDK 화면 활성화"){KNSDK.handleDidBecomeActive()})return false
            sdkActive=true
        }
        return true
    }
    override fun onStart(){
        super.onStart();foreground=true
        if(map!=null){handler.removeCallbacks(tick);handler.post(tick)}
        if(authenticated&&ready&&map!=null){
            syncSdkLifecycle()
            startGps()
        }
    }
    override fun onResume(){
        super.onResume();resumed=true
        if(authenticated&&ready&&map!=null){syncSdkLifecycle();startSdkGps()}
    }
    override fun onPause(){
        resumed=false
        if(sdkActive){
            sdkAction("SDK 화면 일시 정지"){KNSDK.handleWillResignActive()}
            sdkActive=false
        }
        super.onPause()
    }
    override fun onStop(){
        foreground=false
        if(routeRequestRunning){
            routeRequestRunning=false;routeRequestId++;busy=false
            if(::status.isInitialized)status.text="경로 탐색 중단 · 다시 검색하세요"
            updateGuideButton()
        }
        handler.removeCallbacks(tick)
        tts?.stop();ttsTesting=false
        if(guide!=null)stopGuide("화면 이탈로 안내 종료 · 경로 다시 검색")
        stopSdkGps()
        if(gnssListening){try{manager.unregisterGnssStatusCallback(gnssCallback)}catch(_:Exception){};gnssListening=false}
        satellitesSeen=0;satellitesUsed=0;satelliteFix=null;networkFix=null
        manager.removeUpdates(this);fix=null;latestGps=null
        gpsStatus?.text="GPS: 일시 중지"
        if(sdkForeground){
            sdkAction("SDK 백그라운드 전환"){KNSDK.handleDidEnterBackground()}
            sdkForeground=false
        }
        super.onStop()
    }
    override fun onDestroy(){
        tts?.shutdown();tts=null;ttsReady=false;ttsTesting=false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

