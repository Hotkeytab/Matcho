package com.example.mymatchapp.ui.astral

import kotlin.math.*

/**
 * One seamless body: the soft parts of a [Figure] fused into a single mesh, like a moulded
 * plush. Each vertex carries its colour (linear RGBA), up to four joints and their weights,
 * so the joints of Figure.animate bend the body without any visible seam.
 */
internal class Skin(
    val positions: FloatArray,
    val normals: FloatArray,
    val colors: FloatArray,
    val bones: ShortArray,
    val weights: FloatArray,
    val indices: IntArray,
) {
    val vertexCount get() = positions.size / 3
}

/**
 * Builds a [Skin] from ellipsoids and rounded cones. The shapes are merged with a smooth
 * minimum of their distance fields, sampled on a grid and turned into a surface with surface
 * nets, then relaxed (Taubin) so no grid steps remain. Pure Kotlin, run off the main thread.
 */
internal object Sculpt {
    /** Grid step and fusion radius, in Familiar drawing units (a creature is about 120 high). */
    const val CELL = 1.25f
    const val BLEND = 6f
    private const val COLOR_SOFTNESS = 1.1f
    private const val BONE_SOFTNESS = 2.4f

    /** A primitive in its own unscaled frame: rotation rows, translation and radii. */
    class Prim(part: Part, val argb: Int) {
        val joint = part.joint.ordinal
        val cone = part.shape == Shape.Drop
        private val r = FloatArray(3)
        private val rot = FloatArray(9)
        private val t = floatArrayOf(part.local[12], part.local[13], part.local[14])
        val center = FloatArray(3)
        val reach: Float

        init {
            val m = part.local
            for (c in 0..2) {
                val len = sqrt(m[c * 4] * m[c * 4] + m[c * 4 + 1] * m[c * 4 + 1] + m[c * 4 + 2] * m[c * 4 + 2])
                r[c] = max(len, 1e-3f)
                for (k in 0..2) rot[c * 3 + k] = m[c * 4 + k] / r[c]
            }
            if (cone) {
                for (k in 0..2) center[k] = t[k] + rot[3 + k] * r[1] / 2
                reach = r[1] / 2 + r[0]
            } else {
                t.copyInto(center)
                reach = max(r[0], max(r[1], r[2]))
            }
        }

        /** Signed distance (approximate for ellipsoids), negative inside. */
        fun distance(x: Float, y: Float, z: Float): Float {
            val dx = x - t[0]; val dy = y - t[1]; val dz = z - t[2]
            val q0 = rot[0] * dx + rot[1] * dy + rot[2] * dz
            val q1 = rot[3] * dx + rot[4] * dy + rot[5] * dz
            val q2 = rot[6] * dx + rot[7] * dy + rot[8] * dz
            if (cone) {
                // Rounded cone from the base (radius r0) to the tip (thin), along local y.
                val ra = r[0]; val rb = r[0] * .12f; val h = r[1]
                val qx = sqrt(q0 * q0 + q2 * q2)
                val b = ((ra - rb) / h).coerceIn(-.99f, .99f)
                val a = sqrt(1 - b * b)
                val k = -b * qx + a * q1
                if (k < 0) return sqrt(qx * qx + q1 * q1) - ra
                if (k > a * h) return sqrt(qx * qx + (q1 - h) * (q1 - h)) - rb
                return a * qx + b * q1 - ra
            }
            val x0 = q0 / r[0]; val x1 = q1 / r[1]; val x2 = q2 / r[2]
            val k0 = sqrt(x0 * x0 + x1 * x1 + x2 * x2)
            val y0 = x0 / r[0]; val y1 = x1 / r[1]; val y2 = x2 / r[2]
            val k1 = sqrt(y0 * y0 + y1 * y1 + y2 * y2)
            return if (k1 < 1e-6f) -min(r[0], min(r[1], r[2])) else k0 * (k0 - 1) / k1
        }
    }

    private fun smin(a: Float, b: Float): Float {
        val h = max(BLEND - abs(a - b), 0f) / BLEND
        return min(a, b) - h * h * BLEND * .25f
    }

