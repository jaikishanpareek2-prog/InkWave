package com.inkwave.app

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

// InkWave fonts. Three free open-license fonts (SIL OFL) that all support English and Russian.
// They are variable fonts, so one file gives every weight. "system" uses the phone's own font.

object InkFonts {
    val ids = listOf("system", "nunito", "manrope", "comfortaa")

    private val cache = HashMap<String, FontFamily>()

    @OptIn(ExperimentalTextApi::class)
    private fun vf(res: Int, w: Int): Font =
        Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

    private fun make(res: Int): FontFamily = FontFamily(vf(res, 400), vf(res, 500), vf(res, 700))

    fun family(id: String): FontFamily {
        if (id == "system") return FontFamily.Default
        val got = cache[id]
        if (got != null) return got
        val res = when (id) {
            "nunito" -> R.font.font_nunito
            "manrope" -> R.font.font_manrope
            "comfortaa" -> R.font.font_comfortaa
            else -> 0
        }
        if (res == 0) return FontFamily.Default
        val f = make(res)
        cache[id] = f
        return f
    }
}
