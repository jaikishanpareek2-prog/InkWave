package com.inkwave.app

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// InkWave theme system (Compose). One place for colors, shapes, motion and performance.
// The settings are stored in ThemeStore and every Compose screen reads them through InkWaveTheme.

enum class ThemeMode { SYSTEM, LIGHT, DUSK, DARK, OLED }
enum class IconShape { COOKIE, FLOWER, SQUIRCLE, CIRCLE, SQUARE }
enum class HeroShape { AUTO, ASYMMETRIC, SOFT, WAVY, CUT, SHARP }
enum class ShapeStyle { CLASSIC, SOFT, EXPRESSIVE, ROUNDED, PILL, SHARP }
enum class MotionMode { FULL, REDUCED, OFF }
enum class PerfMode { QUALITY, BALANCED, PERFORMANCE, BATTERY }

data class ThemeConfig(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val accent: String = "ink_blue",
    val shape: ShapeStyle = ShapeStyle.EXPRESSIVE,
    val motion: MotionMode = MotionMode.FULL,
    val perf: PerfMode = PerfMode.BALANCED,
    val haptics: Boolean = true,
    val bgFx: Boolean = true,
    val highContrast: Boolean = false,
    val cHue: Float = 243f,
    val cSat: Float = 0.9f,
    val cHue2: Float = 280f,
    val cHue3: Float = 320f,
    val bgTint: Float = 0.5f,
    val iconShape: IconShape = IconShape.COOKIE,
    val heroShape: HeroShape = HeroShape.AUTO,
    val compact: Boolean = false,
    val font: String = "nunito",
    val shapesMove: Boolean = true,
    val textScale: Float = 1f
)

class Accent(
    val id: String, val en: String, val ru: String,
    val hue: Float, val sat: Float, val hue2: Float, val hue3: Float,
    val bgHue: Float, val tint: Float, val premium: Boolean = false
) {
    val label: String get() = tr(en, ru)
}

object InkAccents {
    private fun std(id: String, en: String, ru: String, h: Float, s: Float) =
        Accent(id, en, ru, h, s, (h + 35f) % 360f, (h + 80f) % 360f, h, 0.35f)

    private fun pre(id: String, en: String, ru: String, h: Float, s: Float, h2: Float, h3: Float, bg: Float, t: Float) =
        Accent(id, en, ru, h, s, h2, h3, bg, t, true)

    val standard: List<Accent> = listOf(
        std("ink_blue", "Ink Blue", "Чернильный синий", 243f, 0.90f),
        std("ocean", "Ocean", "Океан", 210f, 0.80f),
        std("aqua", "Aqua", "Аква", 187f, 0.75f),
        std("teal", "Teal", "Бирюзовый", 172f, 0.70f),
        std("emerald", "Emerald", "Изумруд", 150f, 0.60f),
        std("mint", "Mint", "Мята", 125f, 0.55f),
        std("purple", "Purple", "Пурпурный", 285f, 0.70f),
        std("violet", "Violet", "Фиолетовый", 262f, 0.80f),
        std("indigo", "Indigo", "Индиго", 232f, 0.75f),
        std("rose", "Rose", "Роза", 345f, 0.75f),
        std("pink", "Pink", "Розовый", 322f, 0.75f),
        std("coral", "Coral", "Коралл", 8f, 0.85f),
        std("amber", "Amber", "Янтарь", 42f, 0.95f),
        std("orange", "Orange", "Оранжевый", 25f, 0.95f),
        std("crimson", "Crimson", "Малиновый", 350f, 0.85f),
        std("mono", "Mono", "Моно", 0f, 0f),
        std("peach", "Peach", "Персик", 28f, 0.80f),
        std("lavender", "Lavender", "Лаванда", 262f, 0.55f),
        std("sky", "Sky", "Небо", 200f, 0.70f),
        std("sage", "Sage", "Шалфей", 120f, 0.30f),
        std("lilac", "Lilac", "Сирень", 295f, 0.50f),
        std("butter", "Butter", "Сливочный", 48f, 0.75f)
    )

