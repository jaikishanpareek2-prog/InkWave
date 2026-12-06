package com.inkwave.app

import android.content.Context

/** How pages look while reading. Pure colour maths plus the saved choice. */
object ReadingLook {
    const val NORMAL = 0
    const val NIGHT = 1
    const val SEPIA = 2

    /** A 4x5 colour matrix (Android layout, offsets 0..255), or null for no change. */
    fun matrix(mode: Int): FloatArray? = when (mode) {
        NIGHT -> {
            // Invert, then turn the hue half way round so photos keep their colours. Softened: no pure black or white.
            val s = 0.92f
            val b = 14f
            floatArrayOf(
                0.574f * s, -1.430f * s, -0.144f * s, 0f, s * 255f + b,
                -0.426f * s, -0.430f * s, -0.144f * s, 0f, s * 255f + b,
                -0.426f * s, -1.430f * s, 0.856f * s, 0f, s * 255f + b,
                0f, 0f, 0f, 1f, 0f
            )
        }
        SEPIA -> floatArrayOf(
            0.393f * 0.95f, 0.769f * 0.95f, 0.189f * 0.95f, 0f, 0f,
            0.349f * 0.95f, 0.686f * 0.95f, 0.168f * 0.95f, 0f, 0f,
            0.272f * 0.95f, 0.534f * 0.95f, 0.131f * 0.95f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        else -> null
    }

    /** What to use now: Night when the phone is in dark mode and the person asked for that. */
    fun effective(mode: Int, followPhone: Boolean, phoneDark: Boolean): Int = if (followPhone && phoneDark) NIGHT else mode

    fun clampDim(d: Float): Float = d.coerceIn(0f, 0.6f)

    private fun prefs(c: Context) = c.getSharedPreferences("inkwave_viewer", Context.MODE_PRIVATE)
    fun loadMode(c: Context): Int = prefs(c).getInt("rm", NORMAL).coerceIn(0, 2)
    fun loadDim(c: Context): Float = clampDim(prefs(c).getFloat("dim", 0f))
    fun loadFollow(c: Context): Boolean = prefs(c).getBoolean("follow", false)
    fun save(c: Context, mode: Int, dim: Float, follow: Boolean) {
        prefs(c).edit().putInt("rm", mode).putFloat("dim", clampDim(dim)).putBoolean("follow", follow).apply()
    }
}
