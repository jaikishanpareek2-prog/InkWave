package com.inkwave.desktop

import com.inkwave.app.IdCrop
import com.inkwave.app.IdPhoto
import com.inkwave.app.IdSheet
import com.inkwave.app.Jfif
import com.inkwave.app.Matte
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.opencv.photo.Photo
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.awt.image.DataBufferByte
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/** Smart Erase and ID photo, using OpenCV (Apache 2.0) that is bundled with the app. */
object PhotoOps {
    private var loaded = false
    @Synchronized fun cv() { if (!loaded) { nu.pattern.OpenCV.loadLocally(); loaded = true } }

    fun toMat(img: BufferedImage): Mat {
        val b = BufferedImage(img.width, img.height, BufferedImage.TYPE_3BYTE_BGR)
        val g = b.createGraphics(); g.drawImage(img, 0, 0, null); g.dispose()
        val m = Mat(img.height, img.width, CvType.CV_8UC3)
        m.put(0, 0, (b.raster.dataBuffer as DataBufferByte).data)
        return m
    }

    fun toImage(m: Mat): BufferedImage {
        val b = BufferedImage(m.cols(), m.rows(), BufferedImage.TYPE_3BYTE_BGR)
        m.get(0, 0, (b.raster.dataBuffer as DataBufferByte).data)
        return b
    }

    // ---------- Smart Erase ----------
    /** Strokes are lists of points in fractions of the picture; [brushFrac] is the brush width as a fraction of the picture width. */
    fun maskFrom(w: Int, h: Int, strokes: List<List<Pair<Float, Float>>>, brushFrac: Float): BufferedImage {
        val m = BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY)
        val g = m.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color.WHITE
        val bw = (brushFrac * w).coerceAtLeast(3f)
        g.stroke = BasicStroke(bw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        for (s in strokes) {
            if (s.size == 1) g.fillOval((s[0].first * w - bw / 2).toInt(), (s[0].second * h - bw / 2).toInt(), bw.toInt(), bw.toInt())
            for (i in 1 until s.size) g.drawLine((s[i - 1].first * w).toInt(), (s[i - 1].second * h).toInt(), (s[i].first * w).toInt(), (s[i].second * h).toInt())
        }
        g.dispose()
        return m
    }

