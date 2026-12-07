package com.inkwave.app

import android.content.Context
import java.util.Locale

// In-app language: follow the phone, or force English or Russian. tr() reads the default locale.
object AppLang {
    private const val FILE = "inkwave_lang"
    const val SYSTEM = "system"
    @Volatile var stamp = 0
        private set
    @Volatile private var sys: Locale? = null

    // Pure rule, tested: which language code is shown for a saved choice.
    fun codeFor(choice: String, systemLang: String): String = when (choice) {
        "en" -> "en"
        "ru" -> "ru"
        else -> systemLang
    }

    fun choice(c: Context): String = c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("lang", SYSTEM) ?: SYSTEM

    fun apply(c: Context) {
        val s = sys ?: (try { android.content.res.Resources.getSystem().configuration.locales[0] } catch (e: Throwable) { Diag.handle(e); Locale.getDefault() }).also { sys = it }
        val code = codeFor(choice(c), s.language)
        Locale.setDefault(if (code == s.language) s else Locale(code))
    }

    fun set(c: Context, choice: String) {
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("lang", choice).apply()
        apply(c)
        stamp++
    }
}
