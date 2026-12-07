package com.inkwave.app

/** The free version has no internet permission, so the online spelling check is off. */
object NameOnline {
    const val available = false
    fun check(text: String, ru: Boolean): List<NamePolish.Edit>? = null
}