    val premium: List<Accent> = listOf(
        pre("midnight", "Midnight Ink", "Полночные чернила", 230f, 0.70f, 265f, 200f, 230f, 0.70f),
        pre("aurora", "Aurora", "Аврора", 165f, 0.65f, 270f, 320f, 200f, 0.60f),
        pre("deep_ocean", "Deep Ocean", "Глубокий океан", 205f, 0.75f, 185f, 240f, 210f, 0.75f),
        pre("violet_night", "Violet Night", "Фиолетовая ночь", 275f, 0.70f, 310f, 240f, 270f, 0.75f),
        pre("forest", "Emerald Forest", "Изумрудный лес", 145f, 0.55f, 100f, 175f, 150f, 0.70f),
        pre("rose_gold", "Rose Gold", "Розовое золото", 15f, 0.55f, 340f, 40f, 15f, 0.60f),
        pre("sunset", "Sunset", "Закат", 20f, 0.85f, 340f, 45f, 10f, 0.60f),
        pre("arctic", "Arctic", "Арктика", 190f, 0.60f, 210f, 170f, 195f, 0.55f),
        pre("cyber", "Cyber Blue", "Кибер синий", 200f, 1.00f, 300f, 160f, 215f, 0.80f),
        pre("graphite", "Graphite", "Графит", 220f, 0.08f, 220f, 220f, 220f, 0.30f)
    )

    val all: List<Accent> = standard + premium

    // One list for the picker: soft colors first, deeper ones at the end.
    private val pickOrder = listOf(
        "peach", "lavender", "sky", "sage", "lilac", "butter", "mint", "aqua",
        "rose", "pink", "coral", "amber", "orange", "teal", "purple", "violet",
        "ocean", "arctic", "aurora", "rose_gold", "sunset", "forest", "emerald", "indigo",
        "ink_blue", "deep_ocean", "violet_night", "cyber", "crimson", "midnight", "graphite", "mono"
    )
    val sorted: List<Accent> = all.sortedBy { a ->
        val i = pickOrder.indexOf(a.id)
        if (i < 0) 999 else i
    }

    fun find(id: String): Accent? = all.firstOrNull { it.id == id }
}

// Hue 0 to 360, saturation and lightness 0 to 1.
internal fun hsl(h: Float, s: Float, l: Float): Color {
    val hh = ((h % 360f) + 360f) % 360f
    val ss = s.coerceIn(0f, 1f)
    val ll = l.coerceIn(0f, 1f)
    val c = (1f - abs(2f * ll - 1f)) * ss
    val x = c * (1f - abs((hh / 60f) % 2f - 1f))
    val m = ll - c / 2f
    val r: Float
    val g: Float
    val b: Float
    when {
        hh < 60f -> { r = c; g = x; b = 0f }
        hh < 120f -> { r = x; g = c; b = 0f }
        hh < 180f -> { r = 0f; g = c; b = x }
        hh < 240f -> { r = 0f; g = x; b = c }
        hh < 300f -> { r = x; g = 0f; b = c }
        else -> { r = c; g = 0f; b = x }
    }
    return Color((r + m).coerceIn(0f, 1f), (g + m).coerceIn(0f, 1f), (b + m).coerceIn(0f, 1f))
}

@Immutable
class InkColors(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val surface3: Color,
    val surfaceTop: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val text: Color,
    val subtle: Color,
    val outline: Color,
    val error: Color,
    val success: Color
)

private fun hueOf(c: Color): FloatArray {
    val a = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), a)
    return a
}

