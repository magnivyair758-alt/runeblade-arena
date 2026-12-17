package com.spellcast.duel.recognition

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A template ready for matching: [N] points, scaled into the reference square and centered.
 * Closed shapes (circles, triangles, stars...) are stored as a loop so that any start point can
 * be tried; every shape is also tried backwards, so neither the start point nor the drawing
 * direction matters.
 */
class ShapeTemplate(val name: String, raw: List<Pt>, closedHint: Boolean? = null) {
    val closed: Boolean = closedHint ?: ShapeMatcher.isClosed(raw)
    val xs = FloatArray(ShapeMatcher.N)
    val ys = FloatArray(ShapeMatcher.N)
    /** Unit tangents along the path. */
    val dx: FloatArray
    val dy: FloatArray

    init {
        val clean = StrokeCleaner.smooth(DollarRecognizer.resample(raw, StrokeCleaner.WORK_POINTS), 1)
        val pts = if (closed) ShapeMatcher.loop(clean) else DollarRecognizer.resample(clean, ShapeMatcher.N)
        ShapeMatcher.normalizeInto(pts, xs, ys)
        val path = ShapeMatcher.Path(xs, ys, closed)
        dx = path.dx
        dy = path.dy
    }
}

/**
 * Cleans a raw stroke before matching: drops the jittery points of the pinch moment (air mode),
 * smooths hand jitter and cuts the small hooks people leave at the start and the end.
 */
object StrokeCleaner {
    const val WORK_POINTS = 96

    fun clean(raw: List<Pt>, air: Boolean): List<Pt> {
        var pts = dedupe(raw)
        if (pts.size < 4) return pts
        if (air && pts.size >= 12) pts = trimPinch(pts)
        pts = DollarRecognizer.resample(pts, WORK_POINTS)
        pts = smooth(pts, if (air) 2 else 1)
        return dehook(pts)
    }

    private fun dedupe(p: List<Pt>): List<Pt> {
        val out = ArrayList<Pt>(p.size)
        for (q in p) if (out.isEmpty() || out.last() != q) out.add(q)
        return out
    }

    /** Drops up to 3 points at each end, as long as they are within 4% of the path. */
    private fun trimPinch(p: List<Pt>): List<Pt> {
        val limit = DollarRecognizer.pathLength(p) * 0.04f
        var s = 0
        var d = 0f
        while (s < 3 && d + DollarRecognizer.dist(p[s], p[s + 1]) <= limit) { d += DollarRecognizer.dist(p[s], p[s + 1]); s++ }
        var e = p.size - 1
        d = 0f
        while (p.size - 1 - e < 3 && d + DollarRecognizer.dist(p[e], p[e - 1]) <= limit) { d += DollarRecognizer.dist(p[e], p[e - 1]); e-- }
        return if (e - s >= 8) p.subList(s, e + 1) else p
    }

    /** [1 2 1] smoothing, endpoints kept. */
    fun smooth(p: List<Pt>, passes: Int): List<Pt> {
        var cur = p
        repeat(passes) {
            if (cur.size < 3) return cur
            val out = ArrayList<Pt>(cur.size)
            out.add(cur[0])
            for (i in 1 until cur.size - 1) {
                out.add(Pt((cur[i - 1].x + 2 * cur[i].x + cur[i + 1].x) / 4f, (cur[i - 1].y + 2 * cur[i].y + cur[i + 1].y) / 4f))
            }
            out.add(cur.last())
            cur = out
        }
        return cur
    }

    /**
     * Cuts a hook: a sharp turn (over 115 degrees) within the first or last 7% of an evenly
     * resampled stroke.
     */
    fun dehook(p: List<Pt>): List<Pt> {
        val n = p.size
        if (n < 30) return p
        val maxK = (n * 0.07f).toInt().coerceAtLeast(2)
        val look = 6
        fun turnAt(k: Int, fwd: Boolean): Float {
            val a = if (fwd) p[0] else p[n - 1]
            val b = if (fwd) p[k] else p[n - 1 - k]
            val c = if (fwd) p[min(n - 1, k + look)] else p[max(0, n - 1 - k - look)]
            return angle(b.x - a.x, b.y - a.y, c.x - b.x, c.y - b.y)
        }
        var start = 0
        var best = 115f
        for (k in 2..maxK) { val t = turnAt(k, true); if (t > best) { best = t; start = k } }
        var end = 0
        best = 115f
        for (k in 2..maxK) { val t = turnAt(k, false); if (t > best) { best = t; end = k } }
        return if (start == 0 && end == 0) p else p.subList(start, n - end)
    }

