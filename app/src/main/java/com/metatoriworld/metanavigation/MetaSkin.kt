package com.metatoriworld.metanavigation

import android.graphics.Color

/** Presentation-only values. No guidance data, warning timing or route priorities. */
data class MetaSkin(val id:String,val name:String,val night:Boolean,val color:Int,val shell:Int,val accent:Int) {
    val panel:Int get()=if(night)Color.rgb(30,43,55) else Color.WHITE
    val foreground:Int get()=if(night)Color.rgb(240,245,248) else Color.rgb(19,42,50)
    val muted:Int get()=if(night)Color.rgb(167,183,194) else Color.rgb(76,99,110)
    val actionText:Int get()=if(night)Color.rgb(14,28,35) else Color.WHITE
    val warning:Int get()=if(night)Color.rgb(255,139,134) else Color.rgb(175,39,38)
    companion object {
        val ALL=listOf(
            MetaSkin("mint_day","민트 주간",false,Color.rgb(0,133,119),Color.rgb(236,245,243),Color.rgb(0,111,99)),
            MetaSkin("mint_night","민트 야간",true,Color.rgb(65,226,188),Color.rgb(16,23,32),Color.rgb(65,226,188)),
            MetaSkin("gold_night","골드 야간",true,Color.rgb(243,185,65),Color.rgb(28,24,35),Color.rgb(243,185,65)),
            MetaSkin("ice_day","아이스 주간",false,Color.rgb(30,120,222),Color.rgb(235,242,250),Color.rgb(23,99,188))
        )
    }
}

/** Presentation only; no route or safety-warning logic. */
enum class MetaLayout(val label:String,val detail:String,val directionSp:Float,val speedSp:Float,val journeySp:Float){
    MAP("지도 중심","지도 영역 우선",23f,23f,14f),
    BALANCED("균형형","기본 정보와 지도",24f,24f,15f),
    LARGE("큰 안내판","회전 안내와 속도 크게",30f,30f,17f)
}
enum class MetaPanel(val label:String){
    ROUNDED("라운드"), OUTLINE("컬러 테두리"), ACCENT("강조 색상"), SQUARE("각진 패널")
}