fun buildInkColors(cfg: ThemeConfig, dark: Boolean, oled: Boolean, ctx: Context?): InkColors {
    var h = 243f
    var s = 0.9f
    var h2 = 278f
    var h3 = 323f
    var bgH = 243f
    var tint = 0.35f
    if (cfg.accent == "dynamic" && Build.VERSION.SDK_INT >= 31 && ctx != null) {
        return dynamicInk(if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx), dark, oled, cfg.highContrast)
    }
    if (cfg.accent == "custom") {
        h = cfg.cHue; s = cfg.cSat; h2 = cfg.cHue2; h3 = cfg.cHue3; bgH = cfg.cHue; tint = cfg.bgTint
    } else if (cfg.accent == "dynamic" && Build.VERSION.SDK_INT >= 31 && ctx != null) {
        val sch = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        val a = hueOf(sch.primary)
        h = a[0]
        s = a[1].coerceIn(0.35f, 0.85f)
        h2 = hueOf(sch.secondary)[0]
        h3 = hueOf(sch.tertiary)[0]
        bgH = h
        tint = 0.4f
    } else {
        val a = InkAccents.find(cfg.accent) ?: InkAccents.standard[0]
        h = a.hue; s = a.sat; h2 = a.hue2; h3 = a.hue3; bgH = a.bgHue; tint = a.tint
    }
    val hc = cfg.highContrast
    val dusk = cfg.mode == ThemeMode.DUSK
    return if (dark) {
        // Dusk is a soft navy between Dark and Light.
        val dh = if (dusk) 225f + ((bgH - 225f + 540f) % 360f - 180f) * 0.25f else bgH
        val ds = if (dusk) 0.30f else 0.30f * tint
        val base = if (oled) 0f else if (dusk) 0.125f else 0.065f
        InkColors(
            dark = true,
            bg = if (oled) Color.Black else hsl(dh, ds, base),
            surface = hsl(dh, ds * 0.9f, if (oled) 0.07f else base + 0.035f),
            surface2 = hsl(dh, ds * 0.85f, if (oled) 0.11f else base + 0.075f),
            surface3 = hsl(dh, ds * 0.8f, if (oled) 0.15f else base + 0.125f),
            surfaceTop = hsl(dh, ds * 0.8f, if (oled) 0.19f else base + 0.165f),
            primary = hsl(h, s, 0.82f),
            onPrimary = hsl(h, s, 0.18f),
            primaryContainer = hsl(h, s * 0.62f, 0.26f),
            onPrimaryContainer = hsl(h, s, 0.90f),
            secondary = hsl(h2, s * 0.55f, 0.80f),
            onSecondary = hsl(h2, s * 0.6f, 0.18f),
            secondaryContainer = hsl(h2, s * 0.40f, 0.24f),
            tertiary = hsl(h3, s * 0.65f, 0.80f),
            onTertiary = hsl(h3, s * 0.6f, 0.18f),
            tertiaryContainer = hsl(h3, s * 0.45f, 0.25f),
            text = hsl(bgH, 0.10f * tint, if (hc) 0.99f else 0.91f),
            subtle = hsl(bgH, 0.10f * tint, if (hc) 0.90f else 0.74f),
            outline = Color(1f, 1f, 1f, if (hc) 0.40f else 0.14f),
            error = Color(0xFFFFB4AB),
            success = Color(0xFF8FE3A6)
        )
    } else {
        InkColors(
            dark = false,
            bg = hsl(bgH, 0.16f + 0.44f * tint, 0.925f),
            surface = hsl(bgH, 0.14f + 0.40f * tint, 0.975f),
            surface2 = hsl(bgH, 0.14f + 0.40f * tint, 0.955f),
            surface3 = hsl(bgH, 0.14f + 0.40f * tint, 0.885f),
            surfaceTop = hsl(bgH, 0.10f + 0.30f * tint, 0.99f),
            primary = hsl(h, s, 0.38f),
            onPrimary = Color.White,
            primaryContainer = hsl(h, s * 0.85f, 0.84f),
            onPrimaryContainer = hsl(h, s, 0.14f),
            secondary = hsl(h2, s * 0.55f, 0.36f),
            onSecondary = Color.White,
            secondaryContainer = hsl(h2, s * 0.55f, 0.85f),
            tertiary = hsl(h3, s * 0.65f, 0.36f),
            onTertiary = Color.White,
            tertiaryContainer = hsl(h3, s * 0.6f, 0.85f),
            text = hsl(bgH, 0.25f * tint, if (hc) 0.02f else 0.09f),
            subtle = hsl(bgH, 0.15f * tint, if (hc) 0.20f else 0.34f),
            outline = Color(0f, 0f, 0f, if (hc) 0.50f else 0.18f),
            error = Color(0xFFBA1A1A),
            success = Color(0xFF1B7A3A)
        )
    }
}

