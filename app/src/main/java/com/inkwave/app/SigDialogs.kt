package com.inkwave.app

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.view.ViewGroup
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.io.FileOutputStream

/** Shows InkWave style pop-ups from code that is not Compose, on top of the current screen. */
object ComposeOverlay {
    fun show(act: Activity, content: @Composable (close: () -> Unit) -> Unit) {
        val root = act.findViewById<ViewGroup>(android.R.id.content) ?: return
        val host = ComposeView(act)
        val close = { host.post { (host.parent as? ViewGroup)?.removeView(host) }; Unit }
        host.setContent { InkWaveTheme(ThemeStore.load(act)) { content(close) } }
        root.addView(host, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
}

/** The signature pop-ups in the InkWave style. */
object SigDialogs {
    fun newDialog(act: Activity, done: (File) -> Unit) {
        ComposeOverlay.show(act) { close ->
            val pad = remember { SignaturePad(act) }
            ScDialog(
                title = tr("New signature", "Новая подпись"),
                onDismiss = close,
                confirm = {
                    ScTextBtn(tr("Save", "Сохранить"), {
                        val b = pad.toBitmap()
                        if (b == null) {
                            Toast.makeText(act, tr("Please sign first", "Сначала распишись"), Toast.LENGTH_LONG).show()
                        } else {
                            val f = File(SigKit.dir(act), "sig_" + System.currentTimeMillis() + ".png")
                            val wrote = try { FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (e: Exception) { Diag.handle(e); false }
                            if (!wrote) {
                                f.delete()
                                Toast.makeText(act, tr("Could not save the signature", "Не получилось сохранить подпись"), Toast.LENGTH_LONG).show()
                            } else {
                                close()
                                done(f)
                            }
                        }
                    })
                },
                dismiss = { ScTextBtn(tr("Cancel", "Отмена"), close) }
            ) {
                Column {
                    InkText(tr("Sign with your finger inside the box.", "Распишись пальцем внутри рамки."), size = 13, color = Ink.colors.subtle)
                    Spacer(Modifier.height(8.dp))
                    AndroidView(factory = { pad }, modifier = Modifier.fillMaxWidth().height(190.dp))
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScChip(tr("Blue", "Синий"), onClick = { pad.ink = AColor.rgb(20, 40, 130) })
                        ScChip(tr("Black", "Чёрный"), onClick = { pad.ink = AColor.rgb(20, 20, 24) })
                        ScChip(tr("Undo", "Отмена"), onClick = { pad.undo() })
                        ScChip(tr("Clear", "Стереть"), onClick = { pad.clear() })
                    }
                }
            }
        }
    }

    fun pick(act: Activity, onPick: (File) -> Unit) {
        if (SigKit.list(act).isEmpty()) {
            newDialog(act, onPick)
            return
        }
        ComposeOverlay.show(act) { close ->
            var tick by remember { mutableIntStateOf(0) }
            var del by remember { mutableStateOf<File?>(null) }
            val files = remember(tick) { SigKit.list(act) }
            ScDialog(
                title = tr("Choose a signature", "Выбери подпись"),
                onDismiss = close,
                dismiss = { ScTextBtn(tr("Close", "Закрыть"), close) }
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ScChip("+ " + tr("New signature", "Новая подпись"), Modifier.fillMaxWidth(), onClick = { close(); newDialog(act, onPick) })
                    for (f in files) {
                        val bm = remember(f.path, f.lastModified()) { SigKit.bitmap(f) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.weight(1f).height(64.dp).background(Color(0xFFFAF8F0)).padding(horizontal = 6.dp, vertical = 4.dp)
                                    .scTap(onClick = { close(); onPick(f) }),
                                contentAlignment = Alignment.Center
                            ) {
                                if (bm != null) Image(bm.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(56.dp))
                            }
                            Box(
                                Modifier.size(48.dp).scTap(onClick = { del = f }).semantics { contentDescription = tr("Delete signature", "Удалить подпись") },
                                contentAlignment = Alignment.Center
                            ) { InkIcon(IconKind.CLOSE, Ink.colors.text, Modifier.size(20.dp)) }
                        }
                    }
                }
            }
            val target = del
            if (target != null) {
                ScDialog(
                    title = tr("Delete this signature?", "Удалить эту подпись?"),
                    onDismiss = { del = null },
                    confirm = {
                        ScTextBtn(tr("Delete", "Удалить"), {
                            SigKit.remove(target)
                            del = null
                            if (SigKit.list(act).isEmpty()) { close(); newDialog(act, onPick) } else tick++
                        })
                    },
                    dismiss = { ScTextBtn(tr("Keep", "Оставить"), { del = null }) }
                ) {
                    InkText(
                        tr("It will be removed from your saved signatures. This cannot be undone.", "Она будет удалена из сохранённых подписей. Это нельзя отменить."),
                        size = 15, color = Ink.colors.text
                    )
                }
            }
        }
    }
}