    /** Fills the marked places from what is around them. */
    fun erase(img: BufferedImage, mask: BufferedImage): BufferedImage {
        cv()
        val src = toMat(img)
        val mm = Mat(mask.height, mask.width, CvType.CV_8UC1)
        mm.put(0, 0, (mask.raster.dataBuffer as DataBufferByte).data)
        Imgproc.threshold(mm, mm, 127.0, 255.0, Imgproc.THRESH_BINARY)
        val grow = maxOf(2, maxOf(img.width, img.height) / 400)
        Imgproc.dilate(mm, mm, Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(grow * 2 + 1.0, grow * 2 + 1.0)))
        val dst = Mat()
        Photo.inpaint(src, mm, dst, maxOf(3.0, maxOf(img.width, img.height) / 250.0), Photo.INPAINT_TELEA)
        val out = toImage(dst)
        src.release(); mm.release(); dst.release()
        return out
    }

    // ---------- ID photo ----------
    /** The person cut out over a flat colour, at the size of [wMm] by [hMm] at 300 dpi. zoom, panX and panY as in IdCrop. */
    fun idPhoto(img: BufferedImage, wMm: Float, hMm: Float, bg: Int, zoom: Float, panX: Float, panY: Float, edge: Float = 0.5f): BufferedImage {
        cv()
        val ow = IdPhoto.px(wMm); val oh = IdPhoto.px(hMm)
        val r = IdCrop.rect(img.width, img.height, wMm / hMm, zoom, panX, panY)
        // the frame may reach outside the picture; the outside is left white and counts as background
        val crop = BufferedImage(ow, oh, BufferedImage.TYPE_INT_RGB)
        val g = crop.createGraphics()
        g.color = Color.WHITE; g.fillRect(0, 0, ow, oh)
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        val sx = ow / (r[2] - r[0]); val sy = oh / (r[3] - r[1])
        g.drawImage(img, java.awt.geom.AffineTransform(sx.toDouble(), 0.0, 0.0, sy.toDouble(), (-r[0] * sx).toDouble(), (-r[1] * sy).toDouble()), null)
        g.dispose()
        val px = crop.getRGB(0, 0, ow, oh, null, 0, ow)
        val p = personProbability(crop)
        val guided = Matte.guided(Matte.luma(px), p, ow, oh, maxOf(4, ow / 60), 1e-3f)
        val alpha = Matte.alpha(guided, edge)
        val out = Matte.compose(px, alpha, bg)
        val res = BufferedImage(ow, oh, BufferedImage.TYPE_INT_RGB)
        res.setRGB(0, 0, ow, oh, out, 0, ow)
        return res
    }

    /** 0 to 1 per pixel, how likely it is a person. GrabCut with a head and shoulders start shape. */
    private fun personProbability(crop: BufferedImage): FloatArray {
        val w = crop.width; val h = crop.height
        val src = toMat(crop)
        val scale = minOf(1.0, 600.0 / maxOf(w, h))
        val small = Mat()
        Imgproc.resize(src, small, Size(), scale, scale, Imgproc.INTER_AREA)
        val sw = small.cols(); val sh = small.rows()
        val mask = Mat(sh, sw, CvType.CV_8UC1, Scalar(Imgproc.GC_PR_BGD.toDouble()))
        fun fill(x0: Double, y0: Double, x1: Double, y1: Double, v: Int) {
            Imgproc.rectangle(mask, Point(x0 * sw, y0 * sh), Point(x1 * sw, y1 * sh), Scalar(v.toDouble()), -1)
        }
        fill(0.08, 0.06, 0.92, 1.0, Imgproc.GC_PR_FGD)       // most of the frame may be person
        fill(0.0, 0.0, 1.0, 0.03, Imgproc.GC_BGD)            // top edge is background
        fill(0.0, 0.0, 0.05, 0.6, Imgproc.GC_BGD)            // upper sides are background
        fill(0.95, 0.0, 1.0, 0.6, Imgproc.GC_BGD)
        Imgproc.ellipse(mask, Point(sw * 0.5, sh * 0.42), Size(sw * 0.17, sh * 0.24), 0.0, 0.0, 360.0, Scalar(Imgproc.GC_FGD.toDouble()), -1)   // face
        fill(0.3, 0.72, 0.7, 1.0, Imgproc.GC_FGD)            // shoulders and chest
        val bgd = Mat(); val fgd = Mat()
        Imgproc.grabCut(small, mask, Rect(), bgd, fgd, 4, Imgproc.GC_INIT_WITH_MASK)
        val p = FloatArray(sw * sh)
        val md = ByteArray(sw * sh); mask.get(0, 0, md)
        for (i in p.indices) p[i] = when (md[i].toInt()) { Imgproc.GC_FGD -> 1f; Imgproc.GC_PR_FGD -> 0.85f; Imgproc.GC_PR_BGD -> 0.15f; else -> 0f }
        val soft = Matte.box(p, sw, sh, 2)
        src.release(); small.release(); mask.release(); bgd.release(); fgd.release()
        return Matte.upscale(soft, sw, sh, w, h)
    }

    fun jpegBytes(img: BufferedImage, dpi: Int = IdPhoto.DPI, quality: Float = 0.95f): ByteArray {
        val w = ImageIO.getImageWritersByFormatName("jpg").next()
        val p = w.defaultWriteParam; p.compressionMode = ImageWriteParam.MODE_EXPLICIT; p.compressionQuality = quality
        val bo = ByteArrayOutputStream()
        ImageIO.createImageOutputStream(bo).use { w.output = it; w.write(null, IIOImage(img, null, null), p) }
        w.dispose()
        return Jfif.setDpi(bo.toByteArray(), dpi)
    }

    /** Copies of the photo on a sheet (10 x 15 cm or A4), cut lines between them. */
    fun sheet(photo: BufferedImage, wMm: Float, hMm: Float, sheetWmm: Float, sheetHmm: Float): BufferedImage {
        val plan = IdSheet.plan(sheetWmm, sheetHmm, wMm, hMm)
        val sw = IdPhoto.px(plan.sheetWmm); val sh = IdPhoto.px(plan.sheetHmm)
        val out = BufferedImage(sw, sh, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics(); g.color = Color.WHITE; g.fillRect(0, 0, sw, sh)
        for (r in 0 until plan.rows) for (c in 0 until plan.cols) {
            val x = IdPhoto.px(plan.x0 + c * (plan.photoW + plan.gap)); val y = IdPhoto.px(plan.y0 + r * (plan.photoH + plan.gap))
            g.drawImage(photo, x, y, null)
            g.color = Color(190, 190, 190); g.drawRect(x, y, photo.width - 1, photo.height - 1)
        }
        g.dispose()
        return out
    }
}