// Real Material You colors: the wallpaper palette is used directly, not rebuilt from one hue.
fun dynamicInk(s: ColorScheme, dark: Boolean, oled: Boolean, hc: Boolean): InkColors {
    val black = dark && oled
    return InkColors(
        dark = dark,
        bg = if (black) Color.Black else s.surface,
        surface = if (black) s.surfaceContainerLowest else s.surfaceContainerLow,
        surface2 = if (black) s.surfaceContainerLow else s.surfaceContainer,
        surface3 = if (black) s.surfaceContainer else s.surfaceContainerHigh,
        surfaceTop = if (black) s.surfaceContainerHigh else s.surfaceContainerHighest,
        primary = s.primary,
        onPrimary = s.onPrimary,
        primaryContainer = s.primaryContainer,
        onPrimaryContainer = s.onPrimaryContainer,
        secondary = s.secondary,
        onSecondary = s.onSecondary,
        secondaryContainer = s.secondaryContainer,
        tertiary = s.tertiary,
        onTertiary = s.onTertiary,
        tertiaryContainer = s.tertiaryContainer,
        text = if (hc) (if (dark) Color.White else Color.Black) else s.onSurface,
        subtle = if (hc) (if (dark) Color(0xFFE6E6E6) else Color(0xFF222222)) else s.onSurfaceVariant,
        outline = if (hc) s.outline else s.outlineVariant,
        error = s.error,
        success = if (dark) Color(0xFF8FE3A6) else Color(0xFF1B7A3A)
    )
}

@Immutable
class InkShapes(
    val small: Shape,
    val medium: Shape,
    val large: Shape,
    val card: Shape,
    val cardAlt: Shape,
    val button: Shape,
    val chip: Shape,
    val sheet: Shape,
    val hero: Shape
)

private fun rr(d: Int): Shape = RoundedCornerShape(d.dp)
private fun pillShape(): Shape = RoundedCornerShape(50)
private fun asym(a: Int, b: Int): Shape =
    RoundedCornerShape(topStart = a.dp, topEnd = b.dp, bottomEnd = a.dp, bottomStart = b.dp)
private fun topOnly(d: Int): Shape =
    RoundedCornerShape(topStart = d.dp, topEnd = d.dp, bottomEnd = 0.dp, bottomStart = 0.dp)

fun InkShapes.withHero(h: Shape): InkShapes =
    InkShapes(small, medium, large, card, cardAlt, button, chip, sheet, h)

fun heroShapeOf(h: HeroShape, fallback: Shape): Shape = when (h) {
    HeroShape.AUTO -> fallback
    HeroShape.ASYMMETRIC -> asym(44, 16)
    HeroShape.SOFT -> rr(28)
    HeroShape.WAVY -> WavyShape()
    HeroShape.CUT -> CutCornerShape(topStart = 0.dp, topEnd = 30.dp, bottomEnd = 0.dp, bottomStart = 30.dp)
    HeroShape.SHARP -> rr(4)
}

fun inkShapes(s: ShapeStyle): InkShapes = when (s) {
    ShapeStyle.CLASSIC -> InkShapes(rr(8), rr(12), rr(16), rr(12), rr(12), rr(12), rr(8), topOnly(16), rr(16))
    ShapeStyle.SOFT -> InkShapes(rr(12), rr(18), rr(24), rr(20), rr(20), rr(18), rr(14), topOnly(24), rr(26))
    ShapeStyle.EXPRESSIVE -> InkShapes(rr(14), rr(24), rr(32), rr(28), asym(36, 12), pillShape(), pillShape(), topOnly(36), asym(44, 16))
    ShapeStyle.ROUNDED -> InkShapes(rr(16), rr(24), rr(32), rr(28), rr(28), rr(28), rr(20), topOnly(32), rr(32))
    ShapeStyle.PILL -> InkShapes(rr(20), rr(28), rr(40), rr(28), rr(40), pillShape(), pillShape(), topOnly(40), rr(40))
    ShapeStyle.SHARP -> InkShapes(rr(2), rr(4), rr(4), rr(2), rr(2), rr(2), rr(2), topOnly(4), rr(4))
}

@Immutable
class InkMotion(val mode: MotionMode, val haptics: Boolean, val bgFx: Boolean) {
    val animated: Boolean get() = mode != MotionMode.OFF && !A11y.systemAnimationsOff

