package com.inkwave.app

import android.app.Activity
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.activity.OnBackPressedCallback
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight

// Look & feel (Theme Studio): theme cards, palettes, shapes, motion. Everything changes live.
// Cancel keeps the old look. Apply saves it for every InkWave screen that uses InkWaveTheme.

class ThemeStudioActivity : ComponentActivity() {
    private var closeSheet: (() -> Boolean)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (closeSheet?.invoke() != true) finish()
            }
        })
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        val start = ThemeStore.load(this)
        setContent {
            var draft by remember { mutableStateOf(start) }
            InkWaveTheme(draft) {
                InkSystemBars()
                StudioScreen(
                    cfg = draft,
                    onChange = { draft = it },
                    onReset = { draft = ThemeConfig() },
                    onApply = {
                        ThemeStore.save(this@ThemeStudioActivity, draft)
                        finish()
                    },
                    onCancel = { finish() },
                    onBackHook = { closeSheet = it }
                )
            }
        }
    }
}

@Composable
fun InkSystemBars() {
    val view = LocalView.current
    val dark = Ink.colors.dark
    SideEffect {
        val act = view.context as? Activity
        if (act != null) {
            val ctl = WindowCompat.getInsetsController(act.window, view)
            ctl.isAppearanceLightStatusBars = !dark
            ctl.isAppearanceLightNavigationBars = !dark
        }
    }
}

private fun modeLabel(m: ThemeMode): String = when (m) {
    ThemeMode.SYSTEM -> tr("System", "Система")
    ThemeMode.LIGHT -> tr("Light", "Светлая")
    ThemeMode.DUSK -> tr("Dusk", "Сумерки")
    ThemeMode.DARK -> tr("Dark", "Тёмная")
    ThemeMode.OLED -> "OLED"
}

fun modeName(m: ThemeMode): String = modeLabel(m)

fun paletteName(id: String): String = when (id) {
    "dynamic" -> tr("Phone colors", "Цвета телефона")
    "custom" -> tr("My color", "Мой цвет")
    else -> InkAccents.find(id)?.label ?: id
}

// ---------- theme cards: a tiny phone drawn with that theme's own colors ----------

@Composable
private fun MiniPhone(c: InkColors, modifier: Modifier = Modifier) {
    Column(
        modifier.background(c.bg).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(Modifier.fillMaxWidth(0.55f).height(8.dp).clip(RoundedCornerShape(50)).background(c.surface3))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(8.dp)).background(c.primaryContainer))
            Box(Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(8.dp)).background(c.tertiaryContainer))
        }
        Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(RoundedCornerShape(50)).background(c.subtle.copy(alpha = 0.6f)))
        Box(Modifier.fillMaxWidth(0.5f).height(5.dp).clip(RoundedCornerShape(50)).background(c.subtle.copy(alpha = 0.4f)))
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(50)).background(c.primary))
    }
}

@Composable
private fun ThemeCard(mode: ThemeMode, cfg: ThemeConfig, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Ink.colors
    val ctx = LocalContext.current
    val light = remember(cfg, mode) { buildInkColors(cfg.copy(mode = ThemeMode.LIGHT), false, false, ctx) }
    val dark = remember(cfg, mode) {
        buildInkColors(cfg.copy(mode = if (mode == ThemeMode.SYSTEM) ThemeMode.DARK else mode), true, mode == ThemeMode.OLED, ctx)
    }
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .inkClick(onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = modeLabel(mode)
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(116.dp)
                .clip(shape)
                .border(if (selected) 3.dp else 1.dp, if (selected) c.primary else c.outline, shape)
        ) {
            if (mode == ThemeMode.LIGHT) {
                MiniPhone(light, Modifier.fillMaxSize())
            } else if (mode == ThemeMode.SYSTEM) {
                MiniPhone(light, Modifier.fillMaxSize())
                MiniPhone(
                    dark,
                    Modifier.fillMaxSize().drawWithContent {
                        clipRect(left = size.width / 2f) { this@drawWithContent.drawContent() }
                    }
                )
            } else {
                MiniPhone(dark, Modifier.fillMaxSize())
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).background(c.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) { InkText("✓", size = 12, weight = FontWeight.Bold, color = c.onPrimary) }
            }
        }
        Spacer(Modifier.height(8.dp))
        InkText(modeLabel(mode), size = 13, weight = if (selected) FontWeight.Medium else FontWeight.Normal, color = if (selected) c.primary else c.subtle, maxLines = 1)
    }
}

