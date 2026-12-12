package com.inkwave.app

import android.app.Activity
import androidx.core.view.WindowCompat

/** Edge to edge window with see through system bars, the same for every screen. */
fun Activity.inkWindow() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.statusBarColor = android.graphics.Color.TRANSPARENT
    window.navigationBarColor = android.graphics.Color.TRANSPARENT
}

/** Runs [block] on the main thread, but only while the screen is still alive, so a late result never touches a closed screen. */
fun Activity.onUi(block: () -> Unit) {
    runOnUiThread { if (!isFinishing && !isDestroyed) block() }
}
