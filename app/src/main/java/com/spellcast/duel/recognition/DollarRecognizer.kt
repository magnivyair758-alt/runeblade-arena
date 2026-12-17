package com.spellcast.duel.recognition

import kotlin.math.sqrt

/** A simple 2D point used by the recognizer (screen coordinates, y grows downward). */
data class Pt(val x: Float, val y: Float)

/**
 * Path helpers shared by the recognizer, the templates and the rune drawings: resampling to
 * evenly spaced points (as in the $1 recognizer), bounds and lengths. Matching itself is in
 * [ShapeMatcher].
 */
object DollarRecognizer {
    /** Resamples a path to [n] points evenly spaced along its length. */
    fun resample(points: List<Pt>, n: Int): List<Pt> {
        val src = ArrayList(points)
        val interval = pathLength(src) / (n - 1)
        if (interval <= 0f) return List(n) { src.first() }
        var acc = 0f
        val out = ArrayList<Pt>(n)
        out.add(src[0])
        var i = 1
        while (i < src.size) {
            val a = src[i - 1]
            val b = src[i]
            val d = dist(a, b)
            if (acc + d >= interval && d > 0f) {
                val t = (interval - acc) / d
                val q = Pt(a.x + t * (b.x - a.x), a.y + t * (b.y - a.y))
                out.add(q)
                src.add(i, q) // q becomes the next starting point
                acc = 0f
            } else {
                acc += d
            }
            i++
        }
        // Rounding may leave us one short.
        while (out.size < n) out.add(src.last())
        while (out.size > n) out.removeAt(out.size - 1)
        return out
    }

    fun centroid(points: List<Pt>): Pt {
        var x = 0f
        var y = 0f
        for (p in points) { x += p.x; y += p.y }
        return Pt(x / points.size, y / points.size)
    }

    /** [minX, minY, maxX, maxY] */
    fun bounds(points: List<Pt>): FloatArray {
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (p in points) {
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }
        return floatArrayOf(minX, minY, maxX, maxY)
    }

    fun pathLength(points: List<Pt>): Float {
        var d = 0f
        for (i in 1 until points.size) d += dist(points[i - 1], points[i])
        return d
    }

    fun dist(a: Pt, b: Pt): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        return sqrt(dx * dx + dy * dy)
    }

}