// ---------- palette dots: three colors in one circle, the chosen one turns into a cookie ----------

private class PaletteItem(val id: String, val label: String, val brush: Brush?)

@Composable
private fun PaletteDot(item: PaletteItem, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Ink.colors
    val m = Ink.motion
    val dark = c.dark
    val cols = remember(item.id, dark) {
        buildInkColors(ThemeConfig(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, accent = item.id), dark, false, null)
    }
    val t by animateFloatAsState(if (selected) 1f else 0f, m.bouncy<Float>(), label = "dot")
    val shape: Shape = MorphShape(IconShape.CIRCLE, IconShape.COOKIE, t)
    Column(
        modifier
            .inkClick(onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = item.label
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(58.dp).clip(shape), contentAlignment = Alignment.Center) {
            val b = item.brush
            if (b != null) {
                Box(Modifier.fillMaxSize().background(b))
            } else {
                Box(
                    Modifier.fillMaxSize().drawBehind {
                        drawRect(cols.primaryContainer)
                        drawArc(cols.primary, -90f, 120f, true)
                        drawArc(cols.secondary, 30f, 120f, true)
                        drawArc(cols.tertiary, 150f, 120f, true)
                        drawCircle(cols.primaryContainer, radius = size.minDimension * 0.17f)
                    }
                )
            }
            if (selected) {
                Box(Modifier.size(28.dp).background(Color(0xCC000000), CircleShape), contentAlignment = Alignment.Center) {
                    InkText("✓", size = 15, weight = FontWeight.Bold, color = Color.White)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        InkText(item.label, size = 11, color = if (selected) c.text else c.subtle, align = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun PaletteGrid(items: List<PaletteItem>, current: String, onPick: (String) -> Unit) {
    items.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { it2 -> PaletteDot(it2, it2.id == current, Modifier.weight(1f)) { onPick(it2.id) } }
            for (k in row.size until 4) Spacer(Modifier.weight(1f))
        }
    }
}

private val HUE_BRUSH = Brush.horizontalGradient(
    listOf(
        Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
        Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000)
    )
)

// ---------- shape pickers ----------

@Composable
private fun IconShapeChoice(kind: IconShape, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Ink.colors
    val shape = PolarShape(kind)
    Column(
        modifier
            .inkClick(onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = label
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(52.dp)
                .background(if (selected) c.primary else c.primaryContainer, shape)
                .border(if (selected) 3.dp else 0.dp, if (selected) c.text else Color.Transparent, shape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) InkText("✓", size = 18, weight = FontWeight.Bold, color = c.onPrimary)
        }
        Spacer(Modifier.height(6.dp))
        InkText(label, size = 11, color = if (selected) c.text else c.subtle, align = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun HeroShapeChoice(shape: Shape, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Ink.colors
    Column(
        modifier
            .inkClick(onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = label
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(if (selected) c.primary else c.primaryContainer, shape)
                .border(if (selected) 3.dp else 0.dp, if (selected) c.text else Color.Transparent, shape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) InkText("✓", size = 18, weight = FontWeight.Bold, color = c.onPrimary)
        }
        Spacer(Modifier.height(6.dp))
        InkText(label, size = 11, color = if (selected) c.text else c.subtle, align = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun FontChoice(id: String, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Ink.colors
    val shape = RoundedCornerShape(24.dp)
    val fam = InkFonts.family(id)
    val fg = if (selected) c.onPrimaryContainer else c.text
    Column(
        modifier
            .inkClick(onClick = onClick)
            .clip(shape)
            .background(if (selected) c.primaryContainer else c.surface2)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.outline, shape)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = label
            }
            .padding(horizontal = 10.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Aa", fontFamily = fam, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
        Text("Яя 123", fontFamily = fam, fontSize = 15.sp, color = fg.copy(alpha = 0.8f), maxLines = 1)
        Spacer(Modifier.height(8.dp))
        Text((if (selected) "✓ " else "") + label, fontFamily = fam, fontSize = 13.sp, color = fg, maxLines = 1)
    }
}

// ---------- studio: one calm page (it scrolls), small tiles, a small rounded window for each topic ----------

private enum class StudioTab { MODE, COLORS, FONT, SHAPES, MOTION }

@Composable
private fun Rise(i: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val m = Ink.motion
    var shown by remember { mutableStateOf(!m.animated) }
    LaunchedEffect(Unit) { shown = true }
    val k by animateFloatAsState(
        if (shown) 1f else 0f,
        tween(320, delayMillis = if (m.animated) i * 45 else 0),
        label = "rise"
    )
    Box(modifier.graphicsLayer { alpha = k; translationY = (1f - k) * 40f }) { content() }
}

// Shows its content smaller (the preview) and takes only the smaller height.
@Composable
private fun ScaledBox(scale: Float, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(
        content = {
            Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }) { content() }
        },
        modifier = modifier
    ) { ms, cs ->
        val fullW = (cs.maxWidth / scale).toInt()
        val p = ms[0].measure(Constraints(minWidth = fullW, maxWidth = fullW, minHeight = 0, maxHeight = Constraints.Infinity))
        layout(cs.maxWidth, (p.height * scale).toInt()) { p.place(0, 0) }
    }
}

private class ThemeTint(val tile: Color, val blob: Color, val fg: Color, val badge: Color)
private fun themeTint(h: Float, dark: Boolean): ThemeTint =
    if (dark) ThemeTint(hsl(h, 0.28f, 0.20f), hsl(h, 0.30f, 0.27f), hsl(h, 0.75f, 0.88f), hsl(h, 0.30f, 0.31f))
    else ThemeTint(hsl(h, 0.62f, 0.90f), hsl(h, 0.55f, 0.82f), hsl(h, 0.60f, 0.24f), hsl(h, 0.55f, 0.80f))

// ---------- InkWave's own look for the Theme tiles: soft ink waves inside, and the real choice shown ----------

private val LocalTileWave = compositionLocalOf<() -> Float> { { 0f } }

// One slow clock for all tile waves. It only runs while Ink wave background is on and the screen is visible.
@Composable
private fun TileWaveHost(content: @Composable () -> Unit) {
    val m = Ink.motion
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var visible by remember { mutableStateOf(true) }
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) visible = true
            if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) visible = false
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val inf = rememberInfiniteTransition(label = "tileWaves")
    val ph by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "ph")
    val on = m.bgFx
    CompositionLocalProvider(LocalTileWave provides { if (on && visible) ph else 0f }) { content() }
}

private fun DrawScope.drawTileWaves(c1: Color, c2: Color, phase: Float, seed: Int) {
    val w = size.width
    val h = size.height
    val twoPi = (2.0 * PI).toFloat()
    val a = phase * twoPi
    for (layer in 0..1) {
        val base = h * (if (layer == 0) 0.64f else 0.76f)
        val amp = h * (if (layer == 0) 0.07f else 0.055f)
        val dir = if (layer == 0) 1f else -1f
        val freq = if (layer == 0) 1.3f else 1.8f
        val p = Path()
        p.moveTo(0f, h)
        p.lineTo(0f, base)
        val step = w / 28f
        var x = 0f
        while (x < w + step) {
            val xx = if (x > w) w else x
            p.lineTo(xx, base + amp * sin(xx / w * twoPi * freq + dir * a + seed * 0.9f))
            x += step
        }
        p.lineTo(w, h)
        p.close()
        drawPath(p, if (layer == 0) c1 else c2)
    }
}

@Composable
private fun TinyPhone(c: InkColors, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier.clip(shape).background(c.bg).border(1.dp, c.outline, shape).padding(5.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(Modifier.fillMaxWidth(0.6f).height(4.dp).clip(RoundedCornerShape(50)).background(c.surface3))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(c.primaryContainer))
            Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(c.tertiaryContainer))
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)).background(c.primary))
    }
}

