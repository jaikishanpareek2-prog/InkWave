package com.inkwave.app

// Maths for tap to focus: turns a tap on the portrait preview into a square on the sensor.
object CamFocus {
    // nx, ny are 0..1 across the visible preview (left to right, top to bottom).
    // sensorOri is the sensor orientation (90 or 270 on nearly every phone).
    fun toSensor(nx: Float, ny: Float, sensorOri: Int, aLeft: Int, aTop: Int, aW: Int, aH: Int, half: Float = 0.06f): IntArray {
        val x = nx.coerceIn(0f, 1f)
        val y = ny.coerceIn(0f, 1f)
        val (sx, sy) = when (((sensorOri % 360) + 360) % 360) {
            90 -> Pair(y, 1f - x)
            180 -> Pair(1f - x, 1f - y)
            270 -> Pair(1f - y, x)
            else -> Pair(x, y)
        }
        val cx = aLeft + sx * aW
        val cy = aTop + sy * aH
        val l = (cx - half * aW).coerceAtLeast(aLeft.toFloat()).toInt()
        val t = (cy - half * aH).coerceAtLeast(aTop.toFloat()).toInt()
        val r = (cx + half * aW).coerceAtMost((aLeft + aW).toFloat()).toInt().coerceAtLeast(l + 1)
        val b = (cy + half * aH).coerceAtMost((aTop + aH).toFloat()).toInt().coerceAtLeast(t + 1)
        return intArrayOf(l, t, r, b)
    }

    // ID mode needs exactly front and back, so modes cannot change once pages exist in or out of it.
    fun canSwitch(from: Int, to: Int, pages: Int): Boolean = from == to || pages == 0 || (from != 2 && to != 2)
}
