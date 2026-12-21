package com.metatoriworld.metanavigation

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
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
import android.os.SystemClock
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import com.kakaomobility.knsdk.KNSDK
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

/** Credential is entered on the device. This screen only plans routes; it does not provide driving guidance. */
class KakaoActivity : Activity(), LocationListener {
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
        h.addView(txt("META NAV · v0.2.3",20f,fg,true),LinearLayout.LayoutParams(0,-2,1f))
        add(h)
        status=txt("",14f,mint,true).apply{background=background(panel)}
        add(status)
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
        add(txt("인증 및 지도 사용 시 카카오모빌리티에 지도 요청과 위치 정보가 전달될 수 있습니다. 실제 운전 안내는 이 테스트 버전에서 제공하지 않습니다.",12f,muted))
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
            KNSDK.initializeWithAppKey(value,"0.2.3",userId){error->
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
        KakaoDiagnostics.clear(this)
        finish()
    }
    @Deprecated("Deprecated in Java")
    override fun onBackPressed(){closeMap()}
    private fun showMap(){
        layout()
        ready=false;busy=false;followRequested=true
        status.text="v0.2.3 · 카카오 지도 로딩 중"
        val frame=FrameLayout(this)
        root.addView(frame,LinearLayout.LayoutParams(-1,0,1f).apply{bottomMargin=dp(8)})
        val controls=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        fun control(label:String,action:()->Unit){
            controls.addView(btn(label,false,action),LinearLayout.LayoutParams(0,dp(48),1f).apply{marginEnd=dp(4)})
        }
        control("내 위치"){
            if(!ready){status.text="지도 엔진 연결 대기 중";return@control}
            followRequested=true
            if(usableFix()!=null)centerOnFix() else startGps()
        }
        control("주소 검색"){searchDialog()}
        control("중심 경로"){planCenter()}
        add(controls)
        gpsStatus=txt("GPS: 대기 중",13f,muted)
        add(gpsStatus!!)
        add(btn("기본 지도 확인"){
            if(ready){
                followRequested=false
                showTestPoint()
            }else status.text="지도 엔진 연결 대기 중"
        })
        add(txt("기본 지도는 현재 위치와 무관한 지도 테스트 지점입니다. 실제 경로만 표시하며 음성·회전 안내는 없습니다.",12f,muted))
        try{
            phase("지도 뷰 생성")
            val view=layoutInflater.inflate(R.layout.kakao_map,frame,false) as KNMapView
            map=view
            frame.addView(view,FrameLayout.LayoutParams(-1,-1))
            val center=txt("+",28f,mint,true).apply{gravity=Gravity.CENTER;setShadowLayer(3f,0f,0f,bg)}
            frame.addView(center,FrameLayout.LayoutParams(dp(50),dp(50),Gravity.CENTER))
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
                        status.text="지도 엔진 연결 완료 · 기본 지도 확인"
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
            if(!ready&&!isFinishing&&!isDestroyed&&map===view&&status.text=="v0.2.3 · 카카오 지도 로딩 중"){
                status.text="지도 연결 지연 · 앱을 다시 실행하세요"
            }
        },15000L)
    }
    private fun moveTo(point:FloatPoint):Boolean{
        val view=map?:return false
        return try{
            phase("지도 카메라 이동 요청")
            val camera=KNMapCameraUpdate.targetTo(point).zoomTo(1f).tiltTo(0f)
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
            if(moveTo(point)){
                // Marker updates are deferred until the position/renderer contract is verified.
                status.text="내 위치 이동 요청 · 경로 탐색 테스트"
                followRequested=false
            }
        }catch(e:Exception){failure("현재 위치 표시 실패",e)}
        catch(e:LinkageError){failure("현재 위치 표시 실패",e)}
    }
    override fun onLocationChanged(location:Location){
        if(!fresh(location)||!location.hasAccuracy())return
        val previous=usableFix()
        if(previous==null||location.accuracy<=previous.accuracy||location.provider==previous.provider)fix=location
        val selected=usableFix()
        gpsStatus?.text=if(selected!=null)"GPS: 수신 완료 · 오차 약 ${selected.accuracy.roundToInt()}m" else "GPS: 정확도 개선 대기 · 약 ${location.accuracy.roundToInt()}m"
        if(ready&&followRequested&&selected!=null)centerOnFix()
    }
    override fun onProviderDisabled(provider:String){if(fix?.provider==provider)fix=null;gpsStatus?.text="GPS: 위치 제공자 변경 · $provider"}
    override fun onProviderEnabled(provider:String){if(ready)startGps()}
    @Deprecated("Deprecated in Android")
    override fun onStatusChanged(provider:String?,status:Int,extras:Bundle?)=Unit
    private fun planCenter(){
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
                                followRequested=false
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
        busy=true;status.text="카카오 추천 경로 탐색 중…"
        val pos=KNSDK.convertWGS84ToKATEC(f.longitude,f.latitude)
        val start=KNPOI("현재 위치",pos.x.roundToInt(),pos.y.roundToInt())
        val goal=KNPOI(name,x,y)
        try{
            KNSDK.makeTripWithStart(start,goal,null){error,trip->
                if(error!=null||trip==null){
                    runOnUiThread{busy=false;status.text="경로 요청 실패"}
                }else{
                    trip.routeWithPriority(KNRoutePriority.KNRoutePriority_Recommand,0){routeError,routes->
                        runOnUiThread{
                            busy=false
                            if(isFinishing||isDestroyed)return@runOnUiThread
                            val route=routes?.firstOrNull()
                            if(routeError!=null||route==null){
                                status.text="경로를 찾지 못했습니다"
                            }else{
                                map?.setRoute(route)
                                status.text=String.format(Locale.KOREA,"%s · %.1f km · 약 %d분 · 주행 안내 없음",name,route.totalDist/1000f,(route.totalTime+59)/60)
                            }
                        }
                    }
                }
            }
        }catch(e:Exception){busy=false;status.text="경로 요청 실패"}
    }
    override fun onStart(){
        super.onStart();foreground=true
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
        manager.removeUpdates(this);fix=null
        gpsStatus?.text="GPS: 일시 중지"
        if(authenticated&&map!=null&&!isFinishing)sdkAction("지도 백그라운드 전환"){KNSDK.handleDidEnterBackground()}
        else if(authenticated&&map!=null)try{KNSDK.handleDidEnterBackground()}catch(_:Exception){}catch(_:LinkageError){}
        super.onStop()
    }
}