@Composable
private fun ModeLive(cfg: ThemeConfig) {
    val ctx = LocalContext.current
    val light = remember(cfg) { buildInkColors(cfg.copy(mode = ThemeMode.LIGHT), false, false, ctx) }
    val dark = remember(cfg) {
        buildInkColors(cfg.copy(mode = if (cfg.mode == ThemeMode.SYSTEM) ThemeMode.DARK else cfg.mode), true, cfg.mode == ThemeMode.OLED, ctx)
    }
    when (cfg.mode) {
        ThemeMode.LIGHT -> TinyPhone(light, Modifier.size(40.dp, 58.dp))
        ThemeMode.SYSTEM -> Box(Modifier.size(62.dp, 64.dp)) {
            TinyPhone(light, Modifier.align(Alignment.TopStart).size(38.dp, 56.dp))
            TinyPhone(dark, Modifier.align(Alignment.BottomEnd).size(38.dp, 56.dp))
        }
        else -> TinyPhone(dark, Modifier.size(40.dp, 58.dp))
    }
}

@Composable
private fun ColorsLive() {
    val c = Ink.colors
    val ring = Color.White.copy(alpha = 0.7f)
    Box(Modifier.size(58.dp, 34.dp)) {
        Box(Modifier.size(28.dp).align(Alignment.CenterStart).background(c.primary, CircleShape).border(2.dp, ring, CircleShape))
        Box(Modifier.size(28.dp).align(Alignment.Center).background(c.secondary, CircleShape).border(2.dp, ring, CircleShape))
        Box(Modifier.size(28.dp).align(Alignment.CenterEnd).background(c.tertiary, CircleShape).border(2.dp, ring, CircleShape))
    }
}

