package com.inkwave.app

import android.app.Activity
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

// Theme Studio: pick mode, color, shape, motion and performance with a live preview.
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

private class SwatchItem(val id: String, val label: String, val color: Color?, val brush: Brush?)

@Composable
private fun Swatch(item: SwatchItem, selected: Boolean, onClick: () -> Unit) {
    val c = Ink.colors
    val m = Ink.motion
    val sz by animateDpAsState(if (selected) 56.dp else 48.dp, m.bouncy(), label = "sw")
    Column(
        modifier = Modifier
            .width(76.dp)
            .inkClick(onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = item.label
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
            val shape: Shape = if (selected) CookieShape(9, 0.07f) else CircleShape
            val b = item.brush
            val base = Modifier.size(sz).clip(shape)
            val filled = if (b != null) base.background(b, shape) else base.background(item.color ?: c.primary, shape)
            Box(filled, contentAlignment = Alignment.Center) {
                if (selected) InkText("✓", size = 20, weight = FontWeight.Bold, color = Color(0xFF101010))
            }
        }
        Spacer(Modifier.height(4.dp))
        InkText(
            item.label, size = 11,
            color = if (selected) c.text else c.subtle,
            align = TextAlign.Center, maxLines = 2
        )
    }
}

@Composable
private fun SwatchRow(items: List<SwatchItem>, current: String, onPick: (String) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { it2 -> Swatch(it2, it2.id == current) { onPick(it2.id) } }
    }
}

private val HUE_BRUSH = Brush.horizontalGradient(
    listOf(
        Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
        Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000)
    )
)

