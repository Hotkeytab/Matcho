package com.example.mymatchapp.ui.astral

import kotlin.math.*

internal enum class Shape { Ball, Drop, Ring, Block }

/** Unit meshes. Ball: radius 1. Drop: rounded base at y=0, tip at y=1. Ring: torus of radius 1. Block: rounded cube ±1. */
internal class Mesh(val positions: FloatArray, val normals: FloatArray, val indices: ShortArray) {
    companion object {
        private val cache = HashMap<Shape, Mesh>()

        fun of(shape: Shape): Mesh = synchronized(cache) {
            cache.getOrPut(shape) {
                when (shape) {
                    Shape.Ball -> sphere()
                    Shape.Drop -> lathe(28, 26) { v ->
                        if (v < .3f) {
                            val a = PI / 2 * (v / .3f)
                            floatArrayOf(sin(a).toFloat(), -.22f * cos(a).toFloat())
                        } else {
                            val u = (v - .3f) / .7f
                            floatArrayOf((1 - u).toDouble().pow(1.15).toFloat() * (1 - .1f * u * u), u)
                        }
                    }
                    Shape.Ring -> torus(64, 12, .032f)
                    Shape.Block -> rounded(6.0)
                }
            }
        }

        private fun sphere() = lathe(32, 22) { v ->
            val a = PI * v
            floatArrayOf(sin(a).toFloat(), -cos(a).toFloat())
        }

        /** Surface of revolution around y from a profile (radius, height) for v in 0..1. */
        private fun lathe(segments: Int, rings: Int, profile: (Float) -> FloatArray): Mesh {
            val pos = ArrayList<Float>()
            val nor = ArrayList<Float>()
            val idx = ArrayList<Short>()
            for (r in 0..rings) {
                val v = r / rings.toFloat()
                val p = profile(v)
                val e = 1e-3f
                val a = profile((v - e).coerceAtLeast(0f))
                val b = profile((v + e).coerceAtMost(1f))
                var dr = b[0] - a[0]
                var dy = b[1] - a[1]
                val l = sqrt(dr * dr + dy * dy).takeIf { it > 0 } ?: 1f
                dr /= l; dy /= l
                // Outward normal: profile tangent rotated by -90 degrees, poles point along y.
                var nx = dy
                var ny = -dr
                if (r == 0) { nx = 0f; ny = -1f }
                if (r == rings && p[0] < 1e-3f) { nx = 0f; ny = 1f }
                val nl = sqrt(nx * nx + ny * ny)
                for (s in 0..segments) {
                    val th = 2 * PI * s / segments
                    val c = cos(th).toFloat()
                    val sn = sin(th).toFloat()
                    pos += p[0] * c; pos += p[1]; pos += p[0] * sn
                    nor += nx / nl * c; nor += ny / nl; nor += nx / nl * sn
                }
            }
            val w = segments + 1
            for (r in 0 until rings) for (s in 0 until segments) {
                val a = r * w + s
                val b = a + w
                // Counter-clockwise seen from outside, so back-face culling hides the inside.
                idx += a.toShort(); idx += b.toShort(); idx += (a + 1).toShort()
                idx += (a + 1).toShort(); idx += b.toShort(); idx += (b + 1).toShort()
            }
            return Mesh(pos.toFloatArray(), nor.toFloatArray(), idx.toShortArray())
        }

        private fun torus(major: Int, minor: Int, tube: Float): Mesh {
            val pos = ArrayList<Float>()
            val nor = ArrayList<Float>()
            val idx = ArrayList<Short>()
            for (i in 0..major) for (j in 0..minor) {
                val u = 2 * PI * i / major
                val v = 2 * PI * j / minor
                val cx = cos(u).toFloat()
                val cz = sin(u).toFloat()
                val nx = cos(v).toFloat() * cx
                val ny = sin(v).toFloat()
                val nz = cos(v).toFloat() * cz
                pos += cx + tube * nx; pos += tube * ny; pos += cz + tube * nz
                nor += nx; nor += ny; nor += nz
            }
            val w = minor + 1
            for (i in 0 until major) for (j in 0 until minor) {
                val a = i * w + j
                val b = a + w
                idx += a.toShort(); idx += (a + 1).toShort(); idx += b.toShort()
                idx += (a + 1).toShort(); idx += (b + 1).toShort(); idx += b.toShort()
            }
            return Mesh(pos.toFloatArray(), nor.toFloatArray(), idx.toShortArray())
        }

        /** Superellipsoid |x|^n + |y|^n + |z|^n = 1: a cube with soft edges. */
        private fun rounded(n: Double): Mesh {
            val ball = sphere()
            val pos = FloatArray(ball.positions.size)
            val nor = FloatArray(ball.positions.size)
            for (i in 0 until ball.positions.size / 3) {
                val d = DoubleArray(3) { ball.positions[i * 3 + it].toDouble() }
                val k = d.sumOf { abs(it).pow(n) }.pow(1 / n).takeIf { it > 0 } ?: 1.0
                val p = DoubleArray(3) { d[it] / k }
                val g = DoubleArray(3) { sign(p[it]) * abs(p[it]).pow(n - 1) }
                val gl = sqrt(g.sumOf { it * it }).takeIf { it > 0 } ?: 1.0
                for (a in 0..2) {
                    pos[i * 3 + a] = p[a].toFloat()
                    nor[i * 3 + a] = (g[a] / gl).toFloat()
                }
            }
            return Mesh(pos, nor, ball.indices)
        }
    }
}

