package com.inkwave.app

import android.app.ActivityManager
import android.content.Context

// Tells if this phone is a weaker one (under about 5 GB memory). Strong phones always get the full animations.
object InkDevice {
    private var cached: Boolean? = null

    fun weak(ctx: Context): Boolean {
        val c = cached
        if (c != null) return c
        val w = try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            am.isLowRamDevice || mi.totalMem < 5_000_000_000L
        } catch (e: Exception) {
            false
        }
        cached = w
        return w
    }
}
