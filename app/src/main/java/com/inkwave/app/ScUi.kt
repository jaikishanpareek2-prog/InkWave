package com.inkwave.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties

// Small InkWave style building blocks shared by Library and ScanEdit.

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.scTap(enabled: Boolean = true, onLong: (() -> Unit)? = null, role: Role? = Role.Button, onClick: () -> Unit): Modifier = composed {
    val ctx = LocalContext.current
    val explore = remember {
        try {
            (ctx.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager).isTouchExplorationEnabled
        } catch (e: Exception) {
            false
        }
    }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed && Ink.motion.animated) 0.94f else 1f, Ink.motion.fastSpatial<Float>(), label = "scTap")
    Modifier
        .then(if (A11y.largeButtons) Modifier.defaultMinSize(minWidth = 56.dp, minHeight = 56.dp) else if (explore) Modifier.minimumInteractiveComponentSize() else Modifier)
        .graphicsLayer {
            scaleX = sc
            scaleY = sc
        }
        .combinedClickable(
            interactionSource = src,
            indication = null,
            enabled = enabled,
            role = role,
            onLongClick = onLong,
            onClick = onClick
        )
}

// Information badge: flat, outlined, no fill. It never looks pressable.
@Composable
fun ScPill(
    text: String,
    modifier: Modifier = Modifier,
    leading: IconKind? = null,
    hpad: Int = 12,
    height: Int = 32,
    tone: Color? = null
) {
    val c = Ink.colors
    Row(
        modifier
            .height(height.dp)
            .clip(Ink.shapes.chip)
            .then(if (tone != null) Modifier.background(tone) else Modifier.border(1.dp, c.outline, Ink.shapes.chip))
            .padding(horizontal = hpad.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (leading != null) {
            InkIcon(leading, if (tone != null) c.text else c.subtle, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        InkText(text, size = 13, weight = FontWeight.Medium, color = if (tone != null) c.text else c.subtle, maxLines = 1)
    }
}

// Action chip: filled, so it reads as a button.
@Composable
fun ScChip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    tone: Color? = null,
    leading: IconKind? = null,
    hpad: Int = 14,
    height: Int = 40,
    onLong: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    if (onLong == null && tone == null && leading == null) {
        androidx.compose.material3.FilterChip(
            selected = selected,
            onClick = onClick,
            label = { InkText(text, size = 14, weight = if (selected) FontWeight.Bold else FontWeight.Medium, color = Ink.colors.text, maxLines = 1) },
            modifier = modifier.height(height.dp),
            shape = Ink.shapes.chip,
            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                containerColor = Ink.colors.surface3,
                labelColor = Ink.colors.text,
                selectedContainerColor = Ink.colors.secondaryContainer,
                selectedLabelColor = Ink.colors.text
            ),
            border = null
        )
        return
    }
    val bg by animateColorAsState(
        if (selected) Ink.colors.secondaryContainer else (tone ?: Ink.colors.surface3),
        Ink.motion.effects<Color>(), label = "scChip"
    )
    val fg = Ink.colors.text
    Row(
        modifier
            .scTap(onLong = onLong, onClick = onClick)
            .semantics { this.selected = selected }
            .height(height.dp)
            .clip(Ink.shapes.chip)
            .background(bg)
            .padding(horizontal = hpad.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (leading != null) {
            InkIcon(leading, fg, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        InkText(text, size = 14, weight = if (selected) FontWeight.Bold else FontWeight.Medium, color = fg, maxLines = 1)
    }
}

@Composable
fun ScRound(
    modifier: Modifier = Modifier,
    size: Int = 48,
    tone: Color? = null,
    description: String? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier
            .size(size.dp)
            .scTap(onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .clip(CircleShape)
            .background(tone ?: Ink.colors.surface3),
        contentAlignment = Alignment.Center
    ) { content() }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ScTopBar(title: String, trailing: String? = null, onBack: () -> Unit) {
    androidx.compose.material3.TopAppBar(
        title = {
            InkText(title, Modifier.semantics { heading() }, size = 22, weight = FontWeight.Bold, color = Ink.colors.text, maxLines = 1)
        },
        navigationIcon = {
            ScRound(description = tr("Back", "Назад"), onClick = onBack) { InkIcon(IconKind.BACK, Ink.colors.text, Modifier.size(22.dp)) }
        },
        actions = {
            if (trailing != null) {
                InkText(trailing, Modifier.padding(end = 14.dp), size = 14, color = Ink.colors.subtle)
            }
        },
        windowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
            titleContentColor = Ink.colors.text
        ),
        modifier = Modifier.padding(horizontal = 6.dp)
    )
}

@Composable
fun ScField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, autoFocus: Boolean = false, password: Boolean = false) {
    val fr = remember { FocusRequester() }
    if (autoFocus) {
        LaunchedEffect(Unit) {
            try {
                fr.requestFocus()
            } catch (e: Exception) {
            }
        }
    }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        textStyle = TextStyle(color = Ink.colors.text, fontSize = 16.sp, fontFamily = InkFonts.family(Ink.cfg.font)),
        cursorBrush = SolidColor(Ink.colors.primary),
        modifier = modifier.focusRequester(fr),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Ink.colors.bg)
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                if (value.isEmpty()) InkText(hint, size = 16, color = Ink.colors.subtle)
                inner()
            }
        }
    )
}

