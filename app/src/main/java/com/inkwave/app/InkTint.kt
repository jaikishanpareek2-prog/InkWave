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
    // Dark tiles like Orion: a lighter, richer colour, a slightly brighter big shape and badge of the same hue,
    // and soft text tinted with the tile colour. Warm hues (yellow, gold, orange) are a little darker so the text stays easy to read.
    val warm = h >= 25f && h <= 80f
    val green = h >= 95f && h <= 190f
    val s = if (warm) 0.62f else if (green) 0.50f else 0.60f
    val lt = if (warm) 0.22f else 0.25f
    return InkTints(
        hsl(h, s, lt),
        hsl(h, s, lt + 0.04f),
        hsl(h, 0.85f, 0.92f),
        hsl(h, s, lt + 0.07f)
    )
}
