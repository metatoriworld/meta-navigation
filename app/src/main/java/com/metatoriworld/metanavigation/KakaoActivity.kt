package com.metatoriworld.metanavigation

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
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
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.OnBackPressedCallback
import com.kakaomobility.knsdk.KNSDK
import com.kakaomobility.knsdk.KNSearchReqType
import com.kakaomobility.knsdk.common.objects.KNSearchPOI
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
import com.kakaomobility.knsdk.ui.view.*
import java.util.Date
import com.metatoriworld.metanavigation.databinding.StockNaviBinding
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

/** Standalone stock SDK test. The only custom UI is setup and destination selection. */
class KakaoActivity : AppCompatActivity(), KNGuidance_GuideStateDelegate,
    KNGuidance_LocationGuideDelegate, KNGuidance_RouteGuideDelegate,
    KNGuidance_SafetyGuideDelegate, KNGuidance_VoiceGuideDelegate, KNGuidance_CitsGuideDelegate, KNNaviView_GuideStateDelegate {
    companion object {
        private var installed = false
        private var authenticated = false
    }
    private val prefs by lazy { getSharedPreferences("kakao_settings", MODE_PRIVATE) }
    private val handler = Handler(Looper.getMainLooper())
    private val locationManager by lazy { getSystemService(LOCATION_SERVICE) as LocationManager }
    private var priority = KNRoutePriority.KNRoutePriority_Recommand
    private val routeOptions = arrayOf(
        KNRoutePriority.KNRoutePriority_Recommand,
        KNRoutePriority.KNRoutePriority_Time,
        KNRoutePriority.KNRoutePriority_Distance
    )
    private val routeLabels = arrayOf("추천 경로", "시간 우선", "거리 우선")
    private val avoid = KNRouteAvoidOption.KNRouteAvoidOption_None.value.toInt()
    private var naviView: KNNaviView? = null
    private var guide: KNGuidance? = null
    private var sdkForeground = false
    private var sdkActive = false
    @Volatile private var foreground = false
    @Volatile private var resumed = false
    private var busy = false
    private var pendingKey: String? = null
    private var pendingSave = false
    private var listener: LocationListener? = null
    private var latestLocation: Location? = null
    private var startWaiter: ((Location) -> Unit)? = null
    private var requestId = 0L
    private var routeDialog: AlertDialog? = null
    private data class SavedSession(val mode: String, val name: String = "", val lon: Double = 0.0,
        val lat: Double = 0.0, val option: Int = 0)
    private var restoreAttempted = false
    private var reconnectAttempted = false
    @Volatile private var backgroundEnded = false
    private var authenticating = false
    private var compactHeader: CompactHeader? = null
    private fun trace(event: String) {
        val last = prefs.getString("session_diagnostics", "").orEmpty()
        prefs.edit().putString("session_diagnostics", (last + "\n" + SystemClock.elapsedRealtime() / 1000 + " " + event).takeLast(1800)).apply()
    }
    private fun saveSession(s: SavedSession) {
        prefs.edit().putString("guide_mode", s.mode).putString("guide_name", s.name)
            .putString("guide_lon", s.lon.toString()).putString("guide_lat", s.lat.toString())
            .putInt("guide_option", s.option).putLong("guide_saved_at", System.currentTimeMillis()).commit()
    }
    private fun clearSession() {
        prefs.edit().remove("guide_mode").remove("guide_name").remove("guide_lon").remove("guide_lat")
            .remove("guide_option").remove("guide_saved_at").commit()
    }
    private fun savedSession(): SavedSession? {
        val mode = prefs.getString("guide_mode", null) ?: return null
        val age = System.currentTimeMillis() - prefs.getLong("guide_saved_at", 0)
        if (age !in 0L..21_600_000L) { clearSession(); return null }
        if (mode == "safety") return SavedSession(mode)
        if (mode != "route") { clearSession(); return null }
        val lon = prefs.getString("guide_lon", null)?.toDoubleOrNull()
        val lat = prefs.getString("guide_lat", null)?.toDoubleOrNull()
        if (lon == null || lat == null || lon !in -180.0..180.0 || lat !in -90.0..90.0) {
            clearSession(); return null
        }
        return SavedSession(mode, prefs.getString("guide_name", "이전 목적지").orEmpty(),
            lon, lat, prefs.getInt("guide_option", 0).coerceIn(0,routeOptions.lastIndex))
    }
    private fun resumeSavedSession(manual: Boolean = false) {
        if (isFinishing || isDestroyed || !resumed || !foreground || !authenticated || !hasPermission() ||
            busy || authenticating || naviView != null || (!manual && restoreAttempted)) return
        val s = savedSession() ?: return
        restoreAttempted = true
        trace("restore " + s.mode)
        priority = routeOptions[s.option]
        if (s.mode == "safety") {
            showNavi(null,s)
            return
        }
        findStart { start ->
            val result = FloatArray(1)
            Location.distanceBetween(start.latitude,start.longitude,s.lat,s.lon,result)
            if (!manual && result[0] <= 50f) {
                busy = false
                status.text = "이전 목적지 인근입니다. 계속 안내하려면 이전 안내 이어가기를 선택하세요."
                return@findStart
            }
            createTrip(start,s.name,s.lon,s.lat,true)
        }
    }
    private fun recoverOnResume() {
        if (!foreground || !resumed || isFinishing || isDestroyed) return
        if (backgroundEnded) {
            backgroundEnded = false
            trace("rebuild ended background guide")
            stopGuide(false)
            if (authenticated) showHome()
        }
        if (!authenticated && !reconnectAttempted && !authenticating && savedSession() != null && hasPermission()) {
            val key = prefs.getString("native_app_key", "").orEmpty()
            if (key.isNotBlank()) {
                reconnectAttempted = true
                pendingSave = true
                connect(key)
                return
            }
        }
        resumeSavedSession()
    }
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
        trace("create savedInstance=" + (savedInstanceState != null) + " savedGuide=" + (savedSession() != null))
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
        if (authenticating) return
        authenticating = true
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
            KNSDK.initializeWithAppKey(value,"0.9.4",userId) { error ->
                runOnUiThread {
                    busy = false
                    authenticating = false
                    if(isFinishing || isDestroyed) return@runOnUiThread
                    if(error != null) status.text = "인증 실패 (${error.code}) · 패키지명, 키 해시, 앱 키를 확인하세요."
                    else {
                        authenticated = true
                        if(pendingSave) prefs.edit().putString("native_app_key",value).apply()
                        else prefs.edit().remove("native_app_key").apply()
                        syncLifecycle(); showHome()
                        handler.post { recoverOnResume() }
                    }
                }
            }
        } catch(e: Exception) { authenticating = false; fail("인증 초기화 실패",e) }
        catch(e: LinkageError) { authenticating = false; fail("SDK 로딩 실패",e) }
    }
    private fun fail(label: String, e: Throwable? = null) {
        busy = false
        status.text = label + (e?.javaClass?.simpleName?.let { " ($it)" } ?: "")
    }
    private fun showHome() {
        layout("META NAV · v0.9.4")
        status.text = "카카오 인증 완료 · 정차 상태에서만 시험"
        if(savedSession() != null) {
            button("이전 안내 이어가기") { resumeSavedSession(true) }
            button("이전 안내 종료") { clearSession(); restoreAttempted = true; showHome() }
        }
        val destination = EditText(this).apply {
            hint = "목적지 주소 또는 장소명"
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
        root.addView(destination)
        val options = Spinner(this).apply {
            adapter = ArrayAdapter(this@KakaoActivity, android.R.layout.simple_spinner_dropdown_item, routeLabels)
            setSelection(routeOptions.indexOf(priority).coerceAtLeast(0))
        }
        root.addView(options)
        val submitSearch = {
            priority = routeOptions[options.selectedItemPosition.coerceIn(0, routeOptions.lastIndex)]
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(destination.windowToken,0)
            search(destination.text.toString().trim())
        }
        button("목적지 검색", submitSearch)
        destination.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                if (!busy) submitSearch()
                else Toast.makeText(this,"검색 중입니다.",Toast.LENGTH_SHORT).show()
                true
            } else false
        }
        button("안전운전 시작 · 목적지 없이 지도") { showNavi(null) }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            button("안내 유지 알림 허용") { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 202) }
        }
        note("카카오 SDK 주소·장소명 검색 · 정확한 출발 위치 확인 후 경로 탐색")
        button("안내 복귀 진단 복사") { copy(prefs.getString("session_diagnostics", "진단 없음").orEmpty()) }
        warmLocation()
    }
    private data class DestinationResult(val name: String, val address: String, val lon: Double, val lat: Double) {
        val label: String get() = if (address.isBlank() || address == name) name else name + "\n" + address
        fun valid() = lon.isFinite() && lat.isFinite() && lon in -180.0..180.0 &&
            lat in -90.0..90.0 && (lon != 0.0 || lat != 0.0)
    }

    // Position is only used to rank nearby search results; fresh GPS remains mandatory for routing.
    @SuppressLint("MissingPermission")
    private fun searchLocation(): Location? {
        fun suitable(l: Location) = !l.isFromMockProvider && l.hasAccuracy() &&
            l.accuracy in 0f..1000f && SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos in 0L..300_000_000_000L
        if (!hasPermission()) return null
        return try {
            (listOfNotNull(latestLocation) + locationManager.allProviders.mapNotNull {
                runCatching { locationManager.getLastKnownLocation(it) }.getOrNull()
            }).filter { suitable(it) }.maxByOrNull { it.elapsedRealtimeNanos }
        } catch (_: Exception) { null }
    }

    private fun sdkDestination(poi: KNSearchPOI, query: String): DestinationResult? {
        return try {
            val point = poi.pos ?: return null
            val wgs = KNSDK.convertKATECToWGS84(point.x,point.y) ?: return null
            val name = poi.name.orEmpty().ifBlank { query }
            val address = poi.rnAddress.orEmpty().ifBlank { poi.address.orEmpty() }
            DestinationResult(name,address,wgs.x,wgs.y).takeIf { it.valid() }
        } catch (_: Exception) { null }
    }

    private fun presentSearchResults(results: List<DestinationResult>, source: String, id: Long) {
        if(isFinishing || isDestroyed || !foreground || requestId != id || !busy) return
        busy = false
        val choices = results.filter { it.valid() }.distinctBy { Triple(it.name,it.lon,it.lat) }.take(30)
        if (choices.isEmpty()) {
            status.text = "검색 결과 없음 · 장소명 또는 도로명 주소를 확인하세요."
            return
        }
        status.text = source + " · " + choices.size + "개 결과"
        trace("search results " + choices.size)
        routeDialog = AlertDialog.Builder(this).setTitle("목적지 선택")
            .setItems(choices.map { it.label }.toTypedArray()) { _, i ->
                val dest = choices[i]
                routeDialog = AlertDialog.Builder(this).setMessage(dest.label).setNegativeButton("취소",null)
                    .setPositiveButton("경로 검색") { _, _ ->
                        if (foreground && requestId == id) findStart { start ->
                            createTrip(start,dest.name,dest.lon,dest.lat)
                        }
                    }.show()
            }.show()
    }

    private fun search(query: String) {
        if(query.isBlank()) { status.text = "목적지를 입력하세요."; return }
        if(!authenticated || !foreground || busy) return
        val id = ++requestId
        val keyword = java.text.Normalizer.normalize(query,java.text.Normalizer.Form.NFC)
        busy = true
        status.text = "카카오 주소·장소명 검색 중…"
        trace("search sdk requested")
        var fallbackStarted = false
        fun pending() = !isFinishing && !isDestroyed && foreground && requestId == id && busy

        // The system address service remains an explicitly labeled fallback, not the primary search.
        fun fallback(reason: String) {
            if(!pending() || fallbackStarted) return
            fallbackStarted = true
            trace("search fallback " + reason)
            status.text = "카카오 검색 " + reason + " · 기기 주소 검색 중…"
            Thread {
                var failure = ""
                val results = try {
                    Geocoder(this, Locale.KOREA).getFromLocationName(keyword,10).orEmpty()
                        .filter { it.hasLatitude() && it.hasLongitude() }
                        .map {
                            val addr = it.getAddressLine(0).orEmpty()
                            DestinationResult(it.featureName.orEmpty().ifBlank { addr.ifBlank { keyword } },
                                addr,it.longitude,it.latitude)
                        }.filter { it.valid() }
                } catch(e: Exception) {
                    failure = e.javaClass.simpleName
                    emptyList()
                }
                runOnUiThread {
                    if(!pending()) return@runOnUiThread
                    if(results.isNotEmpty()) presentSearchResults(results,"기기 주소 검색 (보조)",id)
                    else {
                        busy = false
                        status.text = "카카오 검색 " + reason +
                            if(failure.isBlank()) " · 주소 검색 결과 없음" else " · 기기 검색 실패 (" + failure + ")"
                        trace("search no results " + failure)
                    }
                }
            }.start()
            handler.postDelayed({
                if(pending() && fallbackStarted) {
                    requestId++
                    busy = false
                    status.text = "검색 응답 시간 초과 · 인터넷 연결 확인 후 다시 검색하세요."
                    trace("search fallback timeout")
                }
            }, 12000)
        }
        try {
            val near = searchLocation()?.let { KNSDK.convertWGS84ToKATEC(it.longitude,it.latitude) }
            // No fabricated location: zero coordinates request search without a known nearby bias.
            KNSDK.reqSearch(keyword,1,20,KNSearchReqType.KNSearchReqType_1,
                near?.x?.roundToInt() ?: 0, near?.y?.roundToInt() ?: 0) { error,result ->
                runOnUiThread {
                    if(!pending() || fallbackStarted) return@runOnUiThread
                    if(error != null) { fallback("실패 (" + error.code + ")"); return@runOnUiThread }
                    try {
                        val places = result?.placeResult?.poiList.orEmpty().filterNotNull().mapNotNull { sdkDestination(it,keyword) }
                        val addresses = result?.addressResult?.poiList.orEmpty().filterNotNull().mapNotNull { sdkDestination(it,keyword) }
                        val choices = places + addresses
                        if(choices.isEmpty()) fallback("결과 없음")
                        else presentSearchResults(choices,"카카오 검색",id)
                    } catch(e: Exception) { fallback("결과 처리 실패 (" + e.javaClass.simpleName + ")") }
                    catch(e: LinkageError) { fallback("결과 처리 오류 (" + e.javaClass.simpleName + ")") }
                }
            }
        } catch(e: Exception) { fallback("요청 실패 (" + e.javaClass.simpleName + ")") }
        catch(e: LinkageError) { fallback("SDK 오류 (" + e.javaClass.simpleName + ")") }
        handler.postDelayed({ if(pending() && !fallbackStarted) fallback("응답 시간 초과") }, 12000)
    }
    private fun usable(l: Location): Boolean =
        !l.isFromMockProvider && l.hasAccuracy() && l.accuracy in 0f..40f &&
            SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos in 0L..15_000_000_000L

    // Warm GPS only on the visible destination screen; the official SDK owns guidance GPS.
    @SuppressLint("MissingPermission")
    private fun warmLocation() {
        if (!authenticated || !foreground || naviView != null || !hasPermission() || listener != null) return
        try {
            val providers = listOf(LocationManager.GPS_PROVIDER, "fused").filter {
                it in locationManager.allProviders && locationManager.isProviderEnabled(it)
            }
            if (providers.isEmpty()) return
            latestLocation = providers.mapNotNull { locationManager.getLastKnownLocation(it) }
                .filter { usable(it) }.maxByOrNull { it.elapsedRealtimeNanos }
            val callback = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (listener !== this || !foreground || !usable(location)) return
                    latestLocation = location
                    val ready = startWaiter
                    if (ready != null) {
                        startWaiter = null
                        ready(location)
                    }
                }
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            listener = callback
            providers.forEach { locationManager.requestLocationUpdates(it, 1000L, 0f, callback, Looper.getMainLooper()) }
        } catch(e: Exception) { cancelLocation() }
    }

    private fun findStart(done: (Location) -> Unit) {
        if(!hasPermission()) { fail("정확한 위치 권한이 필요합니다."); return }
        val id = ++requestId
        busy = true; status.text = "정확한 출발 위치 수신 중…"
        warmLocation()
        val cached = latestLocation
        if (cached != null && usable(cached)) { done(cached); return }
        if (listener == null) { fail("위치 서비스가 꺼져 있거나 GPS를 사용할 수 없습니다."); return }
        startWaiter = done
        routeDialog = AlertDialog.Builder(this).setTitle("출발 위치 수신 중")
            .setMessage("정확한 위치가 확인되면 경로를 검색합니다.")
            .setNegativeButton("취소") { _, _ -> requestId++; startWaiter = null; busy = false; status.text = "경로 검색 취소" }
            .setCancelable(false).show()
        val wait = startWaiter
        startWaiter = { location ->
            routeDialog?.dismiss(); routeDialog = null
            wait?.invoke(location)
        }
        handler.postDelayed({
            if (requestId == id && startWaiter != null) {
                startWaiter = null
                routeDialog?.dismiss(); routeDialog = null
                fail("GPS 위치를 받지 못했습니다. 실외에서 다시 시도하세요.")
            }
        }, 30000)
    }
    private fun cancelLocation() {
        listener?.let { runCatching { locationManager.removeUpdates(it) } }
        listener = null
        latestLocation = null
        startWaiter = null
    }
    private fun createTrip(start: Location, name: String, longitude: Double, latitude: Double, restoring: Boolean = false) {
        if(!foreground || isDestroyed) { busy = false; return }
        val id = requestId
        val selectedPriority = priority
        status.text = "카카오 경로 검색 중…"
        try {
            val a = KNSDK.convertWGS84ToKATEC(start.longitude,start.latitude)
            val b = KNSDK.convertWGS84ToKATEC(longitude,latitude)
            val from = KNPOI("현재 위치",a.x.roundToInt(),a.y.roundToInt())
            val to = KNPOI(name,b.x.roundToInt(),b.y.roundToInt())
            KNSDK.makeTripWithStart(from,to,null) { error, trip ->
                runOnUiThread {
                    if(isDestroyed || !foreground || requestId != id) return@runOnUiThread
                    if(error != null || trip == null) { fail("경로 생성 실패" + (error?.code?.let { " ($it)" } ?: "")); return@runOnUiThread }
                    trip.routeWithPriority(selectedPriority,avoid) { routeError, routes ->
                        runOnUiThread {
                            if(isDestroyed || !foreground || requestId != id) return@runOnUiThread
                            busy = false
                            if(routeError != null || routes.isNullOrEmpty()) fail("경로 검색 실패" + (routeError?.code?.let { " ($it)" } ?: ""))
                            else {
                                val session = SavedSession("route",name,longitude,latitude,
                                    routeOptions.indexOf(selectedPriority).coerceAtLeast(0))
                                if (restoring) {
                                    trace("restore route ready")
                                    showNavi(trip,session)
                                    return@runOnUiThread
                                }
                                val route = routes.first()
                                val minutes = (route.totalTime.toLong().coerceAtLeast(0) + 59) / 60
                                val arrival = android.text.format.DateFormat.getTimeFormat(this@KakaoActivity)
                                    .format(Date(System.currentTimeMillis() + route.totalTime.toLong().coerceAtLeast(0) * 1000))
                                val distance = String.format(Locale.KOREA, "%.1f km", route.totalDist / 1000.0)
                                status.text = "카카오 SDK 경로 검색 완료"
                                routeDialog = AlertDialog.Builder(this@KakaoActivity).setTitle("경로 확인")
                                    .setMessage(name + "\n" + routeLabels[routeOptions.indexOf(selectedPriority).coerceAtLeast(0)] +
                                        " · " + distance + " · 약 " + minutes + "분\n예상 도착 " + arrival +
                                        "\n교통 상황에 따라 달라질 수 있습니다.")
                                    .setNegativeButton("취소", null)
                                    .setPositiveButton("안내 시작") { _, _ ->
                                        if (foreground && requestId == id) showNavi(trip,session)
                                    }.show()
                            }
                        }
                    }
                }
            }
        } catch(e: Exception) { fail("경로 생성 실패",e) }
        catch(e: LinkageError) { fail("SDK 경로 생성 실패",e) }
        handler.postDelayed({
            if (requestId == id && busy && naviView == null && foreground) {
                requestId++
                busy = false
                status.text = "경로 탐색 응답 시간 초과 · 다시 검색하세요."
                trace("route timeout")
            }
        }, 25000)
    }
    private fun showNavi(trip: KNTrip?, session: SavedSession = SavedSession("safety")) {
        if(!hasPermission() || !foreground || naviView != null) return
        cancelLocation()
        requestId++
        saveSession(session)
        backgroundEnded = false
        trace("open " + session.mode)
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
            g.useBackgroundUpdate = true
            view.guideStateDelegate = this
            // Use the public SDK direction component and Android layout APIs only.
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, true)
            syncLifecycle()
            view.initWithGuidance(g,trip,priority,avoid)
            compactHeader = CompactHeader(view).also { it.attach() }
            try {
                startForegroundService(Intent(this, NavigationSessionService::class.java))
            } catch (e: Exception) {
                Toast.makeText(this,"백그라운드 위치 유지 실패 · 앱을 열린 상태로 사용하세요.",Toast.LENGTH_LONG).show()
            }
        } catch(e: Exception) { trace("open failed " + e.javaClass.simpleName); stopGuide(false); showHome(); showNaviError(e) }
        catch(e: LinkageError) { trace("open linkage failed"); stopGuide(false); showHome(); showNaviError(e) }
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
    private fun stopGuide(clear: Boolean = true) {
        if (clear) clearSession()
        compactHeader?.detach()
        compactHeader = null
        stopService(Intent(this, NavigationSessionService::class.java))
        val g = guide
        naviView?.guideStateDelegate = null
        guide = null
        naviView = null
        if (g == null) return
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
    override fun onStart() { super.onStart(); foreground = true; syncLifecycle(); warmLocation() }
    override fun onResume() {
        super.onResume()
        resumed = true
        trace("resume guide=" + (naviView != null))
        syncLifecycle()
        handler.post { recoverOnResume() }
    }
    override fun onPause() {
        resumed = false
        if(sdkActive) { runCatching { KNSDK.handleWillResignActive() }; sdkActive = false }
        super.onPause()
    }
    override fun onStop() {
        foreground = false
        restoreAttempted = false
        trace("stop guide=" + (naviView != null))
        if (naviView != null) savedSession()?.let { saveSession(it) }
        cancelLocation()
        requestId++
        routeDialog?.dismiss(); routeDialog = null
        if (busy && naviView == null && authenticated && ::status.isInitialized) status.text = "화면 복귀 후 다시 검색하세요."
        busy = authenticating
        // Do not stop a live guidance session simply because another app becomes visible.
        if(sdkForeground) { runCatching { KNSDK.handleDidEnterBackground() }; sdkForeground = false }
        super.onStop()
    }
    override fun onDestroy() {
        cancelLocation()
        routeDialog?.dismiss(); routeDialog = null
        handler.removeCallbacksAndMessages(null)
        trace("destroy finishing=" + isFinishing)
        stopGuide(isFinishing)
        super.onDestroy()
    }

    override fun naviViewGuideState(state: KNGuideState) = Unit
    override fun naviViewGuideEnded() {
        // Let the SDK finish its UI callback before removing the view.
        val endedView = naviView
        val inBackground = !resumed || !foreground
        handler.post {
            if (endedView != null && naviView === endedView && !isFinishing && !isDestroyed) {
                trace("view ended background=" + inBackground)
                if(inBackground) {
                    backgroundEnded = true
                    if(resumed && foreground) recoverOnResume()
                } else {
                    backgroundEnded = false
                    stopGuide()
                    showHome()
                }
            }
        }
    }

    // Forward all guidance events to the official view, without custom positioning, voice, or graphics.
    override fun guidanceGuideStarted(guidance: KNGuidance) { naviView?.guidanceGuideStarted(guidance) }
    override fun guidanceGuideEnded(guidance: KNGuidance) {
        val inBackground = !resumed || !foreground
        handler.post {
            if (guide !== guidance) return@post
            trace("sdk ended background=" + inBackground)
            if(inBackground) {
                backgroundEnded = true
                if(resumed && foreground) recoverOnResume()
            } else {
                clearSession()
                stopService(Intent(this, NavigationSessionService::class.java))
                naviView?.guidanceGuideEnded(guidance,true)
            }
        }
    }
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
