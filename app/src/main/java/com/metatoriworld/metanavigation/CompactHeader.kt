package com.metatoriworld.metanavigation

import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.kakaomobility.knsdk.ui.view.KNNaviView
import kotlin.math.roundToInt

/**
 * Compact only the measured empty leading region of the public SDK direction component.
 * Its content, colors, route instructions, and safety overlays are left untouched.
 */
internal class CompactHeader(private val navi: KNNaviView) {
    private var header: View? = null
    private var originalMargin = 0
    private var observer: ViewTreeObserver? = null
    private val listener = ViewTreeObserver.OnPreDrawListener { compact() }
    fun attach() {
        observer = navi.viewTreeObserver.also { it.addOnPreDrawListener(listener) }
    }
    fun detach() {
        observer?.let { if (it.isAlive) it.removeOnPreDrawListener(listener) }
        observer = null
        val h = header ?: return
        val p = h.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (p.topMargin != originalMargin) {
            p.topMargin = originalMargin
            h.layoutParams = p
        }
    }
    private fun y(v: View): Int {
        val pos = IntArray(2)
        v.getLocationInWindow(pos)
        return pos[1]
    }
    private fun firstContent(v: View): Int {
        if (v.visibility != View.VISIBLE || v.alpha <= 0f || v.width <= 0 || v.height <= 0) return Int.MAX_VALUE
        if (v is ViewGroup) {
            var top = Int.MAX_VALUE
            for (i in 0 until v.childCount) top = minOf(top, firstContent(v.getChildAt(i)))
            return top
        }
        // Include all visible leaves, not just the primary text and arrow.
        return y(v)
    }
    private fun compact(): Boolean {
        val h: View = navi.curDirComponent ?: return true
        val p = h.layoutParams as? ViewGroup.MarginLayoutParams ?: return true
        if (header !== h) {
            header = h
            originalMargin = p.topMargin
        }
        var cut = 0
        if (h.isShown && h.height > 0 && navi.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            val content = firstContent(h)
            if (content != Int.MAX_VALUE) {
                val density = navi.resources.displayMetrics.density
                val topInset = ViewCompat.getRootWindowInsets(navi)?.getInsets(
                    WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout())?.top ?: 0
                val reserve = (8 * density).roundToInt() + (topInset - y(navi)).coerceAtLeast(0)
                val empty = (content - y(h)).coerceAtLeast(0)
                cut = (empty - reserve).coerceIn(0, (32 * density).roundToInt())
            }
        }
        val wanted = originalMargin - cut
        if (wanted == p.topMargin) return true
        val reducingCrop = wanted > p.topMargin
        p.topMargin = wanted
        h.layoutParams = p
        // If the content moved up, let layout restore its full safe area before drawing.
        return !reducingCrop
    }
}
