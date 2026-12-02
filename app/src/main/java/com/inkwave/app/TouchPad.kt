package com.inkwave.app

import android.graphics.Rect
import android.view.MotionEvent
import android.view.TouchDelegate
import android.view.View
import android.view.ViewGroup

// Makes the area where a finger counts bigger than the button you see. Nothing changes visually.
object TouchPad {
    private class Group(host: View) : TouchDelegate(Rect(), host) {
        private val items = ArrayList<TouchDelegate>()
        private val owners = ArrayList<View>()
        private var current: TouchDelegate? = null

        fun set(v: View, r: Rect) {
            val i = owners.indexOf(v)
            val d = TouchDelegate(r, v)
            if (i >= 0) {
                items[i] = d
            } else {
                owners.add(v)
                items.add(d)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val a = event.actionMasked
            if (a == MotionEvent.ACTION_DOWN) {
                current = null
                for (d in items) {
                    if (d.onTouchEvent(event)) {
                        current = d
                        return true
                    }
                }
                return false
            }
            val c = current ?: return false
            val r = c.onTouchEvent(event)
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) current = null
            return r
        }
    }

    fun expand(v: View, extraDp: Int) {
        val extra = (extraDp * v.resources.displayMetrics.density).toInt()
        v.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            val p = v.parent as? ViewGroup ?: return@addOnLayoutChangeListener
            var g = p.touchDelegate as? Group
            if (g == null) {
                g = Group(p)
                p.touchDelegate = g
            }
            g.set(v, Rect(l - extra, t - extra, r + extra, b + extra))
        }
    }
}
