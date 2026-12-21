package com.metatoriworld.metanavigation

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : Activity(), LocationListener {
    private val handler = Handler(Looper.getMainLooper())
    private val preview = PreviewEngine()
    private lateinit var locationManager: LocationManager
    private var dark = true
    private var gpsMode = false
    private var car = false
    private var lastFix: Location? = null
    private var destination = "목적지를 입력하세요"
    private var gpsMessage = "GPS 대기"
    private lateinit var root: LinearLayout
    private lateinit var map: RoadPreview
    private lateinit var speed: TextView
    private lateinit var status: TextView
    private lateinit var direction: TextView
    private lateinit var distance: TextView
    private lateinit var info: TextView
    private lateinit var primary: Button
    private var fg = 0
    private var fgMuted = 0
    private var bg = 0
    private var surface = 0
    private val accent = Color.rgb(65,226,188)
    private val tick = object : Runnable {
        override fun run() {
            if (!gpsMode) preview.tick()
            update()
            handler.postDelayed(this,1000)
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        dark = prefs.getBoolean("dark",true)
        car = prefs.getBoolean("car",false)
        KakaoDiagnostics.installHandler(this)
        build()
    }
    override fun onResume(){
        super.onResume()
        val interrupted=KakaoDiagnostics.last(this)
        if(interrupted!=null){
            KakaoDiagnostics.clear(this)
            AlertDialog.Builder(this)
                .setTitle("이전 지도 연결이 중단됨")
                .setMessage("마지막 단계: $interrupted\n앱 키나 위치는 저장하지 않았습니다. 이 창을 캡처해 확인해 주세요.")
                .setPositiveButton("확인",null).show()
        }
    }
    override fun onStart() {
        super.onStart()
        if (gpsMode && hasLocation()) startGps()
        handler.removeCallbacks(tick)
        handler.post(tick)
    }
    override fun onStop() {
        handler.removeCallbacks(tick)
        stopGps()
        preview.stop()
        super.onStop()
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        build()
    }
    private fun d(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
    private fun rounded(color: Int, radius: Int = 18): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius=d(radius).toFloat() }
    private fun label(s: String, size: Float, color: Int=fg, bold: Boolean=false): TextView =
        TextView(this).apply {
            text=s; textSize=size; setTextColor(color)
            if(bold) typeface=Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity=Gravity.CENTER_VERTICAL
        }
    private fun row(): LinearLayout = LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
    private fun column(): LinearLayout = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
    private fun pad(view: View, n: Int) = view.setPadding(d(n),d(n),d(n),d(n))
    private fun button(s: String, emphasized: Boolean=false, action: () -> Unit): Button =
        Button(this).apply {
            text=s; textSize=13f; isAllCaps=false
            setTextColor(if(emphasized) Color.rgb(9,35,31) else fg)
            background=rounded(if(emphasized) accent else surface,14)
            minHeight=d(48); minimumHeight=d(48)
            setPadding(d(10),d(8),d(10),d(8))
            setOnClickListener { action() }
        }
    private fun space(parent: LinearLayout, amount: Int=10) { parent.addView(View(this), LinearLayout.LayoutParams(if(parent.orientation==LinearLayout.HORIZONTAL) d(amount) else 1,if(parent.orientation==LinearLayout.VERTICAL) d(amount) else 1)) }
    private fun weighted(parent: LinearLayout, view: View) {
        parent.addView(view,if(parent.orientation==LinearLayout.HORIZONTAL) LinearLayout.LayoutParams(0,-1,1f) else LinearLayout.LayoutParams(-1,0,1f))
    }
    private fun build() {
        bg=Color.parseColor(if(dark) "#101720" else "#EAF0F3")
        surface=Color.parseColor(if(dark) "#1C2834" else "#FFFFFF")
        fg=Color.parseColor(if(dark) "#F0F5F8" else "#16232F")
        fgMuted=Color.parseColor(if(dark) "#A0ADB9" else "#526579")
        window.statusBarColor=bg; window.navigationBarColor=bg
        window.decorView.systemUiVisibility=if(dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        root=column().apply { setBackgroundColor(bg); pad(this,12) }
        setContentView(root)

        val header=row()
        header.addView(label("META NAV 0.2.3",22f,fg,true),LinearLayout.LayoutParams(0,d(44),1f))
        header.addView(button(if(dark) "☀ 주간" else "☾ 야간") { dark=!dark; save(); build() },LinearLayout.LayoutParams(d(90),d(42)))
        root.addView(header)
        space(root,8)
        status=label("",13f,if(dark) accent else Color.rgb(0,104,86),true).apply {
            background=rounded(surface,12); setPadding(d(12),d(7),d(12),d(7))
        }
        root.addView(status,LinearLayout.LayoutParams(-1,-2))
        space(root,10)

        val wide=resources.configuration.screenWidthDp>=600 && resources.configuration.screenWidthDp > resources.configuration.screenHeightDp
        val body=if(wide) row() else column()
        root.addView(body,LinearLayout.LayoutParams(-1,0,1f))
        val mapFrame=FrameLayout(this).apply { background=rounded(surface,20); clipToOutline=true }
        map=RoadPreview(this,dark,car)
        mapFrame.addView(map,FrameLayout.LayoutParams(-1,-1))
        speed=label("—",40f,Color.WHITE,true).apply {
            gravity=Gravity.CENTER
            background=rounded(Color.rgb(20,30,42),18)
        }
        val speedBox=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            background=rounded(Color.rgb(20,30,42),18)
            gravity=Gravity.CENTER
            setPadding(d(12),d(5),d(12),d(7))
            addView(speed,LinearLayout.LayoutParams(d(82),d(55)))
            addView(label("km/h",12f,Color.LTGRAY).apply{gravity=Gravity.CENTER})
        }
        mapFrame.addView(speedBox,FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM or Gravity.START).apply{setMargins(d(10),d(10),d(10),d(10))})
        val modeTag=label(if(gpsMode)"GPS 계기판" else "가상 지도",12f,Color.WHITE,true).apply {
            gravity=Gravity.CENTER; background=rounded(Color.rgb(20,30,42),10); pad(this,7)
        }
        mapFrame.addView(modeTag,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.START).apply{setMargins(d(10),d(10),d(10),d(10))})
        weighted(body,mapFrame)
        space(body,10)

        val panel=column().apply { background=rounded(surface,20); pad(this,14) }
        if(wide) body.addView(panel,LinearLayout.LayoutParams(d(300),-1)) else body.addView(panel,LinearLayout.LayoutParams(-1,-2))
        direction=label("",21f,fg,true); panel.addView(direction)
        distance=label("",14f,fgMuted); panel.addView(distance)
        space(panel,8)
        info=label("",14f,fg); panel.addView(info)
        space(panel,10)
        val controls=row()
        controls.addView(button("목적지 설정") { setDestination() },LinearLayout.LayoutParams(0,d(48),1f))
        space(controls,8)
        controls.addView(button("차량 아이콘") { car=!car; save(); map.car=car; map.invalidate() },LinearLayout.LayoutParams(0,d(48),1f))
        panel.addView(controls)
        space(panel,8)
        primary=button("",true){ primaryAction() }
        panel.addView(primary,LinearLayout.LayoutParams(-1,d(52)))

        space(root,10)
        val bottom=row()
        bottom.addView(button(if(!gpsMode) "● 미리보기" else "미리보기",!gpsMode) { switchMode(false) },LinearLayout.LayoutParams(0,d(48),1f))
        space(bottom,8)
        bottom.addView(button(if(gpsMode)"● 실제 GPS" else "실제 GPS",gpsMode) { switchMode(true) },LinearLayout.LayoutParams(0,d(48),1f))
        root.addView(bottom)
        space(root,8)
        root.addView(button("카카오 실제 지도 연결") {
            KakaoDiagnostics.record(this,"지도 연결 화면 실행")
            try{startActivity(Intent(this,KakaoActivity::class.java))}
            catch(e:Exception){
                KakaoDiagnostics.clear(this)
                AlertDialog.Builder(this).setTitle("지도 연결 실패").setMessage(e.javaClass.simpleName).setPositiveButton("확인",null).show()
            }catch(e:LinkageError){
                KakaoDiagnostics.clear(this)
                AlertDialog.Builder(this).setTitle("지도 SDK 로딩 실패").setMessage(e.javaClass.simpleName).setPositiveButton("확인",null).show()
            }
        },LinearLayout.LayoutParams(-1,d(48)))
        update()
    }
    private fun setDestination() {
        if(gpsMode) { Toast.makeText(this,"현재 버전은 실제 길찾기를 지원하지 않습니다.",Toast.LENGTH_LONG).show(); return }
        val input=EditText(this).apply {
            hint="예: 집, 회사";
            if(destination!="목적지를 입력하세요") setText(destination)
            maxLines=1
        }
        AlertDialog.Builder(this).setTitle("모의 목적지").setMessage("미리보기에 표시할 이름입니다. 실제 길찾기는 하지 않습니다.")
            .setView(input).setPositiveButton("저장") { _,_ ->
                val value=input.text.toString().trim()
                if(value.isNotEmpty()) { destination=value.take(80); preview.stop(); update() }
            }.setNegativeButton("취소",null).show()
    }
    private fun primaryAction() {
        if(gpsMode) {
            if(hasLocation()) { startGps(); update() } else requestLocation()
            return
        }
        if(preview.snapshot()!=null) preview.stop()
        else if(destination=="목적지를 입력하세요") { setDestination(); return }
        else preview.start(destination)
        update()
    }
    private fun switchMode(newGps: Boolean) {
        if(gpsMode==newGps) return
        preview.stop(); gpsMode=newGps
        if(newGps) { if(hasLocation()) startGps() else requestLocation() } else stopGps()
        build()
    }
    private fun save() {
        getSharedPreferences("settings",MODE_PRIVATE).edit().putBoolean("dark",dark).putBoolean("car",car).apply()
    }
    private fun hasLocation() = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
    private fun requestLocation() {
        requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION),100)
    }
    override fun onRequestPermissionsResult(requestCode:Int, permissions:Array<out String>, grantResults:IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==100 && gpsMode) {
            if(hasLocation()) startGps() else gpsMessage="정확한 위치 권한이 필요합니다"
            update()
        }
    }
    @android.annotation.SuppressLint("MissingPermission")
    private fun startGps() {
        if(!hasLocation()) return
        try {
            stopGps()
            gpsMessage="GPS 수신 중"
            if(!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                gpsMessage="GPS가 꺼져 있습니다"; return
            }
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000L,0f,this,Looper.getMainLooper())
        } catch(e: Exception) { gpsMessage="GPS 시작 실패" }
    }
    private fun stopGps() {
        if(::locationManager.isInitialized) locationManager.removeUpdates(this)
        lastFix=null
    }
    override fun onLocationChanged(location: Location) { lastFix=location; gpsMessage="GPS 연결"; update() }
    override fun onProviderDisabled(provider: String) { lastFix=null; gpsMessage="GPS 꺼짐"; update() }
    override fun onProviderEnabled(provider: String) { gpsMessage="GPS 수신 중"; update() }
    @Deprecated("Deprecated in Android")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    private fun update() {
        if(!::map.isInitialized) return
        map.gps=gpsMode
        if(gpsMode) {
            val fix=lastFix?.takeIf { (SystemClock.elapsedRealtimeNanos()-it.elapsedRealtimeNanos)/1_000_000_000 < 10 }
            status.text="실제 GPS · 길 안내 미연결"
            speed.text=if(fix?.hasSpeed()==true) (fix.speed*3.6f).roundToInt().toString() else "—"
            direction.text=gpsMessage
            distance.text=if(fix!=null) String.format(Locale.US,"정확도 ±%.0f m",fix.accuracy) else "위치 신호 대기"
            info.text=if(fix!=null) String.format(Locale.US,"위도 %.5f · 경도 %.5f\n방위 %s",fix.latitude,fix.longitude,if(fix.hasBearing()) "${fix.bearing.roundToInt()}°" else "—") else "실제 경로·교통·단속 정보는 아직 연결되지 않았습니다."
            if(fix==null && lastFix!=null) direction.text="GPS 신호 지연"
            primary.text=if(hasLocation()) "GPS 다시 연결" else "GPS 권한 허용"
            map.bearing=fix?.bearing ?: 0f
            map.progress=0f
        } else {
            val s=preview.snapshot()
            status.text="미리보기 · 가상 경로 · 실제 운전 금지"
            speed.text=s?.speedKmh?.toString() ?: "—"
            direction.text=if(s==null) destination else if(s.remainingM==0) "모의 주행 완료" else if(s.instruction.contains("우회전")) "↱  ${s.instruction}" else if(s.instruction.contains("좌회전")) "↰  ${s.instruction}" else "↑  ${s.instruction}"
            distance.text=s?.let { "다음 안내까지 ${it.distanceToTurnM} m (가상)" } ?: "모의 주행으로 화면을 확인하세요."
            info.text=s?.let {
                val eta=SimpleDateFormat("HH:mm",Locale.KOREA).format(Date(System.currentTimeMillis()+it.remainingSeconds*1000L))
                "${it.destination}  ·  ${String.format(Locale.US,"%.1f",it.remainingM/1000f)} km  ·  $eta 도착 예시"
            } ?: "목적지를 설정한 뒤 미리보기를 시작하세요."
            primary.text=if(s==null) "모의 주행 시작" else "모의 주행 종료"
            map.progress=s?.let{1f-it.remainingM/2400f} ?: 0f
            map.bearing=0f
        }
        map.invalidate()
    }
}

