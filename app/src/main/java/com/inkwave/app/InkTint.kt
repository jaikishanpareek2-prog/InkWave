package com.inkwave.app

import androidx.compose.ui.graphics.Color

// One colour recipe for the coloured tiles (Settings and Make it yours), so dark mode is as lively as light mode.
// Dark mode used to mix a little colour into a very dark grey, which looked muddy. Now the dark tiles keep a rich,
// deep colour, the big shape and the icon badge are clearly brighter versions of the same hue, and the text stays very light.
internal class InkTints(val tile: Color, val blob: Color, val fg: Color, val badge: Color)

internal fun inkTints(h: Float, dark: Boolean): InkTints {
    if (!dark) {
        return InkTints(hsl(h, 0.62f, 0.90f), hsl(h, 0.55f, 0.82f), hsl(h, 0.60f, 0.24f), hsl(h, 0.55f, 0.80f))
    }
    // Warm hues (yellow, gold, orange) turn brown when dark, so they get a little more colour strength.
    val warm = h >= 25f && h <= 80f
    val s = if (warm) 0.62f else 0.50f
    return InkTints(
        hsl(h, s, 0.20f),
        hsl(h, s + 0.04f, 0.25f),
        hsl(h, 0.50f, 0.96f),
        hsl(h, s + 0.06f, 0.31f)
    )
}
