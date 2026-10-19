package com.inkwave.app

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Finds the 4 corners of a paper page lying on a table, also when it is tilted.
// Written with Grok, reviewed and adjusted. Returns 8 numbers between 0 and 1
// (top left, top right, bottom right, bottom left) or null when it is not sure.
object PageFinder {

    fun find(src: Bitmap): FloatArray? {
        try {
            if (src.width < 32 || src.height < 32) return null

            // 1. Small copy, long side about 320
            val maxSide = 320
            val scale = min(1f, maxSide.toFloat() / max(src.width, src.height))
            val w = max(1, (src.width * scale).toInt())
            val h = max(1, (src.height * scale).toInt())
            val small = Bitmap.createScaledBitmap(src, w, h, true)

            // 2. Grayscale
            val gray = IntArray(w * h)
            val pixels = IntArray(w * h)
            small.getPixels(pixels, 0, w, 0, 0, w, h)
            if (small !== src) small.recycle()
            for (i in pixels.indices) {
                val p = pixels[i]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                gray[i] = (r * 77 + g * 150 + b * 29) shr 8
            }

            // 3. Small blur
            val blurred = IntArray(w * h)
            boxBlur(gray, blurred, w, h)

            // 4. Otsu threshold: the page is lighter than the table
            val thresh = otsu(blurred)
            val binary = BooleanArray(w * h)
            for (i in blurred.indices) binary[i] = blurred[i] >= thresh

            // 5. Largest bright region
            val label = IntArray(w * h) { -1 }
            var bestArea = 0
            var bestLabel = -1
            var nextLabel = 0
            val qx = IntArray(w * h)
            val qy = IntArray(w * h)

            for (y in 0 until h) {
                for (x in 0 until w) {
                    val idx = y * w + x
                    if (!binary[idx] || label[idx] >= 0) continue

                    var area = 0
                    var head = 0
                    var tail = 0
                    qx[tail] = x
                    qy[tail] = y
                    tail++
                    label[idx] = nextLabel

                    while (head < tail) {
                        val cx = qx[head]
                        val cy = qy[head]
                        head++
                        area++

                        if (cx > 0) {
                            val n = cy * w + (cx - 1)
                            if (binary[n] && label[n] < 0) {
                                label[n] = nextLabel
                                qx[tail] = cx - 1
                                qy[tail] = cy
                                tail++
                            }
                        }
                        if (cx < w - 1) {
                            val n = cy * w + (cx + 1)
                            if (binary[n] && label[n] < 0) {
                                label[n] = nextLabel
                                qx[tail] = cx + 1
                                qy[tail] = cy
                                tail++
                            }
                        }
                        if (cy > 0) {
                            val n = (cy - 1) * w + cx
                            if (binary[n] && label[n] < 0) {
                                label[n] = nextLabel
                                qx[tail] = cx
                                qy[tail] = cy - 1
                                tail++
                            }
                        }
                        if (cy < h - 1) {
                            val n = (cy + 1) * w + cx
                            if (binary[n] && label[n] < 0) {
                                label[n] = nextLabel
                                qx[tail] = cx
                                qy[tail] = cy + 1
                                tail++
                            }
                        }
                    }

                    if (area > bestArea) {
                        bestArea = area
                        bestLabel = nextLabel
                    }
                    nextLabel++
                }
            }

            if (bestLabel < 0 || bestArea < (w * h * 0.20f).toInt()) return null
            if (bestArea > (w * h * 0.98f).toInt()) return null

            // 6. Extreme points of that region
            var minSum = Int.MAX_VALUE
            var maxSum = Int.MIN_VALUE
            var minDiff = Int.MAX_VALUE
            var maxDiff = Int.MIN_VALUE
            var tlX = 0
            var tlY = 0
            var brX = 0
            var brY = 0
            var trX = 0
            var trY = 0
            var blX = 0
            var blY = 0

            for (y in 0 until h) {
                for (x in 0 until w) {
                    if (label[y * w + x] != bestLabel) continue
                    val sum = x + y
                    val diff = x - y
                    if (sum < minSum) {
                        minSum = sum
                        tlX = x
                        tlY = y
                    }
                    if (sum > maxSum) {
                        maxSum = sum
                        brX = x
                        brY = y
                    }
                    if (diff > maxDiff) {
                        maxDiff = diff
                        trX = x
                        trY = y
                    }
                    if (diff < minDiff) {
                        minDiff = diff
                        blX = x
                        blY = y
                    }
                }
            }

            // 7. Corners on the outer pixel edges
            val pts = floatArrayOf(
                tlX.toFloat(), tlY.toFloat(),
                (trX + 1).toFloat(), trY.toFloat(),
                (brX + 1).toFloat(), (brY + 1).toFloat(),
                blX.toFloat(), (blY + 1).toFloat()
            )

            for (i in 0..3) {
                for (j in (i + 1)..3) {
                    val dx = pts[i * 2] - pts[j * 2]
                    val dy = pts[i * 2 + 1] - pts[j * 2 + 1]
                    if (dx * dx + dy * dy < 25f) return null
                }
            }

            if (!isConvex(pts)) return null
            if (isNearlyCollinear(pts)) return null

            // The bright region must really look like a page shape
            if (bestArea < 0.5f * polyArea(pts)) return null

            // 8. Normalize, then move each corner a hair inside the page edge
            val nx = FloatArray(8)
            for (i in 0..3) {
                nx[i * 2] = pts[i * 2] / w
                nx[i * 2 + 1] = pts[i * 2 + 1] / h
            }
            val cxm = (nx[0] + nx[2] + nx[4] + nx[6]) / 4f
            val cym = (nx[1] + nx[3] + nx[5] + nx[7]) / 4f
            val inset = 0.004f
            for (i in 0..3) {
                val x = nx[i * 2]
                val y = nx[i * 2 + 1]
                nx[i * 2] = (if (x > cxm) x - inset else x + inset).coerceIn(0.002f, 0.998f)
                nx[i * 2 + 1] = (if (y > cym) y - inset else y + inset).coerceIn(0.002f, 0.998f)
            }
            return nx
        } catch (e: Throwable) {
            return null
        }
    }