    /** Value of the fused distance field at a point (negative inside the body). */
    fun field(shapes: List<Prim>, x: Float, y: Float, z: Float): Float {
        var f = 1e4f
        for (p in shapes) f = smin(f, p.distance(x, y, z))
        return f
    }

    /** Depth (z) where a ray parallel to z through (x, y) leaves the body, searched near [z]. */
    fun front(shapes: List<Prim>, x: Float, y: Float, z: Float): Float? {
        var at = z
        if (field(shapes, x, y, at) > 0) {
            // Outside: walk back into the body.
            repeat(80) { at -= .25f; if (field(shapes, x, y, at) <= 0) return at + .125f }
            return null
        }
        repeat(120) { at += .25f; if (field(shapes, x, y, at) > 0) return at - .125f }
        return null
    }

    fun build(shapes: List<Prim>, tints: List<Prim>, joints: Int): Skin {
        require(shapes.isNotEmpty())
        val pad = BLEND + 3 * CELL
        val lo = FloatArray(3) { a -> shapes.minOf { it.center[a] - it.reach } - pad }
        val hi = FloatArray(3) { a -> shapes.maxOf { it.center[a] + it.reach } + pad }
        val n = IntArray(3) { ceil((hi[it] - lo[it]) / CELL).toInt() + 1 }
        val nx = n[0]; val ny = n[1]; val nz = n[2]
        val field = FloatArray(nx * ny * nz) { 1e4f }
        fun index(i: Int, j: Int, k: Int) = (k * ny + j) * nx + i

        // Distance field, each primitive only touching the grid points it can influence.
        for (p in shapes) {
            val from = IntArray(3) { a -> floor((p.center[a] - p.reach - BLEND - lo[a]) / CELL).toInt().coerceIn(0, n[a] - 1) }
            val to = IntArray(3) { a -> ceil((p.center[a] + p.reach + BLEND - lo[a]) / CELL).toInt().coerceIn(0, n[a] - 1) }
            for (k in from[2]..to[2]) {
                val z = lo[2] + k * CELL
                for (j in from[1]..to[1]) {
                    val y = lo[1] + j * CELL
                    var at = index(from[0], j, k)
                    for (i in from[0]..to[0]) {
                        val d = p.distance(lo[0] + i * CELL, y, z)
                        field[at] = smin(field[at], d)
                        at++
                    }
                }
            }
        }

        // Surface nets: one vertex per cell crossing the surface, at the mean edge crossing.
        val cells = IntArray((nx - 1) * (ny - 1) * (nz - 1)) { -1 }
        fun cell(i: Int, j: Int, k: Int) = (k * (ny - 1) + j) * (nx - 1) + i
        val pos = FloatList()
        val corner = FloatArray(8)
        val edges = arrayOf(intArrayOf(0, 1), intArrayOf(2, 3), intArrayOf(4, 5), intArrayOf(6, 7),
            intArrayOf(0, 2), intArrayOf(1, 3), intArrayOf(4, 6), intArrayOf(5, 7),
            intArrayOf(0, 4), intArrayOf(1, 5), intArrayOf(2, 6), intArrayOf(3, 7))
        for (k in 0 until nz - 1) for (j in 0 until ny - 1) for (i in 0 until nx - 1) {
            var inside = 0
            for (c in 0..7) {
                corner[c] = field[index(i + (c and 1), j + (c shr 1 and 1), k + (c shr 2 and 1))]
                if (corner[c] < 0) inside++
            }
            if (inside == 0 || inside == 8) continue
            var sx = 0f; var sy = 0f; var sz = 0f; var count = 0
            for (e in edges) {
                val a = corner[e[0]]; val b = corner[e[1]]
                if ((a < 0) == (b < 0)) continue
                val f = a / (a - b)
                val ax = (e[0] and 1).toFloat(); val ay = (e[0] shr 1 and 1).toFloat(); val az = (e[0] shr 2 and 1).toFloat()
                val bx = (e[1] and 1).toFloat(); val by = (e[1] shr 1 and 1).toFloat(); val bz = (e[1] shr 2 and 1).toFloat()
                sx += ax + (bx - ax) * f; sy += ay + (by - ay) * f; sz += az + (bz - az) * f
                count++
            }
            cells[cell(i, j, k)] = pos.size / 3
            pos.add(lo[0] + (i + sx / count) * CELL)
            pos.add(lo[1] + (j + sy / count) * CELL)
            pos.add(lo[2] + (k + sz / count) * CELL)
        }

        // One quad per grid edge crossing the surface, wound to face outwards.
        val tris = IntList()
        fun quad(a: Int, b: Int, c: Int, d: Int, flip: Boolean) {
            if (a < 0 || b < 0 || c < 0 || d < 0) return
            if (!flip) { tris.add(a); tris.add(b); tris.add(c); tris.add(a); tris.add(c); tris.add(d) }
            else { tris.add(a); tris.add(c); tris.add(b); tris.add(a); tris.add(d); tris.add(c) }
        }
        for (k in 1 until nz - 1) for (j in 1 until ny - 1) for (i in 0 until nx - 1) {
            val p = field[index(i, j, k)]; val q = field[index(i + 1, j, k)]
            if ((p < 0) == (q < 0)) continue
            quad(cells[cell(i, j - 1, k - 1)], cells[cell(i, j, k - 1)], cells[cell(i, j, k)], cells[cell(i, j - 1, k)], p >= 0)
        }
        for (k in 1 until nz - 1) for (j in 0 until ny - 1) for (i in 1 until nx - 1) {
            val p = field[index(i, j, k)]; val q = field[index(i, j + 1, k)]
            if ((p < 0) == (q < 0)) continue
            quad(cells[cell(i - 1, j, k - 1)], cells[cell(i - 1, j, k)], cells[cell(i, j, k)], cells[cell(i, j, k - 1)], p >= 0)
        }
        for (k in 0 until nz - 1) for (j in 1 until ny - 1) for (i in 1 until nx - 1) {
            val p = field[index(i, j, k)]; val q = field[index(i, j, k + 1)]
            if ((p < 0) == (q < 0)) continue
            quad(cells[cell(i - 1, j - 1, k)], cells[cell(i, j - 1, k)], cells[cell(i, j, k)], cells[cell(i - 1, j, k)], p >= 0)
        }
        val positions = pos.toArray()
        val indices = tris.toArray()
        relax(positions, indices)
        val normals = normals(positions, indices)

        // Colours and joint weights from the distance to each primitive.
        val count = positions.size / 3
        val colors = FloatArray(count * 4)
        val bones = ShortArray(count * 4)
        val weights = FloatArray(count * 4)
        val d = FloatArray(shapes.size)
        val perJoint = FloatArray(joints)
        for (v in 0 until count) {
            val x = positions[v * 3]; val y = positions[v * 3 + 1]; val z = positions[v * 3 + 2]
            var best = Float.MAX_VALUE
            for (s in shapes.indices) { d[s] = shapes[s].distance(x, y, z); best = min(best, d[s]) }
            var r = 0f; var g = 0f; var b = 0f; var cw = 0f
            perJoint.fill(0f)
            for (s in shapes.indices) {
                val gap = d[s] - best
                val wc = exp(-gap / COLOR_SOFTNESS)
                val c = shapes[s].argb
                r += wc * linear(c shr 16 and 255); g += wc * linear(c shr 8 and 255); b += wc * linear(c and 255)
                cw += wc
                perJoint[shapes[s].joint] += exp(-gap / BONE_SOFTNESS)
            }
            r /= cw; g /= cw; b /= cw
            for (tint in tints) {
                val t = ((1.2f - tint.distance(x, y, z)) / 1.8f).coerceIn(0f, 1f)
                if (t <= 0f) continue
                val s = t * t * (3 - 2 * t)
                val c = tint.argb
                r += (linear(c shr 16 and 255) - r) * s
                g += (linear(c shr 8 and 255) - g) * s
                b += (linear(c and 255) - b) * s
            }
            colors[v * 4] = r; colors[v * 4 + 1] = g; colors[v * 4 + 2] = b; colors[v * 4 + 3] = 1f
            // Four strongest joints, normalised.
            var total = 0f
            for (slot in 0..3) {
                var top = -1
                for (j in 0 until joints) if (perJoint[j] > 0f && (top < 0 || perJoint[j] > perJoint[top])) top = j
                if (top < 0) { bones[v * 4 + slot] = 0; weights[v * 4 + slot] = 0f; continue }
                bones[v * 4 + slot] = top.toShort()
                weights[v * 4 + slot] = perJoint[top]
                total += perJoint[top]
                perJoint[top] = 0f
            }
            for (slot in 0..3) weights[v * 4 + slot] /= total
        }
        return Skin(positions, normals, colors, bones, weights, indices)
    }

