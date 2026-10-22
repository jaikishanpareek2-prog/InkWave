package androidx.activity

import androidx.compose.runtime.Composable

/** Compatibility bridge for InkWave's settings screen. */
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)
}
