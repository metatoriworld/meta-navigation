package com.metatoriworld.metanavigation

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.util.Base64
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.OnBackPressedCallback
import com.kakaomobility.knsdk.KNSDK
import com.kakaomobility.knsdk.KNRoutePriority
import com.kakaomobility.knsdk.KNRouteAvoidOption
import com.kakaomobility.knsdk.common.objects.KNError
import com.kakaomobility.knsdk.common.objects.KNPOI
import com.kakaomobility.knsdk.guidance.knguidance.*
import com.kakaomobility.knsdk.guidance.knguidance.common.KNLocation
import com.kakaomobility.knsdk.guidance.knguidance.locationguide.KNGuide_Location
import com.kakaomobility.knsdk.guidance.knguidance.routeguide.KNGuide_Route
import com.kakaomobility.knsdk.guidance.knguidance.routeguide.objects.KNMultiRouteInfo
import com.kakaomobility.knsdk.guidance.knguidance.safetyguide.KNGuide_Safety
import com.kakaomobility.knsdk.guidance.knguidance.safetyguide.objects.KNSafety
import com.kakaomobility.knsdk.guidance.knguidance.voiceguide.KNGuide_Voice
import com.kakaomobility.knsdk.guidance.knguidance.citsguide.KNGuide_Cits
import com.kakaomobility.knsdk.trip.kntrip.KNTrip
import com.kakaomobility.knsdk.trip.kntrip.knroute.KNRoute
import com.kakaomobility.knsdk.ui.view.KNNaviView
import com.metatoriworld.metanavigation.databinding.StockNaviBinding
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

