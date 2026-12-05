package com.inkwave.app

import android.app.Activity

/** The free version has no Google parts and no internet permission. Backups go to files and folders you choose. */
object CloudBackup {
    const val available = false
    fun open(from: Activity) {}
}
