package com.inkwave.app

import androidx.compose.foundation.layout.Row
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

/** The "please wait" dialog. With [onCancel] it also shows a Cancel button. */
@Composable
fun BusyDialog(msg: String, onCancel: (() -> Unit)?) {
    val body: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ExWaveSpinner(Modifier.size(28.dp))
            Spacer(Modifier.width(16.dp))
            InkText(msg, size = 16, color = Ink.colors.text)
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
