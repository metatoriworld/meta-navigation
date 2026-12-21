package com.metatoriworld.metanavigation

import android.graphics.Color

/** Presentation-only values. Never changes route, warnings, timing or guidance data. */
data class MetaSkin(val id:String,val name:String,val night:Boolean,val color:Int,val shell:Int) {
    companion object {
        val ALL=listOf(
            MetaSkin("mint_day","민트 주간",false,Color.rgb(0,154,136),Color.rgb(16,30,37)),
            MetaSkin("mint_night","민트 야간",true,Color.rgb(65,226,188),Color.rgb(16,23,32)),
            MetaSkin("gold_night","골드 야간",true,Color.rgb(243,185,65),Color.rgb(28,24,35)),
            MetaSkin("ice_day","아이스 주간",false,Color.rgb(30,120,222),Color.rgb(18,32,49))
        )
    }
}
