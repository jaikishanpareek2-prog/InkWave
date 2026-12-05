package com.inkwave.app

import android.app.Activity
import android.content.Intent

/** The full version has the optional Google Drive backup. */
object CloudBackup {
    const val available = true
    fun open(from: Activity) { from.startActivity(Intent(from, DriveBackupActivity::class.java)) }
}
