package com.inkwave.app

/** Pure rules for Page size: sheet sizes in points (1/72 inch) and where a page goes on the new sheet. */
object PageSizeLogic {
    class Size(val code: String, val en: String, val ru: String, val w: Float, val h: Float)

    val SIZES = listOf(
        Size("a4", "A4", "A4", 595.28f, 841.89f),
        Size("a3", "A3", "A3", 841.89f, 1190.55f),
        Size("a5", "A5", "A5", 419.53f, 595.28f),
        Size("letter", "Letter", "Letter", 612f, 792f),
        Size("legal", "Legal", "Legal", 612f, 1008f)
    )

    const val AUTO = 0
    const val PORTRAIT = 1
    const val LANDSCAPE = 2
    const val FIT = 0
    const val FILL = 1
    const val MAX_MM = 3000f

    fun mmToPt(mm: Float): Float = mm * 72f / 25.4f

    /** Custom size in millimetres, or null when a side is not a sensible number. */
    fun custom(wMm: String, hMm: String): Pair<Float, Float>? {
        val w = wMm.trim().replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
        val h = hMm.trim().replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
        if (w < 20f || h < 20f || w > MAX_MM || h > MAX_MM) return null
        return Pair(mmToPt(w), mmToPt(h))
    }

    /** Sheet size for a page that is [srcW] by [srcH]: the base size turned to match, unless the orientation is fixed. */
    fun sheet(baseW: Float, baseH: Float, srcW: Float, srcH: Float, orientation: Int): Pair<Float, Float> {
        val shortSide = minOf(baseW, baseH)
        val longSide = maxOf(baseW, baseH)
        val landscape = when (orientation) {
            LANDSCAPE -> true
            PORTRAIT -> false
            else -> srcW > srcH
        }
        return if (landscape) Pair(longSide, shortSide) else Pair(shortSide, longSide)
    }

    /** Scale and offset that place a [srcW] by [srcH] page on a [dstW] by [dstH] sheet inside [margin] on every side. */
    class Place(val scale: Float, val dx: Float, val dy: Float)

    fun place(srcW: Float, srcH: Float, dstW: Float, dstH: Float, margin: Float, mode: Int): Place {
        val aw = maxOf(dstW - 2 * margin, 1f)
        val ah = maxOf(dstH - 2 * margin, 1f)
        val sx = aw / srcW
        val sy = ah / srcH
        val s = if (mode == FILL) maxOf(sx, sy) else minOf(sx, sy)
        return Place(s, margin + (aw - srcW * s) / 2f, margin + (ah - srcH * s) / 2f)
    }

    /** Margin in millimetres from text, within 0..50, or null. */
    fun margin(text: String): Float? {
        val m = text.trim().replace(',', '.').ifEmpty { "0" }.toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
        return if (m < 0f || m > 50f) null else m
    }
}
