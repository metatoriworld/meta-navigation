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