@Composable
private fun StudioTile(label: String, value: String, icon: IconKind?, glyph: String, hue: Float, variant: Int, modifier: Modifier, minH: Dp = 112.dp, live: (@Composable (Color) -> Unit)? = null, onClick: () -> Unit) {
    val c = Ink.colors
    val t = if (hue < 0f) ThemeTint(c.surface3, c.outline.copy(alpha = 0.35f), c.text, c.surface2) else themeTint(hue, c.dark)
    val wave = LocalTileWave.current
    Column(
        modifier
            .heightIn(min = minH)
            .inkClick(onClick = onClick)
            .clip(RoundedCornerShape(32.dp))
            .background(t.tile)
            .drawBehind { drawTileWaves(t.blob, t.blob.copy(alpha = 0.55f), wave(), variant) }
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(18.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(48.dp).background(t.badge, PolarShape(Ink.cfg.iconShape)), contentAlignment = Alignment.Center) {
                if (icon != null) InkIcon(icon, t.fg, Modifier.size(24.dp)) else InkText(glyph, size = 22, weight = FontWeight.Bold, color = t.fg)
            }
            Spacer(Modifier.weight(1f))
            if (live != null) live(t.fg)
        }
        Spacer(Modifier.height(12.dp))
        Column {
            InkText(label, size = 20, weight = FontWeight.Medium, color = t.fg, maxLines = 1)
            InkText(value, size = 13, color = t.fg.copy(alpha = 0.8f), maxLines = 2)
        }
    }
}

