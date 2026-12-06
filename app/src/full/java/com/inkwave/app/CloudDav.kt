package com.inkwave.app

import android.app.Activity
import android.content.Intent
import android.net.Uri

/** Opens the cloud folders screen (WebDAV: Nextcloud, ownCloud and others). */
object CloudDav {
    const val available = true

    /** With [upload] set, the screen lets the person choose a folder and sends that file there. */
    fun open(a: Activity, upload: Uri?) {
        val i = Intent(a, WebDavActivity::class.java)
        if (upload != null) {
            i.data = upload
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        a.startActivity(i)
    }
}