    /** Taubin smoothing: removes the grid steps without shrinking the volume. */
    private fun relax(p: FloatArray, tris: IntArray) {
        val count = p.size / 3
        val neighbours = Array(count) { IntList() }
        for (t in tris.indices step 3) for (e in 0..2) {
            val a = tris[t + e]; val b = tris[t + (e + 1) % 3]
            if (!neighbours[a].contains(b)) { neighbours[a].add(b); neighbours[b].add(a) }
        }
        val next = FloatArray(p.size)
        repeat(3) {
            for (factor in floatArrayOf(.55f, -.58f)) {
                for (v in 0 until count) {
                    val list = neighbours[v]
                    for (a in 0..2) {
                        if (list.size == 0) { next[v * 3 + a] = p[v * 3 + a]; continue }
                        var mean = 0f
                        for (i in 0 until list.size) mean += p[list[i] * 3 + a]
                        mean /= list.size
                        next[v * 3 + a] = p[v * 3 + a] + factor * (mean - p[v * 3 + a])
                    }
                }
                next.copyInto(p)
            }
        }
    }

    private fun normals(p: FloatArray, tris: IntArray): FloatArray {
        val n = FloatArray(p.size)
        for (t in tris.indices step 3) {
            val a = tris[t] * 3; val b = tris[t + 1] * 3; val c = tris[t + 2] * 3
            val ux = p[b] - p[a]; val uy = p[b + 1] - p[a + 1]; val uz = p[b + 2] - p[a + 2]
            val vx = p[c] - p[a]; val vy = p[c + 1] - p[a + 1]; val vz = p[c + 2] - p[a + 2]
            val nx = uy * vz - uz * vy; val ny = uz * vx - ux * vz; val nz = ux * vy - uy * vx
            for (i in intArrayOf(a, b, c)) { n[i] += nx; n[i + 1] += ny; n[i + 2] += nz }
        }
        for (v in 0 until n.size / 3) {
            val l = sqrt(n[v * 3] * n[v * 3] + n[v * 3 + 1] * n[v * 3 + 1] + n[v * 3 + 2] * n[v * 3 + 2])
            if (l > 0) { n[v * 3] /= l; n[v * 3 + 1] /= l; n[v * 3 + 2] /= l } else n[v * 3 + 1] = 1f
        }
        return n
    }

    private fun linear(c: Int): Float = (c / 255f).toDouble().pow(2.2).toFloat()
}

/** Growable primitive lists, to avoid boxing on large meshes. */
internal class FloatList {
    private var data = FloatArray(4096)
    var size = 0; private set
    fun add(v: Float) { if (size == data.size) data = data.copyOf(size * 2); data[size++] = v }
    fun toArray() = data.copyOf(size)
}

internal class IntList {
    private var data = IntArray(8)
    var size = 0; private set
    fun add(v: Int) { if (size == data.size) data = data.copyOf(size * 2); data[size++] = v }
    operator fun get(i: Int) = data[i]
    fun contains(v: Int): Boolean { for (i in 0 until size) if (data[i] == v) return true; return false }
    fun toArray() = data.copyOf(size)
}