/** Column-major 4x4 matrices, as used by Filament and OpenGL. */
internal object M {
    fun identity() = FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }

    fun mul(a: FloatArray, b: FloatArray, out: FloatArray = FloatArray(16)): FloatArray {
        val r = if (out === a || out === b) FloatArray(16) else out
        for (c in 0..3) for (row in 0..3) {
            var s = 0f
            for (k in 0..3) s += a[k * 4 + row] * b[c * 4 + k]
            r[c * 4 + row] = s
        }
        if (r !== out) r.copyInto(out)
        return out
    }

    fun translate(x: Float, y: Float, z: Float) = identity().also { it[12] = x; it[13] = y; it[14] = z }
    fun scale(x: Float, y: Float, z: Float) = FloatArray(16).also { it[0] = x; it[5] = y; it[10] = z; it[15] = 1f }

    fun rotX(deg: Float): FloatArray {
        val (c, s) = cs(deg)
        return identity().also { it[5] = c; it[6] = s; it[9] = -s; it[10] = c }
    }

    fun rotY(deg: Float): FloatArray {
        val (c, s) = cs(deg)
        return identity().also { it[0] = c; it[2] = -s; it[8] = s; it[10] = c }
    }

    fun rotZ(deg: Float): FloatArray {
        val (c, s) = cs(deg)
        return identity().also { it[0] = c; it[1] = s; it[4] = -s; it[5] = c }
    }

    /** [m] applied around the pivot (x, y, z). */
    fun about(x: Float, y: Float, z: Float, m: FloatArray) = mul(translate(x, y, z), mul(m, translate(-x, -y, -z)))

    /** Rotation taking +y to the direction [d]. */
    fun alignY(d: FloatArray): FloatArray {
        val l = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2])
        if (l <= 0f) return identity()
        val y = floatArrayOf(d[0] / l, d[1] / l, d[2] / l)
        val ref = if (abs(y[2]) < .9f) floatArrayOf(0f, 0f, 1f) else floatArrayOf(1f, 0f, 0f)
        val c = cross(y, ref)
        val cl = sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2])
        val x = floatArrayOf(c[0] / cl, c[1] / cl, c[2] / cl)
        val z = cross(x, y)
        return floatArrayOf(x[0], x[1], x[2], 0f, y[0], y[1], y[2], 0f, z[0], z[1], z[2], 0f, 0f, 0f, 0f, 1f)
    }

    private fun cross(a: FloatArray, b: FloatArray) =
        floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

    private fun cs(deg: Float): Pair<Float, Float> {
        val r = Math.toRadians(deg.toDouble())
        return cos(r).toFloat() to sin(r).toFloat()
    }
}
