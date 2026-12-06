package com.inkwave.app

/** The free version has no internet permission, so currency conversion is off. */
object Fx {
    const val available = false
    class Rate(val value: Double, val date: String)
    fun rate(from: String, to: String): Rate? = null
}
