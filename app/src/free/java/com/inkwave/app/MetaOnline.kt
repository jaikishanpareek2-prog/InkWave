package com.inkwave.app

/** The free version has no internet permission, so the web lookup is off. */
object MetaOnline {
    const val available = false
    class Found(val title: String, val author: String, val subject: String, val keywords: String)
    fun lookup(id: MetaId.Id): Found? = null
}
