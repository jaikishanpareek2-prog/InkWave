package com.inkwave.app

/** The free version has no internet permission, so the online helpers are off. */
object QrOnline {
    const val available = false
    class Product(val name: String, val brand: String, val quantity: String, val grade: String, val ingredients: String)
    class Link(val finalUrl: String, val hops: Int, val status: Int)
    fun product(code: String): Product? = null
    fun follow(url: String): Link? = null
}