/** This canvas is a schematic preview; it contains no geographic data. */
class RoadPreview(context:Context, private val dark:Boolean, var car:Boolean):View(context) {
    var gps=false
    var progress=0f
    var bearing=0f
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private fun color(day:String,night:String)=Color.parseColor(if(dark)night else day)
    private fun line(c:Canvas,coords:FloatArray,stroke:Float,col:Int) {
        val p=Path().apply{moveTo(coords[0],coords[1]); for(i in 2 until coords.size step 2)lineTo(coords[i],coords[i+1])}
        paint.color=col; paint.style=Paint.Style.STROKE; paint.strokeWidth=stroke;paint.strokeJoin=Paint.Join.ROUND;paint.strokeCap=Paint.Cap.ROUND
        c.drawPath(p,paint);paint.style=Paint.Style.FILL
    }
    private fun txt(c:Canvas,s:String,x:Float,y:Float,size:Float,col:Int) {
        paint.style=Paint.Style.FILL;paint.color=col;paint.textSize=size;paint.textAlign=Paint.Align.CENTER;paint.typeface=Typeface.create("sans-serif",Typeface.NORMAL)
        c.drawText(s,x,y,paint)
    }
    override fun onDraw(c:Canvas) {
        super.onDraw(c)
        c.drawColor(color("#DCE6E3","#14252D"))
        val w=width.toFloat();val h=height.toFloat()
        if(w<=0 || h<=0) return
        c.save();c.scale(w/500f,h/680f)
        val road=color("#FFFFFF","#35454C");val edge=color("#CCD7D8","#27363D");val block=color("#C8D9D2","#1F393B")
        if(gps) {
            paint.color=color("#CCD9D9","#2A3F45"); paint.style=Paint.Style.STROKE;paint.strokeWidth=2f
            for(i in 1..4) c.drawCircle(250f,315f,i*41f,paint)
            c.drawLine(250f,145f,250f,485f,paint);c.drawLine(80f,315f,420f,315f,paint)
            paint.style=Paint.Style.FILL
            txt(c,"N",250f,127f,22f,color("#33454C","#CADBD9"))
            txt(c,"E",438f,321f,22f,color("#33454C","#CADBD9"))
            txt(c,"S",250f,516f,22f,color("#33454C","#CADBD9"))
            txt(c,"W",60f,321f,22f,color("#33454C","#CADBD9"))
            vehicle(c,250f,315f,bearing)
            txt(c,"실제 GPS · 지도 미연결",250f,570f,18f,color("#42585A","#9CBAB8"))
        } else {
            paint.color=block
            c.drawRoundRect(25f,75f,140f,162f,10f,10f,paint);c.drawRoundRect(345f,270f,470f,365f,10f,10f,paint)
            c.drawRoundRect(24f,405f,148f,530f,10f,10f,paint);c.drawRoundRect(335f,520f,469f,643f,10f,10f,paint)
            val paths=listOf(floatArrayOf(-20f,112f,155f,112f,280f,190f,520f,190f),floatArrayOf(82f,-20f,82f,280f,160f,380f,160f,700f),floatArrayOf(330f,-20f,330f,285f,225f,390f,225f,700f),floatArrayOf(460f,-20f,460f,700f),floatArrayOf(-20f,260f,520f,260f),floatArrayOf(-20f,420f,180f,420f,315f,495f,520f,495f),floatArrayOf(-20f,590f,520f,590f))
            paths.forEach {line(c,it,25f,edge);line(c,it,20f,road)}
            val route=floatArrayOf(225f,680f,225f,390f,330f,285f,330f,190f,280f,190f,220f,150f)
            line(c,route,22f,color("#B4D8CF","#0E6658"));line(c,route,12f,Color.rgb(35,205,164))
            paint.color=Color.rgb(22,146,124);c.drawCircle(220f,150f,14f,paint);paint.color=Color.WHITE;c.drawCircle(220f,150f,6f,paint)
            // Interpolate along the actual polyline in preview coordinates.
            val segments=listOf(225f to 490f,225f to 390f,330f to 285f,330f to 190f,280f to 190f,220f to 150f)
            val sizes=segments.zipWithNext().map { (a,b)->kotlin.math.hypot(b.first-a.first,b.second-a.second) }
            var remaining=progress.coerceIn(0f,1f)*sizes.sum()
            var x=segments.first().first;var y=segments.first().second;var angle=0f
            for(i in sizes.indices){
                val a=segments[i];val b=segments[i+1];val len=sizes[i]
                if(remaining<=len || i==sizes.lastIndex){
                    val t=(remaining/len).coerceIn(0f,1f);x=a.first+(b.first-a.first)*t;y=a.second+(b.second-a.second)*t
                    angle=Math.toDegrees(kotlin.math.atan2((b.first-a.first).toDouble(),(a.second-b.second).toDouble())).toFloat();break
                }
                remaining-=len
            }
            if(progress==0f) { x=225f; y=490f }
            vehicle(c,x,y,angle)
            txt(c,"가상 도로",400f,100f,17f,color("#627779","#8FA8A9"))
            txt(c,"DEMO",250f,640f,17f,color("#607873","#8BB0AA"))
        }
        c.restore()
    }
    private fun vehicle(c:Canvas,x:Float,y:Float,a:Float) {
        c.save();c.translate(x,y);c.rotate(a)
        paint.color=Color.argb(100,49,217,177);c.drawCircle(0f,0f,33f,paint)
        if(car) {
            paint.color=Color.rgb(65,226,188);c.drawRoundRect(-13f,-24f,13f,24f,7f,7f,paint)
            paint.color=Color.rgb(16,41,49);c.drawRoundRect(-9f,-11f,9f,2f,3f,3f,paint)
            paint.color=Color.WHITE;c.drawRoundRect(-10f,-21f,-3f,-17f,2f,2f,paint);c.drawRoundRect(3f,-21f,10f,-17f,2f,2f,paint)
        } else {
            val p=Path().apply{moveTo(0f,-28f);lineTo(19f,20f);lineTo(0f,11f);lineTo(-19f,20f);close()}
            paint.color=Color.WHITE;c.drawPath(p,paint);paint.color=Color.rgb(65,226,188);paint.style=Paint.Style.STROKE;paint.strokeWidth=4f;c.drawPath(p,paint);paint.style=Paint.Style.FILL
        }
        c.restore()
    }
}