    // Material 3 Expressive springs.
    // spatial = movement and shape (a little life), fastSpatial = small playful changes, effects = colour and fade (no bounce).
    fun <T> spatial(): FiniteAnimationSpec<T> = when (mode) {
        MotionMode.FULL -> spring(dampingRatio = 0.8f, stiffness = 380f)
        MotionMode.REDUCED -> tween(140)
        MotionMode.OFF -> snap()
    }

    fun <T> fastSpatial(): FiniteAnimationSpec<T> = when (mode) {
        MotionMode.FULL -> spring(dampingRatio = 0.6f, stiffness = 800f)
        MotionMode.REDUCED -> tween(100)
        MotionMode.OFF -> snap()
    }

    fun <T> effects(): FiniteAnimationSpec<T> = when (mode) {
        MotionMode.FULL -> spring(dampingRatio = 1f, stiffness = 1600f)
        MotionMode.REDUCED -> tween(100)
        MotionMode.OFF -> snap()
    }

    fun <T> soft(ms: Int = 320): FiniteAnimationSpec<T> = when (mode) {
        MotionMode.FULL -> spring(dampingRatio = 1f, stiffness = 1000f)
        MotionMode.REDUCED -> tween(ms / 3)
        MotionMode.OFF -> snap()
    }

    // Slow spatial spring for big, calm movements (Material 3 Expressive).
    fun <T> slowSpatial(): FiniteAnimationSpec<T> = when (mode) {
        MotionMode.FULL -> spring(dampingRatio = 0.8f, stiffness = 200f)
        MotionMode.REDUCED -> tween(200)
        MotionMode.OFF -> snap()
    }

    fun <T> bouncy(): FiniteAnimationSpec<T> = fastSpatial()
}

private fun systemAnimationsOff(ctx: Context): Boolean {
    return try {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    } catch (e: Exception) {
        false
    }
}

fun effectiveMotion(cfg: ThemeConfig, ctx: Context): InkMotion {
    var m = cfg.motion
    if (m == MotionMode.FULL && systemAnimationsOff(ctx)) m = MotionMode.OFF
    if (m == MotionMode.FULL && cfg.perf == PerfMode.BATTERY) m = MotionMode.REDUCED
    val fx = cfg.bgFx && m == MotionMode.FULL && (cfg.perf == PerfMode.QUALITY || cfg.perf == PerfMode.BALANCED)
    return InkMotion(m, cfg.haptics, fx)
}

object ThemeStore {
    private const val FILE = "inkwave_theme"

    private inline fun <reified E : Enum<E>> enumOr(v: String?, d: E): E =
        enumValues<E>().firstOrNull { it.name == v } ?: d

    fun load(ctx: Context): ThemeConfig {
        val p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val d = ThemeConfig()
        val lowRam = try {
            (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
        } catch (e: Exception) {
            false
        }
        val perfDefault = if (lowRam) PerfMode.PERFORMANCE else d.perf
        return ThemeConfig(
            mode = enumOr(p.getString("mode", null), d.mode),
            accent = p.getString("accent", d.accent) ?: d.accent,
            shape = enumOr(p.getString("shape", null), d.shape),
            motion = enumOr(p.getString("motion", null), d.motion),
            perf = enumOr(p.getString("perf", null), perfDefault),
            haptics = p.getBoolean("haptics", d.haptics),
            bgFx = p.getBoolean("bgFx", d.bgFx),
            highContrast = p.getBoolean("hc", d.highContrast),
            cHue = p.getFloat("cHue", d.cHue),
            cSat = p.getFloat("cSat", d.cSat),
            cHue2 = p.getFloat("cHue2", d.cHue2),
            cHue3 = p.getFloat("cHue3", d.cHue3),
            bgTint = p.getFloat("bgTint", d.bgTint),
            iconShape = enumOr(p.getString("iconShape", null), d.iconShape),
            heroShape = enumOr(p.getString("heroShape", null), d.heroShape),
            compact = p.getBoolean("compact", d.compact),
            font = p.getString("font", d.font) ?: d.font,
            shapesMove = p.getBoolean("shapesMove", d.shapesMove),
            textScale = p.getFloat("tscale", d.textScale).coerceIn(1f, 1.4f)
        )
    }

    fun save(ctx: Context, c: ThemeConfig) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("mode", c.mode.name)
            .putString("accent", c.accent)
            .putString("shape", c.shape.name)
            .putString("motion", c.motion.name)
            .putString("perf", c.perf.name)
            .putBoolean("haptics", c.haptics)
            .putBoolean("bgFx", c.bgFx)
            .putBoolean("hc", c.highContrast)
            .putFloat("cHue", c.cHue)
            .putFloat("cSat", c.cSat)
            .putFloat("cHue2", c.cHue2)
            .putFloat("cHue3", c.cHue3)
            .putFloat("bgTint", c.bgTint)
            .putString("iconShape", c.iconShape.name)
            .putString("heroShape", c.heroShape.name)
            .putBoolean("compact", c.compact)
            .putString("font", c.font)
            .putBoolean("shapesMove", c.shapesMove)
            .putFloat("tscale", c.textScale)
            .apply()
        Mx.invalidate()
    }
}

