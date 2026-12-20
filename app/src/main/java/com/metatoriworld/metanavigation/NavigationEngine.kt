package com.metatoriworld.metanavigation

data class GuidanceSnapshot(
    val destination: String,
    val instruction: String,
    val distanceToTurnM: Int,
    val remainingM: Int,
    val remainingSeconds: Int,
    val speedKmh: Int,
    val simulated: Boolean
)

/** Boundary for future live Kakao guidance. Never present simulation as real navigation. */
interface NavigationEngine {
    fun start(destination: String)
    fun stop()
    fun snapshot(): GuidanceSnapshot?
}

class PreviewEngine : NavigationEngine {
    private var time = 0
    private var goal: String? = null
    override fun start(destination: String) { goal = destination; time = 0 }
    override fun stop() { goal = null; time = 0 }
    fun tick() { if (goal != null) time = (time + 1).coerceAtMost(120) }
    override fun snapshot(): GuidanceSnapshot? {
        val name = goal ?: return null
        return GuidanceSnapshot(
            name,
            if (time < 45) "앞에서 우회전" else if (time < 90) "좌회전" else if (time < 120) "목적지 방면 직진" else "모의 주행 완료",
            when {
                time < 45 -> (900-time*20).coerceAtLeast(20)
                time < 90 -> (900-(time-45)*20).coerceAtLeast(20)
                else -> (600-(time-90)*20).coerceAtLeast(0)
            },
            (2400-time*20).coerceAtLeast(0),
            (120-time).coerceAtLeast(0),
            if (time == 120) 0 else 72,
            true
        )
    }
}