    /** Angle between two vectors in degrees (0 = same direction). */
    private fun angle(ax: Float, ay: Float, bx: Float, by: Float): Float {
        val la = sqrt(ax * ax + ay * ay)
        val lb = sqrt(bx * bx + by * by)
        if (la < 1e-4f || lb < 1e-4f) return 0f
        val c = ((ax * bx + ay * by) / (la * lb)).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(c.toDouble())).toFloat()
    }
}

/**
 * Point-to-point matching of a stroke against templates, invariant to the drawing direction,
 * to the start point of closed shapes, to small rotations (+-[ANGLE_RANGE]) and to uneven
 * stretching. The score is 1 - (average point distance / half the reference square's diagonal).
 */
object ShapeMatcher {
    const val N = 64
    const val SIZE = 250f
    val HALF_DIAGONAL = 0.5f * sqrt(2f * SIZE * SIZE)
    private val ANGLE_RANGE = Math.toRadians(32.0).toFloat()
    private val ANGLE_PRECISION = Math.toRadians(2.0).toFloat()
    private val PHI = 0.5f * (-1f + sqrt(5f))
    /** Shift step when trying start points of closed shapes. */
    private const val SHIFT_STEP = 2
    private val COARSE = floatArrayOf(-0.35f, 0f, 0.35f)
    private val COARSE_COS = FloatArray(3) { cos(COARSE[it]) }
    private val COARSE_SIN = FloatArray(3) { sin(COARSE[it]) }

    /** A shape is closed when its ends are within 20% of its size of each other. */
    fun isClosed(p: List<Pt>): Boolean {
        val b = DollarRecognizer.bounds(p)
        val size = max(b[2] - b[0], b[3] - b[1])
        return size > 0f && DollarRecognizer.dist(p.first(), p.last()) < size * 0.2f
    }

    /** The ends of the stroke are within 25% of its size. */
    fun nearlyClosed(p: List<Pt>): Boolean {
        val b = DollarRecognizer.bounds(p)
        val size = max(b[2] - b[0], b[3] - b[1])
        return size > 0f && DollarRecognizer.dist(p.first(), p.last()) < size * 0.25f
    }

    /** Resamples a closed path as a loop of [N] points (no duplicated end point). */
    fun loop(p: List<Pt>): List<Pt> {
        val closedPath = if (p.first() == p.last()) p else p + p.first()
        return DollarRecognizer.resample(closedPath, N + 1).dropLast(1)
    }

    /**
     * Scales to the reference square (each axis on its own, so stretched drawings still match,
     * but never stretching a thin axis more than 3x) and centers on the centroid.
     */
    fun normalizeInto(p: List<Pt>, xs: FloatArray, ys: FloatArray) {
        val b = DollarRecognizer.bounds(p)
        val w = max(b[2] - b[0], 1e-3f)
        val h = max(b[3] - b[1], 1e-3f)
        val big = max(w, h)
        val kx = SIZE / max(w, big / 3f)
        val ky = SIZE / max(h, big / 3f)
        var cx = 0f
        var cy = 0f
        for (i in 0 until N) { val q = p[i]; xs[i] = q.x * kx; ys[i] = q.y * ky; cx += xs[i]; cy += ys[i] }
        cx /= N; cy /= N
        for (i in 0 until N) { xs[i] -= cx; ys[i] -= cy }
    }

    /** Points plus unit tangent directions. */
    class Path(val xs: FloatArray, val ys: FloatArray, wrap: Boolean) {
        val dx = FloatArray(N)
        val dy = FloatArray(N)

        init {
            for (i in 0 until N) {
                val a = if (wrap) (i - 2 + N) % N else max(0, i - 2)
                val b = if (wrap) (i + 2) % N else min(N - 1, i + 2)
                val vx = xs[b] - xs[a]
                val vy = ys[b] - ys[a]
                val l = sqrt(vx * vx + vy * vy)
                if (l > 1e-4f) { dx[i] = vx / l; dy[i] = vy / l }
            }
        }

        fun reversed(wrap: Boolean): Path {
            val rx = FloatArray(N) { xs[N - 1 - it] }
            val ry = FloatArray(N) { ys[N - 1 - it] }
            return Path(rx, ry, wrap)
        }
    }

    /** A prepared candidate stroke (forwards and backwards). */
    class Candidate(points: List<Pt>) {
        val fwd: Path
        val back: Path
        /**
         * For closed templates: the stroke as a loop when its ends nearly meet (so a slightly
         * open or overshooting circle lines up with any start point), else the stroke itself.
         */
        val loopFwd: Path
        val loopBack: Path