val LocalInkColors = compositionLocalOf { buildInkColors(ThemeConfig(), true, false, null) }
val LocalInkShapes = compositionLocalOf { inkShapes(ShapeStyle.EXPRESSIVE) }
val LocalInkMotion = compositionLocalOf { InkMotion(MotionMode.FULL, true, false) }
val LocalInkCfg = compositionLocalOf { ThemeConfig() }

@Composable
private fun ac(c: Color, m: InkMotion): Color =
    animateColorAsState(c, m.soft<Color>(500), label = "ink").value

@Composable
private fun animatedInk(t: InkColors, m: InkMotion): InkColors = InkColors(
    dark = t.dark,
    bg = ac(t.bg, m),
    surface = ac(t.surface, m),
    surface2 = ac(t.surface2, m),
    surface3 = ac(t.surface3, m),
    surfaceTop = ac(t.surfaceTop, m),
    primary = ac(t.primary, m),
    onPrimary = ac(t.onPrimary, m),
    primaryContainer = ac(t.primaryContainer, m),
    onPrimaryContainer = ac(t.onPrimaryContainer, m),
    secondary = ac(t.secondary, m),
    onSecondary = ac(t.onSecondary, m),
    secondaryContainer = ac(t.secondaryContainer, m),
    tertiary = ac(t.tertiary, m),
    onTertiary = ac(t.onTertiary, m),
    tertiaryContainer = ac(t.tertiaryContainer, m),
    text = ac(t.text, m),
    subtle = ac(t.subtle, m),
    outline = ac(t.outline, m),
    error = ac(t.error, m),
    success = ac(t.success, m)
)