@Composable
fun StudioScreen(
    cfg: ThemeConfig,
    onChange: (ThemeConfig) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit,
    onBackHook: (() -> Boolean) -> Unit = {}
) {
    val c = Ink.colors
    val m = Ink.motion
    val ctx = LocalContext.current
    val dynamicOk = Build.VERSION.SDK_INT >= 31
    var classic by remember { mutableStateOf(HomePrefs.classic(ctx)) }
    var sheet by remember { mutableStateOf<StudioTab?>(null) }
    var last by remember { mutableStateOf(StudioTab.MODE) }
    fun openTab(t: StudioTab) { last = t; sheet = t }
    SideEffect { onBackHook { if (sheet != null) { sheet = null; true } else false } }

    val standard = InkAccents.standard.map { PaletteItem(it.id, it.label, null) }
    val premium = InkAccents.premium.map { PaletteItem(it.id, it.label, null) }
    val special = ArrayList<PaletteItem>()
    if (dynamicOk) {
        special.add(PaletteItem("dynamic", tr("Phone colors", "Цвета телефона"), Brush.linearGradient(listOf(c.primary, c.secondary, c.tertiary))))
    }
    special.add(
        PaletteItem(
            "custom", tr("My color", "Мой цвет"),
            Brush.sweepGradient(
                listOf(
                    Color(0xFFFF4D4D), Color(0xFFFFD84D), Color(0xFF4DFF88),
                    Color(0xFF4DD2FF), Color(0xFF8B4DFF), Color(0xFFFF4DD2), Color(0xFFFF4D4D)
                )
            )
        )
    )

    fun pick(id: String) {
        var n = cfg.copy(accent = id)
        if (id == "custom") {
            val a = InkAccents.find(cfg.accent)
            if (a != null) n = n.copy(cHue = a.hue, cSat = a.sat, cHue2 = a.hue2, cHue3 = a.hue3)
        }
        onChange(n)
    }

    val iconNames = listOf(
        tr("Cookie", "Печенье"), tr("Flower", "Цветок"), tr("Squircle", "Сквиркл"),
        tr("Circle", "Круг"), tr("Square", "Квадрат")
    )
    val heroKinds = HeroShape.values().toList()
    val heroNames = listOf(
        tr("Auto", "Авто"), tr("Asymmetric", "Асимметрия"), tr("Soft", "Мягкая"),
        tr("Wavy", "Волна"), tr("Cut corner", "Срез"), tr("Sharp", "Строгая")
    )
    val autoHero = inkShapes(cfg.shape).hero
    val styleNames = listOf(
        tr("Classic", "Классика"), tr("Soft", "Мягкая"), tr("Expressive", "Экспрессия"),
        tr("Rounded", "Округлая"), tr("Pill", "Таблетка"), tr("Sharp", "Строгая")
    )
    val motionNames = listOf(tr("Full", "Полные"), tr("Reduced", "Сниженные"), tr("Off", "Выкл"))
    val fontIds = InkFonts.ids.toList()
    val fontNames = listOf(tr("System", "Системный"), "Nunito", "Manrope", "Comfortaa")
    val fontIndex = fontIds.indexOf(cfg.font)
    val fontValue = if (fontIndex >= 0) fontNames.getOrElse(fontIndex) { cfg.font } else cfg.font

    val titles = mapOf(
        StudioTab.MODE to tr("Mode", "Режим"),
        StudioTab.COLORS to tr("Colors", "Цвета"),
        StudioTab.FONT to tr("Font", "Шрифт"),
        StudioTab.SHAPES to tr("Shapes", "Формы"),
        StudioTab.MOTION to tr("Motion and feel", "Анимации и отклик")
    )
    val shortNames = mapOf(
        StudioTab.MODE to tr("Mode", "Режим"),
        StudioTab.COLORS to tr("Colors", "Цвета"),
        StudioTab.FONT to tr("Font", "Шрифт"),
        StudioTab.SHAPES to tr("Shapes", "Формы"),
        StudioTab.MOTION to tr("Motion", "Анимации")
    )
    val sheetBg = lerp(c.bg, c.primaryContainer, 0.55f)
    val sheetShape = RoundedCornerShape(34.dp)
    val maxSheet = LocalConfiguration.current.screenHeightDp.dp * 0.78f

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(lerp(c.bg, c.primaryContainer, 0.7f), c.bg)))
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp, bottom = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(40.dp).background(c.primary.copy(alpha = 0.22f), PolarShape(Ink.cfg.iconShape)),
                        contentAlignment = Alignment.Center
                    ) { InkIcon(IconKind.DROP, c.onPrimaryContainer, Modifier.size(22.dp)) }
                    Column {
                        InkText(tr("Make it yours", "Сделайте своим"), size = 24, weight = FontWeight.Medium, color = c.onPrimaryContainer)
                        InkText(
                            tr("Theme, shapes, motion and density", "Тема, формы, анимации и плотность"),
                            size = 13, color = c.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Rise(0) { ScaledBox(0.74f, Modifier.fillMaxWidth()) { MiniHome() } }
                Spacer(Modifier.height(16.dp))
                val tileValue = mapOf(
                    StudioTab.MODE to modeLabel(cfg.mode),
                    StudioTab.COLORS to paletteName(cfg.accent),
                    StudioTab.FONT to fontValue,
                    StudioTab.SHAPES to styleNames.getOrElse(cfg.shape.ordinal) { "" },
                    StudioTab.MOTION to motionNames.getOrElse(cfg.motion.ordinal) { "" }
                )
                TileWaveHost {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Rise(1) {
                            StudioTile(shortNames.getValue(StudioTab.MODE), tileValue.getValue(StudioTab.MODE), IconKind.CONTRAST, "", 270f, 0, Modifier.fillMaxWidth(), 112.dp, live = { _ -> ModeLive(cfg) }) { openTab(StudioTab.MODE) }
                        }
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Rise(2, Modifier.weight(1f).fillMaxHeight()) {
                                StudioTile(shortNames.getValue(StudioTab.COLORS), tileValue.getValue(StudioTab.COLORS), IconKind.DROP, "", 335f, 1, Modifier.fillMaxSize(), 150.dp, live = { _ -> ColorsLive() }) { openTab(StudioTab.COLORS) }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Rise(3) {
                                    StudioTile(
                                        shortNames.getValue(StudioTab.FONT), tileValue.getValue(StudioTab.FONT), IconKind.SPARK, "", 195f, 2, Modifier.fillMaxWidth(), 110.dp,
                                        live = { fg -> Text("Aa", fontFamily = InkFonts.family(cfg.font), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1) }
                                    ) { openTab(StudioTab.FONT) }
                                }
                                Rise(4) {
                                    StudioTile(
                                        shortNames.getValue(StudioTab.SHAPES), tileValue.getValue(StudioTab.SHAPES), IconKind.SHAPES, "", 125f, 4, Modifier.fillMaxWidth(), 110.dp,
                                        live = { fg -> Box(Modifier.size(40.dp).background(fg.copy(alpha = 0.85f), PolarShape(cfg.iconShape))) }
                                    ) { openTab(StudioTab.SHAPES) }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Rise(5, Modifier.weight(1f).fillMaxHeight()) {
                                StudioTile(shortNames.getValue(StudioTab.MOTION), tileValue.getValue(StudioTab.MOTION), IconKind.WAVE, "", 40f, 5, Modifier.fillMaxSize(), 112.dp) { openTab(StudioTab.MOTION) }
                            }
                            Rise(6, Modifier.weight(1f).fillMaxHeight()) {
                                StudioTile(tr("Reset", "Сброс"), tr("Default look", "Как было"), null, "↺", -1f, 6, Modifier.fillMaxSize(), 112.dp) { onReset() }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                InkText(
                    tr("Tap a square to change it. Your choice is saved on this phone and used by every InkWave screen.", "Нажмите на квадрат, чтобы изменить. Выбор сохраняется на этом телефоне и используется на всех экранах InkWave."),
                    size = 13, color = c.onPrimaryContainer.copy(alpha = 0.75f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(c.surface2)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InkButton(tr("Cancel", "Отмена"), onCancel, Modifier.weight(1f), filled = false)
                InkButton(tr("Apply", "Применить"), onApply, Modifier.weight(1f), filled = true, hap = Hap.SUCCESS)
            }
        }

        // dim background, tap to close
        AnimatedVisibility(
            visible = sheet != null,
            enter = if (m.animated) fadeIn(tween(220)) else EnterTransition.None,
            exit = if (m.animated) fadeOut(tween(200)) else ExitTransition.None
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f))
                    .pointerInput(Unit) { detectTapGestures { sheet = null } }
            )
        }

        // the small rounded window
        AnimatedVisibility(
            visible = sheet != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = if (m.animated) slideInVertically(tween(380)) { it / 2 } + fadeIn(tween(260)) + scaleIn(tween(380), initialScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 1f)) else EnterTransition.None,
            exit = if (m.animated) slideOutVertically(tween(260)) { it / 2 } + fadeOut(tween(200)) + scaleOut(tween(260), targetScale = 0.94f, transformOrigin = TransformOrigin(0.5f, 1f)) else ExitTransition.None
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 10.dp)
                    .heightIn(max = maxSheet)
                    .clip(sheetShape)
                    .background(sheetBg)
                    .border(1.dp, c.primary.copy(alpha = 0.18f), sheetShape)
                    .pointerInput(Unit) { detectTapGestures { } }
            ) {
                Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(50)).background(c.outline))
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InkText(titles.getValue(last), size = 22, weight = FontWeight.Medium, color = c.text, modifier = Modifier.weight(1f))
                    Box(
                        Modifier
                            .size(40.dp)
                            .inkClick { sheet = null }
                            .background(c.primary.copy(alpha = 0.14f), CircleShape)
                            .semantics { contentDescription = tr("Close", "Закрыть") },
                        contentAlignment = Alignment.Center
                    ) { InkText("✕", size = 16, weight = FontWeight.Bold, color = c.text) }
                }
                Box(Modifier.weight(1f, fill = false)) {
                    key(last) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp)
                                .padding(top = 14.dp, bottom = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            when (last) {
                                StudioTab.MODE -> {
                                    ThemeMode.values().toList().chunked(3).forEachIndexed { ri, row ->
                                        Rise(ri) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                row.forEach { md ->
                                                    ThemeCard(md, cfg, cfg.mode == md, Modifier.weight(1f)) { onChange(cfg.copy(mode = md)) }
                                                }
                                                for (k in row.size until 3) Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }

                                StudioTab.COLORS -> {
                                    Rise(0) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            InkText(tr("Colors", "Цвета"), size = 13, color = c.subtle)
                                            PaletteGrid(standard, cfg.accent) { pick(it) }
                                        }
                                    }
                                    Rise(1) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            InkText(tr("Premium", "Премиум"), size = 13, color = c.subtle)
                                            PaletteGrid(premium, cfg.accent) { pick(it) }
                                        }
                                    }
                                    Rise(2) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            InkText(tr("Special", "Особые"), size = 13, color = c.subtle)
                                            PaletteGrid(special, cfg.accent) { pick(it) }
                                        }
                                    }
                                    AnimatedVisibility(
                                        visible = cfg.accent == "custom",
                                        enter = if (m.animated) fadeIn() + expandVertically() else EnterTransition.None,
                                        exit = if (m.animated) fadeOut() + shrinkVertically() else ExitTransition.None
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            InkText(tr("My color", "Мой цвет"), size = 13, color = c.subtle)
                                            InkSlider(tr("Main color", "Основной цвет"), cfg.cHue, 0f, 360f, HUE_BRUSH) { onChange(cfg.copy(cHue = it)) }
                                            InkSlider(tr("Second color", "Второй цвет"), cfg.cHue2, 0f, 360f, HUE_BRUSH) { onChange(cfg.copy(cHue2 = it)) }
                                            InkSlider(tr("Third color", "Третий цвет"), cfg.cHue3, 0f, 360f, HUE_BRUSH) { onChange(cfg.copy(cHue3 = it)) }
                                            InkSlider(
                                                tr("Color strength", "Насыщенность"), cfg.cSat, 0f, 1f,
                                                Brush.horizontalGradient(listOf(hsl(cfg.cHue, 0f, 0.6f), hsl(cfg.cHue, 1f, 0.6f)))
                                            ) { onChange(cfg.copy(cSat = it)) }
                                            InkSlider(
                                                tr("Background tint", "Оттенок фона"), cfg.bgTint, 0f, 1f,
                                                Brush.horizontalGradient(listOf(c.surface3, hsl(cfg.cHue, 0.6f, if (c.dark) 0.25f else 0.85f)))
                                            ) { onChange(cfg.copy(bgTint = it)) }
                                        }
                                    }
                                }

                                StudioTab.FONT -> {
                                    fontIds.indices.chunked(2).forEachIndexed { ri, row ->
                                        Rise(ri) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                row.forEach { i ->
                                                    FontChoice(fontIds[i], fontNames.getOrElse(i) { fontIds[i] }, cfg.font == fontIds[i], Modifier.weight(1f)) {
                                                        onChange(cfg.copy(font = fontIds[i]))
                                                    }
                                                }
                                                for (k in row.size until 2) Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }

                                StudioTab.SHAPES -> {
                                    Rise(0) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            InkText(tr("Corner style", "Скругления"), size = 13, color = c.subtle)
                                            styleNames.indices.chunked(2).forEach { row ->
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    row.forEach { i ->
                                                        InkChip(styleNames[i], cfg.shape.ordinal == i, { onChange(cfg.copy(shape = ShapeStyle.values()[i])) }, Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Rise(1) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            InkText(tr("Icon shape", "Форма значков"), size = 13, color = c.subtle)
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                val kinds = IconShape.values()
                                                for (i in kinds.indices) {
                                                    IconShapeChoice(kinds[i], iconNames[i], cfg.iconShape == kinds[i], Modifier.weight(1f)) { onChange(cfg.copy(iconShape = kinds[i])) }
                                                }
                                            }
                                        }
                                    }
                                    Rise(2) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            InkText(tr("Scan card shape", "Форма карточки скана"), size = 13, color = c.subtle)
                                            heroKinds.indices.toList().chunked(3).forEach { row ->
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    row.forEach { i ->
                                                        HeroShapeChoice(heroShapeOf(heroKinds[i], autoHero), heroNames[i], cfg.heroShape == heroKinds[i], Modifier.weight(1f)) {
                                                            onChange(cfg.copy(heroShape = heroKinds[i]))
                                                        }
                                                    }
                                                    for (k in row.size until 3) Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }

                                StudioTab.MOTION -> {
                                    Rise(0) {
                                        InkSegmented(
                                            listOf(tr("Full", "Полные"), tr("Reduced", "Сниженные"), tr("Off", "Выкл")),
                                            cfg.motion.ordinal
                                        ) { onChange(cfg.copy(motion = MotionMode.values()[it])) }
                                    }
                                    Rise(1) {
                                        InkGroup {
                                            InkToggleRow(
                                                RowPos.FIRST, tr("Haptic feedback", "Вибро отклик"),
                                                tr("Small taps when you press things", "Лёгкие касания при нажатии"),
                                                cfg.haptics, { onChange(cfg.copy(haptics = it)) }
                                            ) { InkIcon(IconKind.HAPTIC, c.onPrimaryContainer, Modifier.size(24.dp)) }
                                            InkToggleRow(
                                                RowPos.MIDDLE, tr("Ink wave background", "Фон с чернильными волнами"),
                                                tr("Off automatically in Performance mode", "Выключается в режиме скорости"),
                                                cfg.bgFx, { onChange(cfg.copy(bgFx = it)) }
                                            ) { InkIcon(IconKind.WAVE, c.onPrimaryContainer, Modifier.size(24.dp)) }
                                            InkToggleRow(
                                                RowPos.MIDDLE, tr("Moving shapes", "Движущиеся фигуры"),
                                                tr("Settings tiles turn and change form slowly. Needs Full motion.", "Плитки настроек медленно вращаются и меняют форму. Нужны полные анимации."),
                                                cfg.shapesMove, { onChange(cfg.copy(shapesMove = it)) }
                                            ) { InkIcon(IconKind.SHAPES, c.onPrimaryContainer, Modifier.size(24.dp)) }
                                            InkToggleRow(
                                                RowPos.MIDDLE, tr("Compact mode", "Компактный режим"),
                                                tr("Smaller rows with denser spacing", "Меньше отступы, плотнее список"),
                                                cfg.compact, { onChange(cfg.copy(compact = it)) }
                                            ) { InkIcon(IconKind.COMPACT, c.onPrimaryContainer, Modifier.size(24.dp)) }
                                            InkToggleRow(
                                                RowPos.LAST, tr("High contrast", "Высокая контрастность"),
                                                tr("Clearer text and borders", "Более чёткий текст и границы"),
                                                cfg.highContrast, { onChange(cfg.copy(highContrast = it)) }
                                            ) { InkIcon(IconKind.CONTRAST, c.onPrimaryContainer, Modifier.size(24.dp)) }
                                        }
                                    }
                                    Rise(2) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            InkText(tr("Performance", "Производительность"), size = 13, color = c.subtle)
                                            val perfNames = listOf(
                                                tr("Quality", "Качество"), tr("Balanced", "Баланс"),
                                                tr("Performance", "Скорость"), tr("Battery saver", "Экономия")
                                            )
                                            perfNames.indices.chunked(2).forEach { row ->
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    row.forEach { i ->
                                                        InkChip(perfNames[i], cfg.perf.ordinal == i, { onChange(cfg.copy(perf = PerfMode.values()[i])) }, Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Rise(3) {
                                        InkGroup {
                                            InkToggleRow(
                                                RowPos.ONLY, tr("Classic home screen", "Классический главный экран"),
                                                tr("Use the older home. Takes effect next time you open InkWave.", "Старый главный экран. Вступит в силу при следующем запуске."),
                                                classic, {
                                                    classic = it
                                                    HomePrefs.setClassic(ctx, it)
                                                }
                                            ) { InkIcon(IconKind.HOME, c.onPrimaryContainer, Modifier.size(24.dp)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
