package com.inkwave.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Everything visible has English and Russian, same as the Android app. */
object Lang {
    var ru by mutableStateOf(java.util.Locale.getDefault().language == "ru")
}

fun tr(en: String, ru: String): String = if (Lang.ru) ru else en
