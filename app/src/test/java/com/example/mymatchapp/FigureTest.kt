package com.example.mymatchapp

import com.example.mymatchapp.ui.astral.*
import org.junit.Assert.*
import org.junit.Test

class FigureTest {
    private val moods = listOf("", "like", "love", "haha", "wow", "mail", "sleep", "drag", "sad", "hide", "wake", "match")

    @Test fun everySignBuildsDrawableParts() {
        for (sign in 0..11) for ((level, item) in listOf(1 to "", 100 to "hat", 50 to "shades")) for (egg in listOf(false, true)) {
            val figure = Figure(sign, coats[sign].toInt(), level, item, egg)
            assertTrue(figure.parts.size > 20)
            assertTrue("Les pièces partagent les peintures", figure.paints.size < figure.parts.size)
            assertTrue(figure.parts.any { it.role == Role.Skin })
            figure.parts.forEach { part ->
                assertTrue(part.paint in figure.paints.indices)
                part.local.forEach { assertTrue(it.isFinite()) }
            }
            // Only the ground shadow is translucent; everything else uses the opaque material.
            assertEquals(1, figure.paints.count { (it.argb ushr 24) < 255 })
        }
    }

    @Test fun signsHaveDistinctSilhouettes() {
        val counts = (0..11).map { Figure(it, coats[it].toInt(), 1, "").parts.size }
        assertTrue("Les signes doivent varier", counts.toSet().size >= 6)
        assertEquals(2, Figure(2, coats[2].toInt(), 1, "").twins)
    }

    @Test fun posesStayFiniteAndBounded() {
        for (sign in 0..11) {
            val figure = Figure(sign, coats[sign].toInt(), 100, "cape")
            val out = Array(figure.parts.size) { FloatArray(16) }
            for (mood in moods) for (step in 0..96) {
                figure.animate(step * .25f, mood, (step % 8) / 7f, "", out)
                out.forEach { m ->
                    m.forEach { assertTrue(it.isFinite()) }
                    assertTrue("Pièce hors cadre ($sign, $mood)", kotlin.math.abs(m[12]) < 120 && kotlin.math.abs(m[13]) < 120)
                }
            }
        }
    }

    @Test fun closedEyesHideHighlights() {
        val figure = Figure(4, coats[4].toInt(), 1, "")
        val out = Array(figure.parts.size) { FloatArray(16) }
        val shine = figure.parts.indexOfFirst { it.joint == Joint.Shine }
        figure.animate(5f, "", 0f, "", out)
        assertTrue(out[shine][0] > .5f)
        figure.animate(5f, "sleep", 1f, "", out)
        assertTrue(out[shine][0] < .01f)
    }

    @Test fun eggIsASingleShellThatShowsItsHeart() {
        for (sign in 0..11) {
            val egg = Figure(sign, coats[sign].toInt(), 1, "", egg = true)
            assertEquals(1, egg.twins)
            assertTrue(egg.parts.none { it.joint == Joint.Head || it.joint == Joint.EyeL })
            val out = Array(egg.parts.size) { FloatArray(16) }
            val heart = egg.parts.indexOfFirst { it.joint == Joint.Heart }
            egg.animate(3f, "", 1f, "", out)
            assertTrue(out[heart][0] < .01f)
            egg.animate(3f, "love", .3f, "", out)
            assertTrue(out[heart][0] > .5f)
            for (mood in moods) for (step in 0..48) {
                egg.animate(step * .5f, mood, (step % 8) / 7f, "", out)
                out.forEach { m -> m.forEach { assertTrue(it.isFinite()) } }
            }
        }
    }

    @Test fun bodiesAreSingleClosedSkins() {
        for (sign in 0..11) for (egg in listOf(false, true)) {
            val figure = Figure(sign, coats[sign].toInt(), 100, "", egg)
            val started = System.nanoTime()
            val skins = figure.skins
            val ms = (System.nanoTime() - started) / 1_000_000
            println("Signe $sign œuf=$egg : ${skins.sumOf { it.vertexCount }} sommets en $ms ms")
            assertEquals(figure.twins, skins.size)
            for (skin in skins) {
                assertTrue(skin.vertexCount in 1500..60000)
                assertTrue(skin.indices.all { it in 0 until skin.vertexCount })
                // Closed surface: every edge is shared by exactly two triangles.
                val edges = HashMap<Long, Int>()
                for (t in skin.indices.indices step 3) for (e in 0..2) {
                    val a = skin.indices[t + e]; val b = skin.indices[t + (e + 1) % 3]
                    val key = minOf(a, b).toLong() shl 32 or maxOf(a, b).toLong()
                    edges[key] = (edges[key] ?: 0) + 1
                }
                assertTrue("Surface ouverte ($sign)", edges.values.count { it != 2 } < edges.size / 200)
                for (v in 0 until skin.vertexCount) {
                    val w = (0..3).sumOf { skin.weights[v * 4 + it].toDouble() }
                    assertEquals(1.0, w, 1e-3)
                    (0..3).forEach { assertTrue(skin.bones[v * 4 + it] in 0 until Joint.entries.size) }
                }
                // Normals point outwards: away from the body centre on average.
                var outward = 0.0
                for (v in 0 until skin.vertexCount) outward += skin.normals[v * 3] * skin.positions[v * 3] +
                    skin.normals[v * 3 + 1] * (skin.positions[v * 3 + 1] - 10) + skin.normals[v * 3 + 2] * skin.positions[v * 3 + 2]
                if (figure.twins == 1) assertTrue("Normales inversées ($sign)", outward > 0)
            }
        }
    }

    /** Front faces must point outwards, otherwise back-face culling shows the inside of each part. */
    @Test fun primitivesFaceOutwards() {
        for (shape in listOf(Shape.Ball, Shape.Drop, Shape.Block)) {
            val mesh = Mesh.of(shape)
            val p = mesh.positions
            var outward = 0; var total = 0
            for (t in mesh.indices.indices step 3) {
                val a = mesh.indices[t] * 3; val b = mesh.indices[t + 1] * 3; val c = mesh.indices[t + 2] * 3
                val ux = p[b] - p[a]; val uy = p[b + 1] - p[a + 1]; val uz = p[b + 2] - p[a + 2]
                val vx = p[c] - p[a]; val vy = p[c + 1] - p[a + 1]; val vz = p[c + 2] - p[a + 2]
                val nx = uy * vz - uz * vy; val ny = uz * vx - ux * vz; val nz = ux * vy - uy * vx
                if (nx * nx + ny * ny + nz * nz < 1e-12f) continue
                val cy = if (shape == Shape.Drop) .3f else 0f
                val dot = nx * (p[a] + p[b] + p[c]) + ny * (p[a + 1] + p[b + 1] + p[c + 1] - 3 * cy) + nz * (p[a + 2] + p[b + 2] + p[c + 2])
                total++
                if (dot > 0) outward++
            }
            assertTrue("$shape : $outward / $total faces vers l'extérieur", outward > total * .95)
        }
    }
}