        init {
            val xs = FloatArray(N)
            val ys = FloatArray(N)
            normalizeInto(DollarRecognizer.resample(points, N), xs, ys)
            fwd = Path(xs, ys, false)
            back = fwd.reversed(false)
            if (nearlyClosed(points)) {
                val lx = FloatArray(N)
                val ly = FloatArray(N)
                normalizeInto(loop(points), lx, ly)
                loopFwd = Path(lx, ly, true)
                loopBack = loopFwd.reversed(true)
            } else {
                loopFwd = fwd
                loopBack = back
            }
        }
    }

    /**
     * How much the drawing direction along the path counts, next to the point distance: it
     * separates shapes that cover the same area differently (an hourglass from a figure eight,
     * a triangle from an upside-down one).
     */
    @Volatile var directionWeight = 0.5f

    fun score(c: Candidate, t: ShapeTemplate): Float = 1f - distance(c, t) / HALF_DIAGONAL

    fun distance(c: Candidate, t: ShapeTemplate): Float {
        val angle = FloatArray(1)
        if (!t.closed) {
            val f = bestAngle(c.fwd, t, 0, angle) + directionCost(c.fwd, t, 0, angle[0])
            val r = bestAngle(c.back, t, 0, angle) + directionCost(c.back, t, 0, angle[0])
            return min(f, r)
        }
        // Closed: rank every start point (both directions) at three angles, refine the best four.
        val shifts = N / SHIFT_STEP
        val d0 = FloatArray(shifts * 2)
        for (s in 0 until shifts) {
            var f = Float.MAX_VALUE
            var r = Float.MAX_VALUE
            for (k in COARSE.indices) {
                f = min(f, pathDistance(c.loopFwd, t, s * SHIFT_STEP, COARSE_COS[k], COARSE_SIN[k]))
                r = min(r, pathDistance(c.loopBack, t, s * SHIFT_STEP, COARSE_COS[k], COARSE_SIN[k]))
            }
            d0[s] = f
            d0[shifts + s] = r
        }
        val order = d0.indices.sortedBy { d0[it] }
        var best = Float.MAX_VALUE
        for (k in 0 until 4) {
            val i = order[k]
            val shift = (i % shifts) * SHIFT_STEP
            val p = if (i < shifts) c.loopFwd else c.loopBack
            val d = bestAngle(p, t, shift, angle) + directionCost(p, t, shift, angle[0])
            best = min(best, d)
        }
        return best
    }

    /** Mean tangent disagreement (0 = same direction everywhere, 1 = opposite), as a distance. */
    private fun directionCost(p: Path, t: ShapeTemplate, shift: Int, angle: Float): Float {
        val w = directionWeight
        if (w <= 0f) return 0f
        val cs = cos(angle)
        val sn = sin(angle)
        var s = 0f
        for (i in 0 until N) {
            val j = (i + shift) % N
            val ux = p.dx[i] * cs - p.dy[i] * sn
            val uy = p.dx[i] * sn + p.dy[i] * cs
            s += (1f - (ux * t.dx[j] + uy * t.dy[j])) * 0.5f
        }
        return w * HALF_DIAGONAL * s / N
    }

    /** Golden-section search over the rotation for the smallest distance; the angle goes to [out]. */
    private fun bestAngle(p: Path, t: ShapeTemplate, shift: Int, out: FloatArray): Float {
        var a = -ANGLE_RANGE
        var b = ANGLE_RANGE
        var x1 = PHI * a + (1f - PHI) * b
        var f1 = pathDistance(p, t, shift, cos(x1), sin(x1))
        var x2 = (1f - PHI) * a + PHI * b
        var f2 = pathDistance(p, t, shift, cos(x2), sin(x2))
        while (abs(b - a) > ANGLE_PRECISION) {
            if (f1 < f2) {
                b = x2; x2 = x1; f2 = f1
                x1 = PHI * a + (1f - PHI) * b
                f1 = pathDistance(p, t, shift, cos(x1), sin(x1))
            } else {
                a = x1; x1 = x2; f1 = f2
                x2 = (1f - PHI) * a + PHI * b
                f2 = pathDistance(p, t, shift, cos(x2), sin(x2))
            }
        }
        val f0 = pathDistance(p, t, shift, 1f, 0f)
        val (best, at) = if (f1 < f2) f1 to x1 else f2 to x2
        if (f0 <= best) { out[0] = 0f; return f0 }
        out[0] = at
        return best
    }

    private fun pathDistance(p: Path, t: ShapeTemplate, shift: Int, cs: Float, sn: Float): Float {
        val xs = p.xs
        val ys = p.ys
        var d = 0f
        val tx = t.xs
        val ty = t.ys
        for (i in 0 until N) {
            val j = (i + shift) % N
            val x = xs[i] * cs - ys[i] * sn
            val y = xs[i] * sn + ys[i] * cs
            val dx = x - tx[j]
            val dy = y - ty[j]
            d += sqrt(dx * dx + dy * dy)
        }
        return d / N
    }
}
