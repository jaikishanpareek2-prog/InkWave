package com.inkwave.desktop

import org.apache.pdfbox.Loader
import org.apache.pdfbox.multipdf.LayerUtility
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.pdmodel.PDResources
import org.apache.pdfbox.cos.COSName
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject
import org.apache.pdfbox.util.Matrix
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File

/** Page sizes, many pages on one sheet, and smaller files. */
object SizeOps {
    /** The visible size of a page, turned pages included. */
    private fun visible(p: PDPage): Pair<Float, Float> {
        val b = p.cropBox
        val r = ((p.rotation % 360) + 360) % 360
        return if (r == 90 || r == 270) b.height to b.width else b.width to b.height
    }

    /** Puts every page on a sheet of the wanted size, scaled to fit with a margin, centred. */
    fun pageSize(src: File, out: File, width: Float, height: Float, marginPt: Float = 0f) {
        require(width >= 72f && height >= 72f) { "Page is too small" }
        Loader.loadPDF(src).use { doc ->
            PDDocument().use { nd ->
                val lu = LayerUtility(nd)
                for (i in 0 until doc.numberOfPages) {
                    val (vw, vh) = visible(doc.getPage(i))
                    // a landscape page goes on a landscape sheet
                    val land = vw > vh
                    val sw = if (land == (width > height)) width else height
                    val sh = if (land == (width > height)) height else width
                    val page = PDPage(PDRectangle(sw, sh))
                    nd.addPage(page)
                    val form = lu.importPageAsForm(doc, i)
                    val aw = sw - 2 * marginPt
                    val ah = sh - 2 * marginPt
                    val sc = minOf(aw / vw, ah / vh)
                    val x = (sw - vw * sc) / 2f
                    val y = (sh - vh * sc) / 2f
                    PDPageContentStream(nd, page).use { cs ->
                        cs.transform(Matrix(sc, 0f, 0f, sc, x, y))
                        cs.drawForm(form)
                    }
                }
                nd.save(out)
            }
        }
    }

    /** [cols] x [rows] pages on each sheet, left to right then down. Sheet turns to landscape when there are more columns than rows. */
    fun nUp(src: File, out: File, cols: Int, rows: Int, sheetW: Float = 595f, sheetH: Float = 842f, gap: Float = 8f, border: Boolean = true) {
        require(cols in 1..6 && rows in 1..6) { "Use 1 to 6 per row and column" }
        Loader.loadPDF(src).use { doc ->
            PDDocument().use { nd ->
                val lu = LayerUtility(nd)
                val land = cols > rows
                val sw = if (land) maxOf(sheetW, sheetH) else minOf(sheetW, sheetH)
                val sh = if (land) minOf(sheetW, sheetH) else maxOf(sheetW, sheetH)
                val per = cols * rows
                val cw = (sw - gap * (cols + 1)) / cols
                val ch = (sh - gap * (rows + 1)) / rows
                var i = 0
                while (i < doc.numberOfPages) {
                    val page = PDPage(PDRectangle(sw, sh))
                    nd.addPage(page)
                    PDPageContentStream(nd, page).use { cs ->
                        for (k in 0 until per) {
                            val idx = i + k
                            if (idx >= doc.numberOfPages) break
                            val (vw, vh) = visible(doc.getPage(idx))
                            val sc = minOf(cw / vw, ch / vh)
                            val col = k % cols
                            val row = k / cols
                            val cellX = gap + col * (cw + gap)
                            val cellY = sh - gap - (row + 1) * ch - row * gap
                            val x = cellX + (cw - vw * sc) / 2f
                            val y = cellY + (ch - vh * sc) / 2f
                            val form = lu.importPageAsForm(doc, idx)
                            cs.saveGraphicsState()
                            cs.transform(Matrix(sc, 0f, 0f, sc, x, y))
                            cs.drawForm(form)
                            cs.restoreGraphicsState()
                            if (border) {
                                cs.setStrokingColor(0.7f, 0.7f, 0.7f)
                                cs.setLineWidth(0.5f)
                                cs.addRect(x, y, vw * sc, vh * sc)
                                cs.stroke()
                            }
                        }
                    }
                    i += per
                }
                nd.save(out)
            }
        }
    }

    class Level(val maxSide: Int, val quality: Float)

    val LIGHT = Level(2400, 0.85f)
    val MEDIUM = Level(1600, 0.68f)
    val STRONG = Level(1000, 0.5f)

    private fun shrink(doc: PDDocument, res: PDResources?, level: Level, seen: HashSet<Any>, depth: Int) {
        if (res == null || depth > 3) return
        for (name in res.xObjectNames.toList()) {
            val x = try { res.getXObject(name) } catch (e: Exception) { continue }
            if (x is PDFormXObject) {
                if (seen.add(x.cosObject)) shrink(doc, x.resources, level, seen, depth + 1)
            } else if (x is PDImageXObject) {
                if (!seen.add(x.cosObject)) continue
                try {
                    if (x.isStencil || x.softMask != null || x.mask != null) continue
                    if (x.width * x.height < 40_000) continue
                    val old = x.cosObject.length
                    var bi = x.image
                    val long = maxOf(bi.width, bi.height)
                    if (long > level.maxSide) {
                        val f = level.maxSide.toDouble() / long
                        val nw = maxOf(1, (bi.width * f).toInt())
                        val nh = maxOf(1, (bi.height * f).toInt())
                        val sm = BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB)
                        val g = sm.createGraphics()
                        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                        g.drawImage(bi, 0, 0, nw, nh, null)
                        g.dispose()
                        bi = sm
                    } else if (bi.type != BufferedImage.TYPE_INT_RGB && bi.type != BufferedImage.TYPE_3BYTE_BGR) {
                        val rgb = BufferedImage(bi.width, bi.height, BufferedImage.TYPE_INT_RGB)
                        val g = rgb.createGraphics(); g.drawImage(bi, 0, 0, null); g.dispose()
                        bi = rgb
                    }
                    val ni = JPEGFactory.createFromImage(doc, bi, level.quality)
                    // only keep the new picture when it is really smaller
                    if (ni.cosObject.length < old * 0.95) res.put(name, ni)
                } catch (e: Exception) {
                    // a picture that cannot be read stays as it was
                } catch (e: OutOfMemoryError) {
                    // too big for memory: stays as it was
                }
            }
        }
    }

    /** Makes the file smaller by recompressing the pictures. Returns the new size in bytes. */
    fun compress(src: File, out: File, level: Level): Long {
        Loader.loadPDF(src).use { doc ->
            val seen = HashSet<Any>()
            for (p in doc.pages) shrink(doc, p.resources, level, seen, 0)
            doc.save(out)
        }
        return out.length()
    }
}