@Composable
fun StudioScreen(
    cfg: ThemeConfig,
    onChange: (ThemeConfig) -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit
) {
    val c = Ink.colors
    val m = Ink.motion
    val ctx = LocalContext.current
    val dynamicOk = Build.VERSION.SDK_INT >= 31
    val isDark = c.dark

    fun swatchOf(a: Accent): SwatchItem = SwatchItem(a.id, a.label, hsl(a.hue, a.sat, if (isDark) 0.72f else 0.50f), null)

    val standard = InkAccents.standard.map { swatchOf(it) }
    val premium = InkAccents.premium.map { swatchOf(it) }
    val special = ArrayList<SwatchItem>()
    if (dynamicOk) {
        special.add(SwatchItem("dynamic", tr("Phone colors", "Цвета телефона"), null, Brush.linearGradient(listOf(c.primary, c.secondary, c.tertiary))))
    }
    special.add(
        SwatchItem(
            "custom", tr("My color", "Мой цвет"), null,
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

    Box(Modifier.fillMaxSize().background(c.bg)) {
        InkWaveBackdrop(Modifier.fillMaxWidth().height(260.dp))
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                InkText(tr("Theme Studio", "Студия тем"), size = 30, weight = FontWeight.Medium)
                InkText(
                    tr("Everything below changes live. Press Apply to keep it.", "Всё ниже меняется сразу. Нажмите «Применить», чтобы сохранить."),
                    size = 13, color = c.subtle
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                MiniInkPreview()

                InkSection(tr("Appearance", "Оформление")) {
                    InkSegmented(
                        listOf(tr("System", "Система"), tr("Light", "Светлая"), tr("Dark", "Тёмная"), "OLED"),
                        cfg.mode.ordinal
                    ) { onChange(cfg.copy(mode = ThemeMode.values()[it])) }
                    InkSwitchRow(
                        tr("High contrast", "Высокая контрастность"),
                        tr("Clearer text and borders", "Более чёткий текст и границы"),
                        cfg.highContrast
                    ) { onChange(cfg.copy(highContrast = it)) }
                }

                InkSection(tr("Colors", "Цвета")) {
                    SwatchRow(standard, cfg.accent) { pick(it) }
                }
                InkSection(tr("Premium palettes", "Премиум палитры")) {
                    SwatchRow(premium, cfg.accent) { pick(it) }
                }
                InkSection(tr("Special", "Особые")) {
                    SwatchRow(special, cfg.accent) { pick(it) }
                }

                AnimatedVisibility(
                    visible = cfg.accent == "custom",
                    enter = if (m.animated) fadeIn() + expandVertically() else EnterTransition.None,
                    exit = if (m.animated) fadeOut() + shrinkVertically() else ExitTransition.None
                ) {
                    InkSection(tr("My color", "Мой цвет")) {
                        InkSlider(tr("Main color", "Основной цвет"), cfg.cHue, 0f, 360f, HUE_BRUSH) { onChange(cfg.copy(cHue = it)) }
                        InkSlider(tr("Second color", "Второй цвет"), cfg.cHue2, 0f, 360f, HUE_BRUSH) { onChange(cfg.copy(cHue2 = it)) }
                        InkSlider(tr("Third color", "Третий цвет"), cfg.cHue3, 0f, 360f, HUE_BRUSH) { onChange(cfg.copy(cHue3 = it)) }
                        InkSlider(
                            tr("Color strength", "Насыщенность"), cfg.cSat, 0f, 1f,
                            Brush.horizontalGradient(listOf(hsl(cfg.cHue, 0f, 0.6f), hsl(cfg.cHue, 1f, 0.6f)))
                        ) { onChange(cfg.copy(cSat = it)) }
                        InkSlider(
                            tr("Background tint", "Оттенок фона"), cfg.bgTint, 0f, 1f,
                            Brush.horizontalGradient(listOf(c.surface3, hsl(cfg.cHue, 0.6f, if (isDark) 0.25f else 0.85f)))
                        ) { onChange(cfg.copy(bgTint = it)) }
                    }
                }

                InkSection(tr("Shapes", "Формы")) {
                    val shapeNames = listOf(
                        tr("Classic", "Классика"), tr("Soft", "Мягкая"), tr("Expressive", "Экспрессия"),
                        tr("Rounded", "Округлая"), tr("Pill", "Таблетка"), tr("Sharp", "Строгая")
                    )
                    shapeNames.indices.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { i ->
                                InkChip(shapeNames[i], cfg.shape.ordinal == i, { onChange(cfg.copy(shape = ShapeStyle.values()[i])) }, Modifier.weight(1f))
                            }
                        }
                    }
                }

                InkSection(tr("Motion", "Анимации")) {
                    InkSegmented(
                        listOf(tr("Full", "Полные"), tr("Reduced", "Сниженные"), tr("Off", "Выкл")),
                        cfg.motion.ordinal
                    ) { onChange(cfg.copy(motion = MotionMode.values()[it])) }
                    InkSwitchRow(
                        tr("Haptic feedback", "Вибро отклик"),
                        tr("Small taps when you press things", "Лёгкие касания при нажатии"),
                        cfg.haptics
                    ) { onChange(cfg.copy(haptics = it)) }
                    InkSwitchRow(
                        tr("Ink wave background", "Фон с чернильными волнами"),
                        tr("Off automatically in Performance mode", "Автоматически выключается в режиме производительности"),
                        cfg.bgFx
                    ) { onChange(cfg.copy(bgFx = it)) }
                }

                InkSection(tr("Performance", "Производительность")) {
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

                InkText(
                    tr("Your choice is saved on this phone. The new Home screen will use it in the next update.", "Ваш выбор сохраняется на этом телефоне. Новый главный экран подхватит его в следующем обновлении."),
                    size = 13, color = c.subtle
                )
                Spacer(Modifier.height(8.dp))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bg)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InkButton(tr("Cancel", "Отмена"), onCancel, Modifier.weight(1f), filled = false)
                InkButton(tr("Apply", "Применить"), onApply, Modifier.weight(1f), filled = true, hap = Hap.SUCCESS)
            }
        }
    }
}