// The full Material 3 color scheme, built from the InkWave colors, so stock Material parts match too.
private fun inkScheme(c: InkColors): ColorScheme {
    val lowest = if (c.dark) c.bg else c.surfaceTop
    val highest = if (c.dark) c.surfaceTop else lerp(c.surface3, c.text, 0.06f)
    val outlineVariant = c.outline.copy(alpha = c.outline.alpha * 0.6f)
    return if (c.dark) {
        darkColorScheme(
            primary = c.primary, onPrimary = c.onPrimary,
            primaryContainer = c.primaryContainer, onPrimaryContainer = c.onPrimaryContainer,
            inversePrimary = c.primaryContainer,
            secondary = c.secondary, onSecondary = c.onSecondary,
            secondaryContainer = c.secondaryContainer, onSecondaryContainer = c.text,
            tertiary = c.tertiary, onTertiary = c.onTertiary,
            tertiaryContainer = c.tertiaryContainer, onTertiaryContainer = c.text,
            background = c.bg, onBackground = c.text,
            surface = c.surface, onSurface = c.text,
            surfaceVariant = c.surface3, onSurfaceVariant = c.subtle,
            surfaceTint = c.primary,
            inverseSurface = c.text, inverseOnSurface = c.bg,
            error = c.error, onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
            outline = c.outline, outlineVariant = outlineVariant,
            scrim = Color.Black,
            surfaceBright = c.surfaceTop, surfaceDim = c.bg,
            surfaceContainerLowest = lowest, surfaceContainerLow = c.surface,
            surfaceContainer = c.surface2, surfaceContainerHigh = c.surface3,
            surfaceContainerHighest = highest
        )
    } else {
        lightColorScheme(
            primary = c.primary, onPrimary = c.onPrimary,
            primaryContainer = c.primaryContainer, onPrimaryContainer = c.onPrimaryContainer,
            inversePrimary = c.primaryContainer,
            secondary = c.secondary, onSecondary = c.onSecondary,
            secondaryContainer = c.secondaryContainer, onSecondaryContainer = c.text,
            tertiary = c.tertiary, onTertiary = c.onTertiary,
            tertiaryContainer = c.tertiaryContainer, onTertiaryContainer = c.text,
            background = c.bg, onBackground = c.text,
            surface = c.surface, onSurface = c.text,
            surfaceVariant = c.surface3, onSurfaceVariant = c.subtle,
            surfaceTint = c.primary,
            inverseSurface = c.text, inverseOnSurface = c.surface,
            error = c.error, onError = Color.White,
            errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
            outline = c.outline, outlineVariant = outlineVariant,
            scrim = Color.Black,
            surfaceBright = c.surfaceTop, surfaceDim = c.bg,
            surfaceContainerLowest = lowest, surfaceContainerLow = c.surface,
            surfaceContainer = c.surface2, surfaceContainerHigh = c.surface3,
            surfaceContainerHighest = highest
        )
    }
}

// The Material shape scale. Expressive follows the new Material 3 Expressive corner sizes.
private fun m3Shapes(s: ShapeStyle): Shapes = when (s) {
    ShapeStyle.EXPRESSIVE -> Shapes(
        extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(16.dp), extraLarge = RoundedCornerShape(28.dp)
    )
    ShapeStyle.CLASSIC -> Shapes(
        extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(6.dp), medium = RoundedCornerShape(8.dp),
        large = RoundedCornerShape(12.dp), extraLarge = RoundedCornerShape(16.dp)
    )
    ShapeStyle.SOFT -> Shapes(
        extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(28.dp)
    )
    ShapeStyle.ROUNDED -> Shapes(
        extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(32.dp)
    )
    ShapeStyle.PILL -> Shapes(
        extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(24.dp),
        large = RoundedCornerShape(32.dp), extraLarge = RoundedCornerShape(40.dp)
    )
    ShapeStyle.SHARP -> Shapes(
        extraSmall = RoundedCornerShape(2.dp), small = RoundedCornerShape(2.dp), medium = RoundedCornerShape(4.dp),
        large = RoundedCornerShape(4.dp), extraLarge = RoundedCornerShape(4.dp)
    )
}

// Wrap every Compose screen in this. Colors flow smoothly when the theme changes.
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun InkWaveTheme(cfg: ThemeConfig, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    A11y.load(ctx)
    val sysDark = isSystemInDarkTheme()
    val dark = when (cfg.mode) {
        ThemeMode.SYSTEM -> sysDark
        ThemeMode.LIGHT -> false
        else -> true
    }
    val oled = cfg.mode == ThemeMode.OLED
    val motion = remember(cfg.motion, cfg.perf, cfg.haptics, cfg.bgFx) { effectiveMotion(cfg, ctx) }
    val target = remember(cfg, dark, oled) { buildInkColors(cfg, dark, oled, ctx) }
    val colors = animatedInk(target, motion)
    val shapes = remember(cfg.shape, cfg.heroShape) {
        val base = inkShapes(cfg.shape)
        base.withHero(heroShapeOf(cfg.heroShape, base.hero))
    }
    val scheme = inkScheme(colors)
    CompositionLocalProvider(
        LocalInkColors provides colors,
        LocalInkShapes provides shapes,
        LocalInkMotion provides motion,
        LocalInkCfg provides cfg,
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
            androidx.compose.ui.platform.LocalDensity.current.density,
            androidx.compose.ui.platform.LocalDensity.current.fontScale * cfg.textScale
        )
    ) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            shapes = m3Shapes(cfg.shape)
        ) {
            content()
        }
    }
}
