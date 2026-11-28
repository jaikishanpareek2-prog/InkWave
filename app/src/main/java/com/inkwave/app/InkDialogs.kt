package com.inkwave.app

import android.app.Activity
import android.app.AlertDialog
import android.content.DialogInterface
import android.graphics.Color
import android.graphics.drawable.GradientDrawable

// Pop-ups that are still built from Android Views get the InkWave look here:
// colours that follow the theme and 28 dp rounded corners.
object InkDlg {
    fun builder(act: Activity): AlertDialog.Builder {
        val c = nativeInkPalette(act).surface2
        val lum = Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)
        val th = if (lum > 1275) android.R.style.Theme_Material_Light_Dialog_Alert else android.R.style.Theme_Material_Dialog_Alert
        return AlertDialog.Builder(act, th)
    }

    fun show(b: AlertDialog.Builder, act: Activity): AlertDialog {
        val dlg = b.create()
        dlg.show()
        style(dlg, act)
        return dlg
    }

    fun style(dlg: AlertDialog, act: Activity) {
        try {
            val p = nativeInkPalette(act)
            val bg = GradientDrawable()
            bg.setColor(p.surface2)
            bg.cornerRadius = 28f * act.resources.displayMetrics.density
            dlg.window?.setBackgroundDrawable(bg)
            dlg.getButton(DialogInterface.BUTTON_POSITIVE)?.setTextColor(p.primary)
            dlg.getButton(DialogInterface.BUTTON_NEGATIVE)?.setTextColor(p.primary)
            dlg.getButton(DialogInterface.BUTTON_NEUTRAL)?.setTextColor(p.primary)
        } catch (e: Throwable) {
        }
    }
}
