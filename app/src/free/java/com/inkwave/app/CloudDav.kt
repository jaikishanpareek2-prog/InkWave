package com.inkwave.app

import android.app.Activity
import android.net.Uri

/** Cloud folders need the internet permission, which the free version does not have. */
object CloudDav {
    const val available = false
    fun open(a: Activity, upload: Uri?) {}
}