    private fun boxBlur(src: IntArray, dst: IntArray, w: Int, h: Int) {
        val tmp = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var s = 0
                for (k in -1..1) {
                    val xx = (x + k).coerceIn(0, w - 1)
                    s += src[y * w + xx]
                }
                tmp[y * w + x] = s / 3
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var s = 0
                for (k in -1..1) {
                    val yy = (y + k).coerceIn(0, h - 1)
                    s += tmp[yy * w + x]
                }
                dst[y * w + x] = s / 3
            }
        }
    }

    private fun otsu(gray: IntArray): Int {
        val hist = IntArray(256)
        for (v in gray) hist[v.coerceIn(0, 255)]++
        val total = gray.size
        var sum = 0L
        for (i in 0..255) sum += i.toLong() * hist[i]

        var sumB = 0L
        var wB = 0
        var maxVar = -1.0
        var thresh = 128
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t.toLong() * hist[t]
            val mB = sumB.toDouble() / wB
            val mF = (sum - sumB).toDouble() / wF
            val v = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (v > maxVar) {
                maxVar = v
                thresh = t
            }
        }
        return thresh
    }

    private fun isConvex(p: FloatArray): Boolean {
        var sign = 0
        for (i in 0..3) {
            val ax = p[i * 2]
            val ay = p[i * 2 + 1]
            val bx = p[((i + 1) % 4) * 2]
            val by = p[((i + 1) % 4) * 2 + 1]
            val cx = p[((i + 2) % 4) * 2]
            val cy = p[((i + 2) % 4) * 2 + 1]
            val cross = (bx - ax) * (cy - by) - (by - ay) * (cx - bx)
            val s = if (cross > 1e-3f) 1 else if (cross < -1e-3f) -1 else 0
            if (s == 0) return false
            if (sign == 0) {
                sign = s
            } else if (sign != s) {
                return false
            }
        }
        return true
    }

    private fun polyArea(p: FloatArray): Float {
        var area = 0f
        for (i in 0..3) {
            val j = (i + 1) % 4
            area += p[i * 2] * p[j * 2 + 1] - p[j * 2] * p[i * 2 + 1]
        }
        return abs(area) * 0.5f
    }

    private fun isNearlyCollinear(p: FloatArray): Boolean {
        val area = polyArea(p)
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (i in 0..3) {
            minX = min(minX, p[i * 2])
            maxX = max(maxX, p[i * 2])
            minY = min(minY, p[i * 2 + 1])
            maxY = max(maxY, p[i * 2 + 1])
        }
        val bbox = (maxX - minX) * (maxY - minY)
        return bbox < 1f || area / bbox < 0.15f
    }
}
