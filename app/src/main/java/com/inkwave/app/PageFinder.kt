package com.inkwave.app

import org.opencv.android.OpenCVLoader
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Finds the page in a picture. Uses OpenCV (native, Apache 2.0) first and
 * falls back to InkWave's own detector when OpenCV is missing or sees nothing.
 */
object PageFinder {
    private val ready: Boolean by lazy {
        try {
            OpenCVLoader.initLocal()
        } catch (e: Throwable) {
            false
        }
    }

    fun find(px: IntArray, w: Int, h: Int): DocDetect.Result? {
        val gray = DocDetect.fromArgb(px, w, h, DocDetect.WORK_SIDE)
        var best: DocDetect.Result? = null
        if (ready) {
            best = try {
                withOpenCv(gray)
            } catch (e: Throwable) {
                null
            }
        }
        val own = DocDetect.find(gray)
        if (best == null || (own != null && own.score > best.score + 0.15f)) best = own ?: best
        return best
    }

    private fun withOpenCv(g: Gray): DocDetect.Result? {
        val src = Mat(g.h, g.w, CvType.CV_8UC1)
        val bytes = ByteArray(g.w * g.h) { g.v[it].coerceIn(0, 255).toByte() }
        src.put(0, 0, bytes)
        val blur = Mat()
        Imgproc.GaussianBlur(src, blur, Size(5.0, 5.0), 0.0)
        var best: DocDetect.Result? = null
        val area = g.w.toDouble() * g.h
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
        val edges = Mat()
        val mean = Core.mean(blur).`val`[0]
        Imgproc.Canny(blur, edges, 0.66 * mean, 1.33 * mean)
        Imgproc.dilate(edges, edges, kernel, Point(-1.0, -1.0), 2)
        best = pick(edges, area, best)
        val bin = Mat()
        Imgproc.threshold(blur, bin, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
        Imgproc.morphologyEx(bin, bin, Imgproc.MORPH_CLOSE, kernel, Point(-1.0, -1.0), 2)
        best = pick(bin, area, best)
        for (m in arrayOf(src, blur, edges, bin, kernel)) m.release()
        return if (best != null && best.score >= DocDetect.MIN_SCORE) best else null
    }

    private fun pick(mask: Mat, area: Double, cur: DocDetect.Result?): DocDetect.Result? {
        var best = cur
        val work = mask.clone()
        val cs = ArrayList<MatOfPoint>()
        val hier = Mat()
        Imgproc.findContours(work, cs, hier, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
        val sorted = cs.sortedByDescending { Imgproc.contourArea(it) }.take(6)
        for (c in sorted) {
            val a = Imgproc.contourArea(c)
            if (a < area * 0.12) break
            val hullIdx = MatOfInt()
            Imgproc.convexHull(c, hullIdx)
            val pts = c.toArray()
            val hullPts = hullIdx.toArray().map { pts[it] }
            val hull = MatOfPoint2f(*hullPts.toTypedArray())
            val peri = Imgproc.arcLength(hull, true)
            val ap = MatOfPoint2f()
            Imgproc.approxPolyDP(hull, ap, 0.025 * peri, true)
            val q = ap.toArray()
            val hullArea = Imgproc.contourArea(hull)
            hullIdx.release(); hull.release(); ap.release()
            if (q.size != 4 || hullArea <= 0.0) continue
            val frac = hullArea / area
            if (frac < 0.12 || frac > 0.92) continue
            val o = order(q) ?: continue
            if (!anglesOk(o)) continue
            val solidity = (a / hullArea).coerceIn(0.0, 1.0)
            val score = ((0.45 + 0.35 * solidity) * (0.6 + 0.4 * (frac / 0.6).coerceAtMost(1.0))).toFloat()
            if (best == null || score > best.score) {
                val cn = FloatArray(8)
                val gw = mask.cols().toFloat()
                val gh = mask.rows().toFloat()
                for (i in 0 until 4) {
                    cn[i * 2] = (o[i].x.toFloat() / gw).coerceIn(0f, 1f)
                    cn[i * 2 + 1] = (o[i].y.toFloat() / gh).coerceIn(0f, 1f)
                }
                best = DocDetect.Result(cn, score)
            }
        }
        for (c in cs) c.release()
        hier.release(); work.release()
        return best
    }

    /** TL, TR, BR, BL. */
    private fun order(p: Array<Point>): Array<Point>? {
        val tl = p.minByOrNull { it.x + it.y } ?: return null
        val br = p.maxByOrNull { it.x + it.y } ?: return null
        val tr = p.maxByOrNull { it.x - it.y } ?: return null
        val bl = p.minByOrNull { it.x - it.y } ?: return null
        if (setOf(tl, tr, br, bl).size != 4) return null
        return arrayOf(tl, tr, br, bl)
    }

    private fun anglesOk(o: Array<Point>): Boolean {
        for (i in 0 until 4) {
            val a = o[(i + 3) % 4]
            val b = o[i]
            val c = o[(i + 1) % 4]
            val ux = a.x - b.x; val uy = a.y - b.y
            val vx = c.x - b.x; val vy = c.y - b.y
            val d = sqrt(ux * ux + uy * uy) * sqrt(vx * vx + vy * vy)
            if (d < 1e-6) return false
            val deg = Math.toDegrees(acos(((ux * vx + uy * vy) / d).coerceIn(-1.0, 1.0)))
            if (abs(deg - 90.0) > 35.0) return false
        }
        return true
    }
}
