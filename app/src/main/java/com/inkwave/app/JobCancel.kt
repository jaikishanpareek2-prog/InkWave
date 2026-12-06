package com.inkwave.app

import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Thrown inside a worker when the person pressed Cancel. It ends the work early. */
class JobCancelled : RuntimeException("cancelled")

/**
 * A cancel switch for one long job. The screen keeps one of these per running job, the worker calls
 * [check] between pages or pictures, and the screen ignores whatever the worker finishes after Cancel.
 * A step that cannot be interrupted (for example saving one PDF) simply finishes in the background and
 * its result is thrown away.
 */
class JobCancel {
    @Volatile var cancelled = false
        private set

    fun cancel() {
        cancelled = true
    }

    /** Call between steps. Throws [JobCancelled] after Cancel so the worker stops. */
    fun check() {
        if (cancelled) throw JobCancelled()
    }
}

/** Reads a trailing "n / total" from a busy message and returns n / total, or null when there is none. */
fun progressOf(msg: String): Float? {
    val m = Regex("(\\d+) / (\\d+)$").find(msg.trim()) ?: return null
    val n = m.groupValues[1].toLongOrNull() ?: return null
    val t = m.groupValues[2].toLongOrNull() ?: return null
    if (t <= 0 || n > t) return null
    return n.toFloat() / t.toFloat()
}

/** The "please wait" dialog. With [onCancel] it also shows a Cancel button. A trailing "n / total" in [msg] shows a progress bar. */
@Composable
fun BusyDialog(msg: String, onCancel: (() -> Unit)?) {
    val p = progressOf(msg)
    val body: @Composable () -> Unit = {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExWaveSpinner(Modifier.size(28.dp))
                Spacer(Modifier.width(16.dp))
                InkText(msg, Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, size = 16, color = Ink.colors.text)
            }
            if (p != null) {
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Ink.colors.outline)
                ) {
                    Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(Ink.colors.primary))
                }
            }
        }
    }
    if (onCancel != null) {
        ScDialog(
            onDismiss = {},
            cancelable = false,
            dismiss = { ScTextBtn(tr("Cancel", "Отмена"), onCancel) },
            content = body
        )
    } else {
        ScDialog(onDismiss = {}, cancelable = false, content = body)
    }
}
