package com.inkwave.app

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.toArgb

/** Native-view palette derived from the same saved theme used by Compose screens. */
data class NativeInkPalette(
    val bg: Int,
    val surface: Int,
    val surface2: Int,
    val primary: Int,
    val onPrimary: Int,
    val text: Int,
    val subtle: Int,
    val outline: Int
)

fun nativeInkPalette(context: Context): NativeInkPalette {
    val cfg = ThemeStore.load(context)
    val dark = when (cfg.mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        else -> true
    }
    val c = buildInkColors(cfg, dark, cfg.mode == ThemeMode.OLED, context)
    return NativeInkPalette(
        bg = c.bg.toArgb(),
        surface = c.surface.toArgb(),
        surface2 = c.surface2.toArgb(),
        primary = c.primary.toArgb(),
        onPrimary = c.onPrimary.toArgb(),
        text = c.text.toArgb(),
        subtle = c.subtle.toArgb(),
        outline = c.outline.toArgb()
    )
}
