package com.inkwave.app

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Accessibility choices that apply to the whole app. They are read once and kept as live state. */
object A11y {
    private const val FILE = "inkwave_a11y"
    private var loaded = false

    /** Every button is at least 56 dp, even when no screen reader is on. */
    var largeButtons by mutableStateOf(false)
        private set

    /** Says out loud (to a screen reader) when a job finishes or fails. */
    var speakResults by mutableStateOf(true)
        private set

    /** True when the phone's "remove animations" setting is on. Read each time the theme is built. */
    @Volatile var systemAnimationsOff = false

    fun load(c: Context) {
        refresh(c)
        if (loaded) return
        try {
            val p = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            largeButtons = p.getBoolean("large", false)
            speakResults = p.getBoolean("speak", true)
            loaded = true // only after a good read, so a failed first read is tried again
        } catch (e: Exception) { Diag.handle(e) }
    }

    fun refresh(c: Context) {
        systemAnimationsOff = try {
            Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (e: Exception) { false }
    }

    fun setLarge(c: Context, v: Boolean) {
        largeButtons = v
        try { c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("large", v).apply() } catch (e: Exception) { Diag.handle(e) }
    }

    fun setSpeak(c: Context, v: Boolean) {
        speakResults = v
        try { c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("speak", v).apply() } catch (e: Exception) { Diag.handle(e) }
    }

    /** True while TalkBack or another touch exploring screen reader is on. */
    fun screenReaderOn(c: Context): Boolean = try {
        (c.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager).isTouchExplorationEnabled
    } catch (e: Exception) { false }

    fun openSystemSettings(c: Context) {
        try {
            c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { Diag.handle(e) }
    }
}
