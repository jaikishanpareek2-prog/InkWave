package com.inkwave.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * One set of layout numbers for the whole app, so every screen uses the same rhythm.
 * Corner shapes stay with the theme (InkShapes), because the user can change them.
 */
object InkSpec {
    /** Space between related items. */
    val gapS: Dp = 8.dp
    /** Space between rows and small groups. */
    val gapM: Dp = 12.dp
    /** Space between sections. */
    val gapL: Dp = 24.dp
    /** Screen side padding. */
    val screenPad: Dp = 16.dp
    /** Smallest tappable size, and the larger one used with "Larger buttons". */
    val touch: Dp = 48.dp
    val touchLarge: Dp = 56.dp
    /** Icon sizes: inline, toolbar, empty state. */
    val iconS: Dp = 20.dp
    val iconM: Dp = 24.dp
    val iconXL: Dp = 48.dp
    /** Text sizes (sp) by role. */
    const val textTitle = 22
    const val textSection = 17
    const val textBody = 15
    const val textMeta = 13
    /** Motion lengths in milliseconds. */
    const val quickMs = 150
    const val normalMs = 250
}

/** The kind of message a state panel shows. */
enum class StateKind { EMPTY, LOADING, ERROR, DONE }

/**
 * The one shared look for empty, loading, error and success messages.
 * Screen readers announce it when it appears. Pass an action to offer a clear next step.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun InkStatePanel(
    kind: StateKind,
    title: String,
    body: String = "",
    icon: IconKind? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = Ink.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = InkSpec.screenPad, vertical = InkSpec.gapL)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(InkSpec.gapS)
    ) {
        if (kind == StateKind.LOADING) {
            LoadingIndicator(modifier = Modifier.size(InkSpec.iconXL), color = c.primary)
        } else if (icon != null) {
            InkIcon(
                icon,
                if (kind == StateKind.ERROR) c.error else if (kind == StateKind.DONE) c.success else c.subtle,
                Modifier.size(InkSpec.iconXL)
            )
        }
        Spacer(Modifier.height(4.dp))
        InkText(
            title,
            size = InkSpec.textSection,
            weight = FontWeight.SemiBold,
            color = if (kind == StateKind.ERROR) c.error else c.text,
            align = TextAlign.Center
        )
        if (body.isNotEmpty()) {
            InkText(body, size = InkSpec.textMeta, color = c.subtle, align = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(InkSpec.gapS))
            InkButton(actionLabel, onClick = onAction)
        }
    }
}
