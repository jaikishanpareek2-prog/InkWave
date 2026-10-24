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

// Look & feel (Theme Studio): theme cards, palettes, shapes, motion. Everything changes live.
// Cancel keeps the old look. Apply saves it for every InkWave screen that uses InkWaveTheme.

class ThemeStudioActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                    onCancel = { finish() }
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
                Box(Modifier.fillMaxSize().background(cols.primaryContainer), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(36.dp).background(cols.primary, CircleShape))
                }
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
    val shape = Ink.shapes.medium
    val fam = InkFonts.family(id)
    val fg = if (selected) c.onPrimaryContainer else c.text
    Row(
        modifier
            .clip(shape)
            .background(if (selected) c.primaryContainer else c.surface2)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.outline, shape)
            .inkClick(onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = label
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text((if (selected) "✓ " else "") + label, fontFamily = fam, fontSize = 15.sp, color = fg, maxLines = 1, modifier = Modifier.weight(1f))
        Text("Aa Яя 123", fontFamily = fam, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
    }
}

// ---------- tabbed studio: preview on top, small tabs, one calm panel at a time ----------

private enum class StudioTab { MODE, COLORS, FONT, SHAPES, MOTION }

@Composable
private fun Rise(i: Int, content: @Composable () -> Unit) {
    val m = Ink.motion
    var shown by remember { mutableStateOf(!m.animated) }
    LaunchedEffect(Unit) { shown = true }
    val k by animateFloatAsState(
        if (shown) 1f else 0f,
        tween(320, delayMillis = if (m.animated) i * 45 else 0),
        label = "rise"
    )
    Box(Modifier.graphicsLayer { alpha = k; translationY = (1f - k) * 40f }) { content() }
}

@Composable
private fun StudioTabPill(label: String, icon: IconKind, selected: Boolean, onClick: () -> Unit) {
    val c = Ink.colors
    val bg by animateColorAsState(if (selected) c.primary else c.bg.copy(alpha = 0.6f), label = "tabBg")
    val fg by animateColorAsState(if (selected) c.onPrimary else c.onPrimaryContainer, label = "tabFg")
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .inkClick(onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = label
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InkIcon(icon, fg, Modifier.size(18.dp))
        InkText(label, size = 14, weight = if (selected) FontWeight.Medium else FontWeight.Normal, color = fg, maxLines = 1)
    }
}

@Composable
fun StudioScreen(
    cfg: ThemeConfig,
    onChange: (ThemeConfig) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit
) {
    val c = Ink.colors
    val m = Ink.motion
    val ctx = LocalContext.current
    val dynamicOk = Build.VERSION.SDK_INT >= 31
    var classic by remember { mutableStateOf(HomePrefs.classic(ctx)) }
    var tab by remember { mutableStateOf(StudioTab.MODE) }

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

    val tabInfo = listOf(
        Triple(StudioTab.MODE, tr("Mode", "Режим"), IconKind.CONTRAST),
        Triple(StudioTab.COLORS, tr("Colors", "Цвета"), IconKind.DROP),
        Triple(StudioTab.FONT, tr("Font", "Шрифт"), IconKind.SPARK),
        Triple(StudioTab.SHAPES, tr("Shapes", "Формы"), IconKind.SHAPES),
        Triple(StudioTab.MOTION, tr("Motion", "Анимации"), IconKind.WAVE)
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(c.primaryContainer, c.primaryContainer.copy(alpha = 0.7f))))
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp).padding(top = 12.dp)) {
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
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))) { MiniHome() }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tabInfo.forEach { ti ->
                        StudioTabPill(ti.second, ti.third, tab == ti.first) { tab = ti.first }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .background(c.bg)
            ) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    key(tab) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp)
                                .padding(top = 28.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            when (tab) {
                                StudioTab.MODE -> {
                                    Rise(0) { InkText(tr("Mode", "Режим"), size = 22, weight = FontWeight.Medium, color = c.text) }
                                    ThemeMode.values().toList().chunked(3).forEachIndexed { ri, row ->
                                        Rise(ri + 1) {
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
                                    Rise(0) { InkText(tr("Colors", "Цвета"), size = 22, weight = FontWeight.Medium, color = c.text) }
                                    Rise(1) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            InkText(tr("Colors", "Цвета"), size = 13, color = c.subtle)
                                            PaletteGrid(standard, cfg.accent) { pick(it) }
                                        }
                                    }
                                    Rise(2) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            InkText(tr("Premium", "Премиум"), size = 13, color = c.subtle)
                                            PaletteGrid(premium, cfg.accent) { pick(it) }
                                        }
                                    }
                                    Rise(3) {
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
                                    Rise(0) { InkText(tr("Font", "Шрифт"), size = 22, weight = FontWeight.Medium, color = c.text) }
                                    val fontIds = InkFonts.ids
                                    val fontNames = listOf(tr("System", "Системный"), "Nunito", "Manrope", "Comfortaa")
                                    fontIds.forEachIndexed { i, fid ->
                                        Rise(i + 1) {
                                            FontChoice(fid, fontNames.getOrElse(i) { fid }, cfg.font == fid, Modifier.fillMaxWidth()) {
                                                onChange(cfg.copy(font = fid))
                                            }
                                        }
                                    }
                                }

                                StudioTab.SHAPES -> {
                                    Rise(0) { InkText(tr("Shapes", "Формы"), size = 22, weight = FontWeight.Medium, color = c.text) }
                                    Rise(1) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            InkText(tr("Corner style", "Скругления"), size = 13, color = c.subtle)
                                            val styleNames = listOf(
                                                tr("Classic", "Классика"), tr("Soft", "Мягкая"), tr("Expressive", "Экспрессия"),
                                                tr("Rounded", "Округлая"), tr("Pill", "Таблетка"), tr("Sharp", "Строгая")
                                            )
                                            styleNames.indices.chunked(2).forEach { row ->
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    row.forEach { i ->
                                                        InkChip(styleNames[i], cfg.shape.ordinal == i, { onChange(cfg.copy(shape = ShapeStyle.values()[i])) }, Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Rise(2) {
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
                                    Rise(3) {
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
                                    Rise(0) { InkText(tr("Motion and feel", "Анимации и отклик"), size = 22, weight = FontWeight.Medium, color = c.text) }
                                    Rise(1) {
                                        InkSegmented(
                                            listOf(tr("Full", "Полные"), tr("Reduced", "Сниженные"), tr("Off", "Выкл")),
                                            cfg.motion.ordinal
                                        ) { onChange(cfg.copy(motion = MotionMode.values()[it])) }
                                    }
                                    Rise(2) {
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
                                    Rise(3) {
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
                                    Rise(4) {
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
                                    Rise(5) {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            InkButton(tr("Reset to defaults", "Сбросить по умолчанию"), onReset, Modifier.fillMaxWidth(), filled = false)
                                            InkText(
                                                tr("Your choice is saved on this phone and used by every new InkWave screen.", "Ваш выбор сохраняется на этом телефоне и используется всеми новыми экранами InkWave."),
                                                size = 13, color = c.subtle
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(c.outline)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.bg)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    InkButton(tr("Cancel", "Отмена"), onCancel, Modifier.weight(1f), filled = false)
                    InkButton(tr("Apply", "Применить"), onApply, Modifier.weight(1f), filled = true, hap = Hap.SUCCESS)
                }
            }
        }
    }
}