/** Standalone stock SDK test. The only custom UI is setup and destination selection. */
class KakaoActivity : AppCompatActivity(), KNGuidance_GuideStateDelegate,
    KNGuidance_LocationGuideDelegate, KNGuidance_RouteGuideDelegate,
    KNGuidance_SafetyGuideDelegate, KNGuidance_VoiceGuideDelegate, KNGuidance_CitsGuideDelegate {
    companion object {
        private var installed = false
        private var authenticated = false
    }
    private val prefs by lazy { getSharedPreferences("kakao_settings", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val locationManager by lazy { getSystemService(LOCATION_SERVICE) as LocationManager }
    private val priority = KNRoutePriority.KNRoutePriority_Recommand
    private val avoid = KNRouteAvoidOption.KNRouteAvoidOption_None.value.toInt()
    private var naviView: KNNaviView? = null
    private var guide: KNGuidance? = null
    private var sdkForeground = false
    private var sdkActive = false
    private var foreground = false
    private var resumed = false
    private var busy = false
    private var pendingKey: String? = null
    private var pendingSave = false
    private var listener: LocationListener? = null
    private lateinit var root: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        onBackPressedDispatcher.addCallback(this, object: OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (naviView != null) {
                    AlertDialog.Builder(this@KakaoActivity).setMessage("시험 안내를 종료할까요?")
                        .setNegativeButton("계속", null).setPositiveButton("종료") { _, _ ->
                            stopGuide(); showHome()
                        }.show()
                } else if (!busy) finish()
            }
        })
        if(authenticated && hasPermission()) showHome() else showConnect()
    }

    private fun layout(title: String) {
        val scroll = ScrollView(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (24 * resources.displayMetrics.density).roundToInt()
            setPadding(pad, pad, pad, pad)
        }
        scroll.addView(root)
        setContentView(scroll)
        root.addView(TextView(this).apply { text = title; textSize = 24f })
        status = TextView(this).apply { textSize = 15f; text = "정차 상태에서만 시험하세요. 실차 검증 전입니다." }
        root.addView(status)
    }
    private fun button(label: String, action: () -> Unit) {
        root.addView(Button(this).apply { text = label; setOnClickListener { if(!busy) action() } })
    }
    private fun note(value: String) { root.addView(TextView(this).apply { text = value; textSize = 14f }) }
    private fun copy(value: String) {
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("등록 정보", value))
        Toast.makeText(this,"복사했습니다",Toast.LENGTH_SHORT).show()
    }
    private fun signingHash():String=try{
        val info=if(Build.VERSION.SDK_INT>=28)
            packageManager.getPackageInfo(packageName,PackageManager.GET_SIGNING_CERTIFICATES)
        else packageManager.getPackageInfo(packageName,PackageManager.GET_SIGNATURES)
        val signature=if(Build.VERSION.SDK_INT>=28) info.signingInfo?.apkContentsSigners?.firstOrNull()
            else info.signatures?.firstOrNull()
        if(signature==null) "확인 실패" else Base64.encodeToString(MessageDigest.getInstance("SHA-1").digest(signature.toByteArray()),Base64.NO_WRAP)
    }catch(e:Exception){"확인 실패"}

    private fun hasPermission() = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    private fun showConnect() {
        layout("META NAV · 카카오 순정 시험판")
        val key = EditText(this).apply {
            hint = "네이티브 앱 키"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setText(prefs.getString("native_app_key", ""))
        }
        root.addView(key)
        val save = CheckBox(this).apply { text = "이 기기에만 앱 키 저장"; isChecked = true }
        root.addView(save)
        note("패키지명: $packageName")
        button("패키지명 복사") { copy(packageName) }
        val hash = signingHash()
        note("설치 APK 키 해시: $hash")
        button("키 해시 복사") { copy(hash) }
        button("카카오 인증") {
            val value = key.text.toString().trim()
            if (value.isEmpty()) { status.text = "카카오 네이티브 앱 키를 입력하세요."; return@button }
            pendingSave = save.isChecked
            if (!hasPermission()) {
                pendingKey = value
                requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),201)
            } else connect(value)
        }
        button("저장된 앱 키 지우기") {
            prefs.edit().remove("native_app_key").apply()
            key.text.clear()
        }
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 201) {
            val key = pendingKey; pendingKey = null
            if(!hasPermission()) status.text = "정확한 위치 권한을 허용하세요."
            else if(authenticated) showHome() else if(key != null) connect(key)
        }
    }
    private fun connect(value: String) {
        busy = true; status.text = "카카오 SDK 인증 중…"
        try {
            if(!installed) {
                val dir = java.io.File(filesDir,"kakao-navigation").apply { mkdirs() }
                KNSDK.install(application,dir.absolutePath)
                installed = true
            }
            val userId = prefs.getString("installation_id",null) ?: UUID.randomUUID().toString().also {
                prefs.edit().putString("installation_id",it).apply()
            }
            KNSDK.initializeWithAppKey(value,"0.9.1",userId) { error ->
                runOnUiThread {
                    busy = false
                    if(isFinishing || isDestroyed) return@runOnUiThread
                    if(error != null) status.text = "인증 실패 (${error.code}) · 패키지명, 키 해시, 앱 키를 확인하세요."
                    else {
                        authenticated = true
                        if(pendingSave) prefs.edit().putString("native_app_key",value).apply()
                        else prefs.edit().remove("native_app_key").apply()
                        syncLifecycle(); showHome()
                    }
                }
            }
        } catch(e: Exception) { fail("인증 초기화 실패",e) }
        catch(e: LinkageError) { fail("SDK 로딩 실패",e) }
    }
    private fun fail(label: String, e: Throwable? = null) {
        busy = false
        status.text = label + (e?.javaClass?.simpleName?.let { " ($it)" } ?: "")
    }
    private fun showHome() {
        layout("카카오 순정 UI")
        status.text = "카카오 인증 완료 · 정차 상태에서만 시험"
        val destination = EditText(this).apply { hint = "목적지 주소 또는 장소명"; setSingleLine(true) }
        root.addView(destination)
        button("목적지 검색") { search(destination.text.toString().trim()) }
        button("목적지 없이 순정 화면 열기") { showNavi(null) }
    }
    private fun search(query: String) {
        if(query.isBlank()) { status.text = "목적지를 입력하세요."; return }
        busy = true; status.text = "목적지 검색 중…"
        Thread {
            val results = try {
                Geocoder(this, Locale.KOREA).getFromLocationName(query,5)?.filter { it.hasLatitude() && it.hasLongitude() }.orEmpty()
            } catch(_: Exception) { emptyList() }
            runOnUiThread {
                busy = false
                if(isFinishing || isDestroyed || !foreground) return@runOnUiThread
                if(results.isEmpty()) { status.text = "검색 결과 없음 · 도로명 주소로 다시 검색하세요."; return@runOnUiThread }
                val labels = results.map { it.getAddressLine(0) ?: it.featureName ?: query }
                AlertDialog.Builder(this).setTitle("목적지 선택").setItems(labels.toTypedArray()) { _, i ->
                    val dest = results[i]
                    AlertDialog.Builder(this).setMessage(labels[i]).setNegativeButton("취소",null)
                        .setPositiveButton("경로 검색") { _, _ -> findStart { start -> createTrip(start,labels[i],dest.longitude,dest.latitude) } }.show()
                }.show()
            }
        }.start()
    }
    @SuppressLint("MissingPermission")
    private fun findStart(done: (Location) -> Unit) {
        if(!hasPermission()) { fail("정확한 위치 권한이 필요합니다."); return }
        busy = true; status.text = "출발 위치 수신 중…"
        fun usable(l: Location): Boolean = !l.isFromMockProvider && l.hasAccuracy() && l.accuracy <= 40f &&
            SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos in 0L..15_000_000_000L
        try {
            val cached = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            if(cached != null && usable(cached)) { done(cached); return }
            val callback = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if(listener !== this || !usable(location)) return
                    cancelLocation(); done(location)
                }
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            listener = callback
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, callback, Looper.getMainLooper())
            handler.postDelayed({
                if(listener === callback) { cancelLocation(); fail("GPS 위치를 받지 못했습니다. 실외에서 다시 시도하세요.") }
            }, 20000)
        } catch(e: Exception) { cancelLocation(); fail("GPS 시작 실패", e) }
    }
    private fun cancelLocation() {
        listener?.let { runCatching { locationManager.removeUpdates(it) } }; listener = null
    }
    private fun createTrip(start: Location, name: String, longitude: Double, latitude: Double) {
        if(!foreground || isDestroyed) { busy = false; return }
        status.text = "카카오 경로 검색 중…"
        try {
            val a = KNSDK.convertWGS84ToKATEC(start.longitude,start.latitude)
            val b = KNSDK.convertWGS84ToKATEC(longitude,latitude)
            val from = KNPOI("현재 위치",a.x.roundToInt(),a.y.roundToInt())
            val to = KNPOI(name,b.x.roundToInt(),b.y.roundToInt())
            KNSDK.makeTripWithStart(from,to,null) { error, trip ->
                runOnUiThread {
                    if(isDestroyed || !foreground) { busy = false; return@runOnUiThread }
                    if(error != null || trip == null) { fail("경로 생성 실패"); return@runOnUiThread }
                    trip.routeWithPriority(priority,avoid) { routeError, routes ->
                        runOnUiThread {
                            busy = false
                            if(isDestroyed || !foreground) return@runOnUiThread
                            if(routeError != null || routes.isNullOrEmpty()) fail("경로 검색 실패")
                            else showNavi(trip)
                        }
                    }
                }
            }
        } catch(e: Exception) { fail("경로 생성 실패",e) }
        catch(e: LinkageError) { fail("SDK 경로 생성 실패",e) }
    }
    private fun showNavi(trip: KNTrip?) {
        if(!hasPermission() || !foreground) return
        try {
            val g = KNSDK.sharedGuidance() ?: error("SDK guidance unavailable")
            val binding = StockNaviBinding.inflate(layoutInflater)
            setContentView(binding.root)
            val view = binding.stockNaviView
            naviView = view
            guide = g
            g.guideStateDelegate = this
            g.locationGuideDelegate = this
            g.routeGuideDelegate = this
            g.safetyGuideDelegate = this
            g.voiceGuideDelegate = this
            g.citsGuideDelegate = this
            g.useBackgroundUpdate = false
            syncLifecycle()
            view.initWithGuidance(g,trip,priority,avoid)
        } catch(e: Exception) { stopGuide(); showHome(); showNaviError(e) }
        catch(e: LinkageError) { stopGuide(); showHome(); showNaviError(e) }
    }
    private fun showNaviError(error: Throwable) {
        fail("순정 화면 열기 실패",error)
        val details = generateSequence(error) { it.cause }.take(8).joinToString("\n\n") {
            it.javaClass.name + ": " + (it.message ?: "")
        }
        AlertDialog.Builder(this).setTitle("지도 초기화 오류")
            .setMessage(details).setNeutralButton("오류 복사") { _, _ -> copy(details) }
            .setPositiveButton("닫기",null).show()
    }
    private fun stopGuide() {
        val g = guide ?: return
        guide = null
        naviView = null
        runCatching {
            g.guideStateDelegate = null
            g.locationGuideDelegate = null
            g.routeGuideDelegate = null
            g.safetyGuideDelegate = null
            g.voiceGuideDelegate = null
            g.citsGuideDelegate = null
            g.stop()
        }
    }
    private fun syncLifecycle() {
        if(!authenticated || !foreground) return
        if(!sdkForeground) { KNSDK.handleWillEnterForeground(); sdkForeground = true }
        if(resumed && !sdkActive) { KNSDK.handleDidBecomeActive(); sdkActive = true }
    }
    override fun onStart() { super.onStart(); foreground = true; syncLifecycle() }
    override fun onResume() { super.onResume(); resumed = true; syncLifecycle() }
    override fun onPause() {
        resumed = false
        if(sdkActive) { runCatching { KNSDK.handleWillResignActive() }; sdkActive = false }
        super.onPause()
    }
    override fun onStop() {
        foreground = false
        cancelLocation()
        busy = false
        if(naviView != null) { stopGuide(); showHome() }
        if(sdkForeground) { runCatching { KNSDK.handleDidEnterBackground() }; sdkForeground = false }
        super.onStop()
    }
    override fun onDestroy() { cancelLocation(); handler.removeCallbacksAndMessages(null); stopGuide(); super.onDestroy() }

    // Forward all guidance events to the official view, without custom positioning, voice, or graphics.
    override fun guidanceGuideStarted(guidance: KNGuidance) { naviView?.guidanceGuideStarted(guidance) }
    override fun guidanceGuideEnded(guidance: KNGuidance) { naviView?.guidanceGuideEnded(guidance,true) }
    override fun guidanceCheckingRouteChange(guidance: KNGuidance) { naviView?.guidanceCheckingRouteChange(guidance) }
    override fun guidanceRouteUnchanged(guidance: KNGuidance) { naviView?.guidanceRouteUnchanged(guidance) }
    override fun guidanceRouteUnchangedWithError(guidance: KNGuidance,error: KNError) { naviView?.guidanceRouteUnchangedWithError(guidance,error) }
    override fun guidanceOutOfRoute(guidance: KNGuidance) { naviView?.guidanceOutOfRoute(guidance) }
    override fun guidanceRouteChanged(guidance: KNGuidance,fromRoute: KNRoute,fromLocation: KNLocation,toRoute: KNRoute,toLocation: KNLocation,changeReason: KNGuideRouteChangeReason) { naviView?.guidanceRouteChanged(guidance) }
    override fun guidanceDidUpdateIndoorRoute(guidance: KNGuidance,route: KNRoute?) = Unit
    override fun guidanceDidUpdateRoutes(guidance: KNGuidance,routes: List<KNRoute>,multiRouteInfo: KNMultiRouteInfo?) { naviView?.guidanceDidUpdateRoutes(guidance,routes,multiRouteInfo) }
    override fun guidanceDidUpdateLocation(guidance: KNGuidance,locationGuide: KNGuide_Location) { naviView?.guidanceDidUpdateLocation(guidance,locationGuide) }
    override fun guidanceDidUpdateRouteGuide(guidance: KNGuidance,routeGuide: KNGuide_Route) { naviView?.guidanceDidUpdateRouteGuide(guidance,routeGuide) }
    override fun guidanceDidUpdateSafetyGuide(guidance: KNGuidance,safetyGuide: KNGuide_Safety?) { naviView?.guidanceDidUpdateSafetyGuide(guidance,safetyGuide) }
    override fun guidanceDidUpdateAroundSafeties(guidance: KNGuidance,safeties: List<KNSafety>?) { naviView?.guidanceDidUpdateAroundSafeties(guidance,safeties) }
    override fun shouldPlayVoiceGuide(guidance: KNGuidance,voiceGuide: KNGuide_Voice,newData: MutableList<ByteArray>): Boolean = naviView?.shouldPlayVoiceGuide(guidance,voiceGuide,newData) ?: false
    override fun willPlayVoiceGuide(guidance: KNGuidance,voiceGuide: KNGuide_Voice) { naviView?.willPlayVoiceGuide(guidance,voiceGuide) }
    override fun didFinishPlayVoiceGuide(guidance: KNGuidance,voiceGuide: KNGuide_Voice) { naviView?.didFinishPlayVoiceGuide(guidance,voiceGuide) }
    override fun didUpdateCitsGuide(guidance: KNGuidance,citsGuide: KNGuide_Cits) { naviView?.didUpdateCitsGuide(guidance,citsGuide) }
}