@Composable
fun ScTextBtn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.material3.TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).semantics { contentDescription = text },
        shape = Ink.shapes.chip,
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = Ink.colors.primary)
    ) { InkText(text, size = 16, weight = FontWeight.Bold, color = Ink.colors.primary, maxLines = 1) }
}

@Composable
fun ScRow(text: String, danger: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .scTap(onClick = onClick),
        contentAlignment = Alignment.CenterStart
    ) {
        InkText(text, size = 16, weight = FontWeight.Medium, color = if (danger) Ink.colors.error else Ink.colors.text, maxLines = 1)
        if (!danger) InkIcon(IconKind.CHEVRON, Ink.colors.subtle, Modifier.align(Alignment.CenterEnd).size(18.dp))
    }
}

@Composable
fun ScDialog(
    title: String? = null,
    onDismiss: () -> Unit,
    cancelable: Boolean = true,
    confirm: @Composable () -> Unit = {},
    dismiss: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = confirm,
        dismissButton = dismiss,
        title = if (title != null) {
            { InkText(title, Modifier.semantics { heading() }, size = 22, weight = FontWeight.Bold, color = Ink.colors.text, maxLines = 2) }
        } else null,
        text = content,
        containerColor = Ink.colors.surface3,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        properties = DialogProperties(dismissOnBackPress = cancelable, dismissOnClickOutside = cancelable)
    )
}

@Composable
fun ScTrash(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.09f
        drawLine(tint, Offset(w * 0.15f, h * 0.26f), Offset(w * 0.85f, h * 0.26f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.38f, h * 0.26f), Offset(w * 0.38f, h * 0.13f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.62f, h * 0.26f), Offset(w * 0.62f, h * 0.13f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.38f, h * 0.13f), Offset(w * 0.62f, h * 0.13f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.24f, h * 0.26f), Offset(w * 0.30f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.30f, h * 0.88f), Offset(w * 0.70f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.70f, h * 0.88f), Offset(w * 0.76f, h * 0.26f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}


/** A selectable choice such as a filter. The chosen one is solid in the main colour, no tick mark. */
@Composable
fun ScChoice(text: String, selected: Boolean, modifier: Modifier = Modifier, height: Int = 44, hpad: Int = 18, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Ink.colors.primary else Ink.colors.surface3, Ink.motion.effects<Color>(), label = "scChoice")
    val fg = if (selected) Ink.colors.onPrimary else Ink.colors.text
    Row(
        modifier
            .scTap(onClick = onClick)
            .semantics { this.selected = selected }
            .height(height.dp)
            .clip(Ink.shapes.chip)
            .background(bg)
            .padding(horizontal = hpad.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        InkText(text, size = 14, weight = if (selected) FontWeight.Bold else FontWeight.Medium, color = fg, maxLines = 1)
    }
}

/** An action with an icon above its name, so people can tell actions apart at a glance. */
@Composable
fun ScAction(label: String, icon: IconKind, modifier: Modifier = Modifier, tone: Color? = null, onClick: () -> Unit) {
    Column(
        modifier
            .expEnter()
            .scTap(onClick = onClick)
            .widthIn(min = 76.dp)
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(tone ?: Ink.colors.surface3)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        InkIcon(icon, Ink.colors.text, Modifier.size(24.dp))
        Spacer(Modifier.height(4.dp))
        InkText(label, size = 12, weight = FontWeight.Medium, color = Ink.colors.text, maxLines = 1)
    }
}

// A line with text and a switch, for dialogs.
@Composable
fun ScSwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .scTap(role = Role.Switch) { onChange(!checked) }
            .semantics(mergeDescendants = true) {
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                stateDescription = if (checked) tr("On", "Вкл") else tr("Off", "Выкл")
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        InkText(text, size = 15, weight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        InkSwitch(checked)
    }
}


/** Keeps simple list and form screens at a comfortable width on wide screens and in landscape. */
@Composable
fun PageFrame(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
        androidx.compose.foundation.layout.Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) { content() }
    }
}

/** A many line text box that scrolls inside a limited height. */
@Composable
fun ScArea(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, minHeight: Int = 140, maxHeight: Int = 340) {
    val scroll = androidx.compose.foundation.rememberScrollState()
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = minHeight.dp, max = maxHeight.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Ink.colors.bg)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        if (value.isEmpty()) InkText(hint, size = 16, color = Ink.colors.subtle)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = TextStyle(color = Ink.colors.text, fontSize = 16.sp, fontFamily = InkFonts.family(Ink.cfg.font)),
            cursorBrush = SolidColor(Ink.colors.primary),
            modifier = Modifier.fillMaxWidth().verticalScroll(scroll)
        )
    }
}
