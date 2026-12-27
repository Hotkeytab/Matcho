package com.example.mymatchapp.ui.astral

import kotlin.math.*

/*
 * Volume version of Familiar. Coordinates reuse the 132-unit drawing of Familiar.kt with
 * y pointing up and z towards the viewer, so both companions keep the same proportions.
 * Each part is a rigid primitive attached to a joint, drawn by Creature3D. Pose.kt drives the joints, which keeps
 * the 24 s idle cycle and the reactions identical in 2D and 3D.
 */

internal enum class Joint { Shadow, Root, Head, EarL, EarR, ArmL, ArmR, LimbL, LimbR, FootL, FootR,
    Tail, EyeL, EyeR, Shine, Mouth, Joy, Heart, Mail, Halo, WingL, WingR, Snooze,
    // Emblèmes du signe : cimier (caché sous un chapeau), filet d'eau du Verseau, bulles des Poissons.
    Crest, Stream, Bubbles, Fishes,
    // Accessoires, cachés tant que leur humeur ou leur prop n'est pas active.
    Book, Pencil, Umbrella, Fan, Blades, Beanie, Santa, Party, Witch, Scarf, Shades, Skis, Plane }

/** Accessoires portés selon la météo ou la saison (voir [Ambience]). */
internal object Props {
    const val UMBRELLA = "umbrella"
    const val FAN = "fan"
    const val BEANIE = "beanie"
    const val SANTA = "santa"
    const val PARTY = "party"
    const val WITCH = "witch"
    const val SCARF = "scarf"
    const val SHADES = "shades"
}

internal data class Paint(val argb: Int, val rough: Float, val glow: Boolean = false)

/** Skin parts are fused into the body, Tint parts only colour it, Rigid parts stay separate. */
internal enum class Role { Rigid, Skin, Tint }

internal class Part(val joint: Joint, val twin: Int, val shape: Shape, val paint: Int, val local: FloatArray,
    val role: Role = Role.Rigid)

internal class Figure(sign: Int, coat: Int, level: Int, item: String, val egg: Boolean = false) {
    val sign = sign.coerceIn(0, 11)
    val parts = ArrayList<Part>()
    val paints = ArrayList<Paint>()
    val twins = if (this.sign == 2 && !egg) 2 else 1
    private val hasTail = this.sign !in listOf(3, 7, 9, 11)
    private var twin = 0
    private var role = Role.Rigid

    init {
        val c = coat
        val dark = mix(c, INK, .5f)
        val glow = mix(c, LIGHT, .48f)
        val fur = paint(c, .58f)
        val furDark = paint(dark, .62f)
        val furGlow = paint(glow, .55f)
        val cream = paint(LIGHT, .6f)
        val eye = paint(INK, .12f)
        val shine = paint(WHITE, .25f, true)
        val blush = paint(0xFFFA8A85.toInt(), .7f)
        val gold = paint(GOLD, .28f)
        val inner = paint(0xFFFFBFA4.toInt(), .7f)

        twin = -1
        ball(Joint.Shadow, paint(0x3D292043, 1f), 0f, 48f, 0f, 34f, .5f, 18f)
        if (egg) {
            // Unhatched: the Familiar egg, with its cream band, front star and highlight.
            twin = 0
            role = Role.Skin
            ball(Joint.Root, fur, 0f, 0f, 0f, 36f, 45f, 34f)
            role = Role.Tint
            ball(Joint.Root, furGlow, -6f, -8f, 6f, 29f, 34f, 28f)
            role = Role.Rigid
            for (i in 0 until 28) {
                val a = Math.toRadians(i * 360.0 / 28)
                ball(Joint.Root, cream, (35.6 * sin(a)).toFloat(), 8f, (33.6 * cos(a)).toFloat(), 3.4f, 3.4f, 3.4f)
            }
            ball(Joint.Root, paint(WHITE, .3f, true), 2f, -5f, 33f, 7.5f, 7.5f, 2.4f)
            for (i in 0 until 4) {
                val a = Math.toRadians(90.0 * i)
                drop(Joint.Root, paint(WHITE, .3f, true), floatArrayOf(2f, -5f, 33.4f),
                    floatArrayOf(2f + (13 * sin(a)).toFloat(), -5f - (13 * cos(a)).toFloat(), 32f), 3.6f)
            }
            ball(Joint.Root, cream, -15f, -24f, 25f, 5f, 5f, 2.5f)
            val heart = paint(0xFFFF385D.toInt(), .35f)
            ball(Joint.Heart, heart, 25.5f, -46f, 30f, 8f, 8f, 6f)
            ball(Joint.Heart, heart, 38.5f, -46f, 30f, 8f, 8f, 6f)
            drop(Joint.Heart, heart, floatArrayOf(32f, -43f, 30f), floatArrayOf(32f, -30f, 30f), 11f)
            for (i in 0..2) ball(Joint.Snooze, furGlow, 36f + i * 6, -40f - i * 14, 10f, 3f + i * 1.5f, 3f + i * 1.5f, 2f)
        }
        for (k in 0 until (if (egg) 0 else twins)) {
            twin = k
            role = Role.Skin
            // Tail behind the body: a chain of beads along the Familiar curve.
            if (hasTail) {
                for (i in 0..6) {
                    val t = i / 6f
                    val x = cubic(t, 16f, 39f, 53f, 43f)
                    val y = cubic(t, 32f, 48f, 28f, 9f)
                    ball(Joint.Tail, fur, x, y, -10f - 8f * t, 6.2f, 6.2f, 6.2f)
                }
                // Lion : touffe de crinière au bout ; Taureau : touffe sombre ; Sagittaire : queue de cheval.
                val tuft = when (this.sign) { 4 -> paint(0xFFEA682F.toInt(), .66f); 1, 8 -> furDark; else -> cream }
                ball(Joint.Tail, tuft, 43f, 8f, -18f, 7f, 8.5f, 7f)
                if (this.sign == 8) for (i in 0..2) drop(Joint.Tail, furDark, floatArrayOf(43f, 8f, -18f),
                    floatArrayOf(50f + i * 5f, 30f + i * 4f, -20f - i * 3f), 4.5f - i * .6f)
            }
            if (this.sign == 4) {
                val mane = paint(0xFFEA682F.toInt(), .66f)
                for (i in 0 until 12) {
                    val a = Math.toRadians(i * 30.0)
                    ball(Joint.Head, mane, (44 * sin(a)).toFloat(), (-6 - 42 * cos(a)).toFloat(), -15f, 13f, 13f, 9f)
                    val b = Math.toRadians(i * 30.0 + 15)
                    ball(Joint.Head, mane, (37 * sin(b)).toFloat(), (-6 - 35 * cos(b)).toFloat(), -21f, 12f, 12f, 8f)
                }
            }
            for (s in listOf(-1f, 1f)) {
                val ear = if (s < 0) Joint.EarL else Joint.EarR
                when (this.sign) {
                    // Bélier et Taureau : oreilles tombantes sur le côté, cornes posées ensuite sur la tête.
                    0, 1 -> drop(ear, furDark, floatArrayOf(30f * s, -8f, 2f), floatArrayOf(47f * s, -1f, 4f), 7.5f)
                    // Capricorne : oreilles de chèvre à l'horizontale (cornes posées dans emblem).
                    9 -> {
                        drop(ear, furDark, floatArrayOf(29f * s, -14f, 2f), floatArrayOf(51f * s, -8f, 5f), 6.5f)
                        role = Role.Tint
                        drop(ear, inner, floatArrayOf(31f * s, -13f, 6f), floatArrayOf(47f * s, -8f, 8f), 3.4f)
                        role = Role.Skin
                    }
                    // Cancer : yeux pédonculés à la place des oreilles.
                    3 -> {
                        role = Role.Rigid
                        drop(ear, furDark, floatArrayOf(13f * s, -32f, 6f), floatArrayOf(19f * s, -55f, 6f), 2.6f)
                        ball(ear, furDark, 19f * s, -57f, 6f, 6f, 6f, 6f)
                        ball(ear, eye, 19f * s, -57f, 11.5f, 3f, 3.4f, 1.4f)
                        ball(ear, shine, 18f * s, -58.5f, 12.8f, 1.1f, 1.1f, .6f)
                        role = Role.Skin
                    }
                    7 -> {
                        ball(ear, fur, 44f * s, 6f, 4f, 7f, 11f, 7f)
                        arc(ear, furDark, 44f * s, -6f, 10f * s, 11f, -36f, 267f, 9, 4.4f, 6f)
                    }
                    11 -> {
                        ball(ear, furGlow, 38f * s, 4f, 0f, 15f, 12f, 3.5f, ay = 25f * s)
                        ball(ear, fur, 39f * s, 13f, 1f, 12f, 7f, 3.5f, ay = 25f * s)
                    }
                    4 -> ball(ear, gold, 28f * s, -30f, 4f, 10f, 10f, 6f)
                    10 -> {
                        ball(ear, furGlow, 26f * s, -36f, 2f, 9f, 16f, 7f, az = -14f * s)
                        ball(ear, gold, 25f * s, -50f, 2f, 4.5f, 4.5f, 4.5f)
                    }
                    else -> {
                        val tip = if (this.sign == 8) -58f else -48f
                        drop(ear, furDark, floatArrayOf(22f * s, -26f, 0f), floatArrayOf(32f * s, tip, -2f), 10f)
                        role = Role.Tint
                        drop(ear, inner, floatArrayOf(23f * s, -28f, 5f), floatArrayOf(30f * s, tip + 9f, 3f), 5.5f)
                        role = Role.Skin
                    }
                }
                if (this.sign == 6 || this.sign == 10 || level >= 50 || item == "cape") {
                    val wing = if (item == "cape") furDark else cream
                    val joint = if (s < 0) Joint.WingL else Joint.WingR
                    for (i in 0..2) ball(joint, wing, (39f - i * 4) * s, 15f + i * 8, -14f, 15f - i * 2, 6f, 3f, ay = -20f * s)
                }
                // Feet and arms.
                ball(if (s < 0) Joint.FootL else Joint.FootR, furDark, 16f * s, 41f, 6f, 11f, 7f, 10f)
                // No separate limb: the body skin stretches between shoulder and paw.
                val arm = if (s < 0) Joint.ArmL else Joint.ArmR
                ball(arm, furDark, 24f * s, 27f, 10f, 8.5f, 9.5f, 8f)
                role = Role.Tint
                ball(arm, furGlow, 24f * s, 27f, 12f, 7f, 8f, 7f)
                role = Role.Skin
            }
            // Body, belly and accessories.
            ball(Joint.Root, fur, 0f, 23f, 0f, 27f, 23f, 22f)
            ball(Joint.Root, cream, 0f, 27f, 10f, 18f, 15f, 12f)
            if (item == "bow" || level >= 5) {
                role = Role.Rigid
                ball(Joint.Root, furDark, -6f, 21f, 20f, 7f, 5f, 4f)
                ball(Joint.Root, furDark, 6f, 21f, 20f, 7f, 5f, 4f)
                ball(Joint.Root, gold, 0f, 21f, 23f, 4f, 4f, 4f)
                role = Role.Skin
            }
            // Head and face.
            ball(Joint.Head, fur, 0f, -6.5f, 0f, 37f, 31.5f, 30f)
            ball(Joint.Head, cream, 0f, 5f, 15f, 26f, 16f, 15f)
            // Face details: glossy eyes and nose on top of the fur, blush painted into it.
            role = Role.Rigid
            for (s in listOf(-1f, 1f)) {
                val e = if (s < 0) Joint.EyeL else Joint.EyeR
                ball(e, eye, 15f * s, 0f, 26.3f, 6.6f, 8f, 3.4f, ay = 18f * s)
                ball(Joint.Shine, shine, 15f * s - 2f, -3f, 29.6f, 2.6f, 2.6f, 1.2f)
                ball(Joint.Shine, furGlow, 15f * s + 2f, 3f, 29.4f, 1.5f, 1.5f, .8f)
                role = Role.Tint
                ball(Joint.Head, blush, 22f * s, 9f, 22.2f, 6f, 3.5f, 2f, ay = 34f * s)
                role = Role.Rigid
                if (item == "shades") ball(Joint.Head, eye, 15f * s, 0f, 28f, 10f, 10f, 2.5f, ay = 18f * s)
            }
            if (item == "shades") block(Joint.Head, eye, 0f, 0f, 29.5f, 6f, 1.3f, 1f)
            ball(Joint.Head, eye, 0f, 6f, 30.4f, 3.2f, 2.2f, 2f)
            ball(Joint.Mouth, eye, 0f, 12.5f, 29.2f, 4.2f, 1.5f, 1.4f)
            ball(Joint.Joy, eye, 0f, 14f, 28.4f, 6f, 4f, 2.2f)
            ball(Joint.Joy, paint(0xFFFF7984.toInt(), .5f), 0f, 16f, 29.6f, 4f, 2f, 1.5f)
            val star = if (level >= 20) 6f else 4f
            role = Role.Tint
            ball(Joint.Head, cream, 0f, -23f, 25.2f, star, star, 2.2f)
            role = Role.Rigid
            if (item == "hat" || level >= 75) {
                ball(Joint.Head, gold, 0f, -35f, 0f, 24f, 3f, 22f)
                block(Joint.Head, gold, 0f, -43f, 0f, 15f, 8.5f, 13f)
            }
            // Reaction props, hidden until their mood.
            val heart = paint(0xFFFF385D.toInt(), .35f)
            ball(Joint.Heart, heart, -6.5f, 24f, 33f, 8f, 8f, 6f)
            ball(Joint.Heart, heart, 6.5f, 24f, 33f, 8f, 8f, 6f)
            drop(Joint.Heart, heart, floatArrayOf(0f, 27f, 33f), floatArrayOf(0f, 40f, 33f), 11f)
            block(Joint.Mail, cream, 26f, 29f, 30f, 21f, 15f, 2f)
            drop(Joint.Mail, furDark, floatArrayOf(10f, 17f, 32.5f), floatArrayOf(26f, 31f, 32.5f), 1.4f)
            drop(Joint.Mail, furDark, floatArrayOf(42f, 17f, 32.5f), floatArrayOf(26f, 31f, 32.5f), 1.4f)
            ball(Joint.Mail, heart, 45f, 15f, 33f, 5.5f, 5.5f, 2.5f)
            for (i in 0..2) ball(Joint.Snooze, furGlow, 36f + i * 6, -16f - i * 14, 10f, 3f + i * 1.5f, 3f + i * 1.5f, 2f)
            accessories(k == 0, eye, cream, gold)
            emblem(k, c, fur, furDark, furGlow, cream, eye, shine, gold)
        }
        if (!egg) for (k in 0 until twins) seatFace(k)
        twin = -1
        role = Role.Rigid
        if (level >= 10 || item in listOf("stars", "legend", "frame", "moon")) {
            ring(Joint.Halo, paint(c, .3f), 0f, 0f, 0f, 55f, 74f)
            ball(Joint.Halo, gold, 55f, 0f, 0f, 5f, 5f, 5f)
            ball(Joint.Halo, paint(glow, .3f), -55f, 0f, 0f, 5f, 5f, 5f)
        }
        if (level >= 100) ring(Joint.Halo, gold, 0f, 0f, 0f, 60f, 106f)
    }

    /**
     * The fused body swells slightly where shapes meet, which would bury the eyes and nose.
     * Front details are moved along z so they sit on the real surface, as on a plush toy.
     */
    private fun seatFace(k: Int) {
        val shapes = parts.filter { it.twin == k && it.role == Role.Skin }.map { Sculpt.Prim(it, 0) }
        val front = listOf(Joint.Head, Joint.EyeL, Joint.EyeR, Joint.Mouth, Joint.Joy, Joint.Root, Joint.Shades)
        val eyes = HashMap<Boolean, Float>()
        fun shift(part: Part, embed: Float): Float? {
            val m = part.local
            val depth = sqrt(m[8] * m[8] + m[9] * m[9] + m[10] * m[10])
            val surface = Sculpt.front(shapes, m[12], m[13], m[14]) ?: return null
            return surface - depth * embed - m[14]
        }
        val detail = parts.filter { it.twin == k && it.role == Role.Rigid && it.joint in front && it.local[14] > 12f }
        for (part in detail.filter { it.joint == Joint.EyeL || it.joint == Joint.EyeR }) {
            shift(part, .35f)?.let { part.local[14] += it; eyes[part.local[12] > 0] = it }
        }
        // Highlights follow their eye.
        for (part in parts.filter { it.twin == k && it.joint == Joint.Shine }) {
            part.local[14] += eyes[part.local[12] > 0] ?: 0f
        }
        for (part in detail.filter { it.joint != Joint.EyeL && it.joint != Joint.EyeR }) {
            shift(part, .3f)?.let { part.local[14] += it }
        }
    }

    /** Horizontal ring of beads (brims, scarf), in Familiar coordinates. */
    private fun hoop(j: Joint, p: Int, y: Float, rx: Float, rz: Float, count: Int, r: Float, alt: Int = p) {
        for (i in 0 until count) {
            val a = 2 * PI * i / count
            ball(j, if (i % 2 == 0) p else alt, rx * cos(a).toFloat(), y, rz * sin(a).toFloat(), r, r, r)
        }
    }

    /**
     * Ce qui fait reconnaître le signe au premier coup d'œil, même en petit : cornes en spirale et
     * laine du Bélier, anneau du Taureau, pinces du Cancer, couronne de fleurs de la Vierge,
     * balance, dard du Scorpion, arc du Sagittaire, barbe et queue de poisson du Capricorne,
     * amphore du Verseau, nageoires et bulles des Poissons. Les animations restent celles du corps.
     */
    private fun emblem(k: Int, c: Int, fur: Int, furDark: Int, furGlow: Int, cream: Int, eye: Int, shine: Int, gold: Int) {
        role = Role.Rigid
        val white = paint(WHITE, .5f)
        fun star(j: Joint, p: Int, x: Float, y: Float, z: Float, r: Float) {
            ball(j, p, x, y, z, r * .45f, r * .45f, r * .3f)
            for (i in 0 until 5) {
                val a = Math.toRadians(72.0 * i)
                drop(j, p, floatArrayOf(x, y, z), floatArrayOf(x + r * sin(a).toFloat(), y - r * cos(a).toFloat(), z), r * .32f)
            }
        }
        /** Perle posée sur le ventre (bandoulière), à la surface de l'ellipsoïde du corps. */
        fun onBelly(j: Joint, p: Int, x: Float, y: Float, r: Float) {
            val q = 1f - (x / 27f).pow(2) - ((y - 23f) / 23f).pow(2)
            ball(j, p, x, y, 22f * sqrt(max(q, 0f)) + 1.2f, r, r, r * .7f)
        }
        when (sign) {
            0 -> {
                // Cornes enroulées en spirale de chaque côté et houppette de laine.
                val horn = paint(0xFFB8875A.toInt(), .42f)
                for (s in listOf(-1f, 1f)) for (i in 0..15) {
                    val t = i / 15f
                    val a = Math.toRadians(-115.0 + 420.0 * t)
                    val radius = 15f * (1f - .62f * t)
                    ball(Joint.Head, if (i % 3 == 2) paint(0xFF9C6E45.toInt(), .45f) else horn,
                        34f * s + s * radius * cos(a).toFloat(), -12f + radius * sin(a).toFloat(), 4f + 7f * t,
                        6.8f - 3.4f * t, 6.8f - 3.4f * t, 6.8f - 3.4f * t)
                }
                val wool = paint(WHITE, .95f)
                for ((x, y, z) in listOf(Triple(-13f, -32f, 15f), Triple(0f, -35f, 17f), Triple(13f, -32f, 15f),
                    Triple(-7f, -39f, 4f), Triple(7f, -39f, 4f), Triple(0f, -29f, 22f)))
                    ball(Joint.Head, wool, x, y, z, 8.5f, 8f, 8f)
            }
            1 -> {
                // Cornes de taureau, mèche sombre et anneau doré au museau.
                val horn = paint(0xFFF4E9D2.toInt(), .35f)
                for (s in listOf(-1f, 1f)) {
                    drop(Joint.Head, horn, floatArrayOf(24f * s, -27f, 2f), floatArrayOf(41f * s, -36f, 2f), 6.5f)
                    ball(Joint.Head, horn, 41f * s, -36f, 2f, 5f, 5f, 5f)
                    drop(Joint.Head, horn, floatArrayOf(41f * s, -36f, 2f), floatArrayOf(45f * s, -55f, 0f), 4.8f)
                }
                for ((x, y) in listOf(-7f to -34f, 7f to -34f, 0f to -37f)) ball(Joint.Head, furDark, x, y, 16f, 7.5f, 7f, 7f)
                val ring = paint(GOLD, .22f)
                for (i in 0 until 11) {
                    val a = Math.toRadians(180.0 * i / 10)
                    ball(Joint.Head, ring, 4.2f * cos(a).toFloat(), 8.5f + 4.2f * sin(a).toFloat(), 32.2f, 1.25f, 1.25f, 1.25f)
                }
            }
            2 -> star(Joint.Head, paint(0xFFFFC23D.toInt(), .25f), if (k == 0) -19f else 19f, -25f, 24f, 10f) // une étoile par jumeau, en miroir
            3, 7 -> {
                // Pinces : carapace et deux mâchoires ouvertes sur chaque patte.
                val shell = paint(if (sign == 3) mix(c, 0xFFE5484D.toInt(), .55f) else mix(c, INK, .3f), .35f)
                val big = if (sign == 3) 1f else .75f
                for (s in listOf(-1f, 1f)) {
                    val arm = if (s < 0) Joint.ArmL else Joint.ArmR
                    ball(arm, shell, 30f * s, 22f, 14f, 10f * big, 9f * big, 8f * big)
                    drop(arm, shell, floatArrayOf(32f * s, 16f, 16f), floatArrayOf(36f * s, 16f - 15f * big, 17f), 4.8f * big)
                    drop(arm, shell, floatArrayOf(37f * s, 22f, 16f), floatArrayOf((37f + 12f * big) * s, 14f - 4f * big, 17f), 4.2f * big)
                }
                if (sign == 7) {
                    // Queue segmentée qui passe par-dessus la tête, dard doré pointé vers l'avant.
                    for (i in 0..11) {
                        val t = i / 11f
                        val x = cubic(t, 14f, 50f, 44f, 14f)
                        val y = cubic(t, 36f, 22f, -64f, -66f)
                        val z = cubic(t, -18f, -30f, -24f, -6f)
                        val r = 8.5f - 3.5f * t
                        ball(Joint.Tail, if (i % 2 == 0) furDark else fur, x, y, z, r, r, r)
                    }
                    ball(Joint.Tail, gold, 12f, -66f, -3f, 5.5f, 5.5f, 5.5f)
                    drop(Joint.Tail, gold, floatArrayOf(11f, -64f, -1f), floatArrayOf(3f, -52f, 10f), 3.4f)
                }
            }
            5 -> {
                // Robe blanche : corsage, jupe en cloche, ourlet de dentelle et ceinture rose à nœud.
                val dress = paint(0xFFFDFBF7.toInt(), .55f)
                val lace = paint(0xFFF1E9DC.toInt(), .6f)
                val sash = paint(0xFFFFA8C5.toInt(), .5f)
                ball(Joint.Root, dress, 0f, 26f, .5f, 30.5f, 19f, 26f)
                ball(Joint.Root, dress, 0f, 37f, 0f, 36f, 11.5f, 32f)
                hoop(Joint.Root, lace, 46.5f, 34.5f, 30.5f, 40, 2.3f, dress)
                hoop(Joint.Root, sash, 20f, 29.5f, 25.5f, 26, 2.6f)
                for (s in listOf(-1f, 1f)) {
                    ball(Joint.Root, sash, 6f * s, 19.5f, 26.5f, 5.5f, 3.6f, 2.4f, az = -20f * s)
                    // Manches bouffantes : la patte dépasse dessous.
                    ball(if (s < 0) Joint.ArmL else Joint.ArmR, dress, 24f * s, 21f, 10f, 10f, 7.5f, 9.5f)
                }
                ball(Joint.Root, gold, 0f, 19.5f, 28.5f, 2.3f, 2.3f, 2f)
                // Couronne de fleurs tout autour de la tête.
                val petals = listOf(paint(WHITE, .5f), paint(0xFFFFA8C5.toInt(), .5f), paint(0xFFFFE08A.toInt(), .5f))
                for (i in 0 until 12) {
                    val a = 2 * PI * i / 12
                    val x = 31f * cos(a).toFloat(); val z = 27f * sin(a).toFloat(); val y = -28f - 3f * sin(a).toFloat()
                    val p = petals[i % 3]
                    for (j in 0 until 5) {
                        val b = 2 * PI * j / 5
                        ball(Joint.Crest, p, x + 3.6f * cos(b).toFloat(), y + 3.6f * sin(b).toFloat(), z, 3.2f, 3.2f, 2.6f)
                    }
                    ball(Joint.Crest, gold, x, y, z + 1.5f, 2.2f, 2.2f, 2f)
                }
                for (i in 0 until 12) {
                    val a = 2 * PI * (i + .5) / 12
                    ball(Joint.Crest, paint(0xFF7BC67E.toInt(), .6f), 30f * cos(a).toFloat(), -27f, 26f * sin(a).toFloat(), 3.4f, 1.6f, 2f)
                }
            }
            6 -> {
                // Balance dorée en cimier : elle oscille doucement (voir animate).
                drop(Joint.Crest, gold, floatArrayOf(0f, -36f, 2f), floatArrayOf(0f, -60f, 2f), 2.3f)
                ball(Joint.Crest, gold, 0f, -62f, 2f, 3.8f, 3.8f, 3.8f)
                block(Joint.Crest, gold, 0f, -56f, 2f, 18f, 1.4f, 1.4f)
                for (s in listOf(-1f, 1f)) {
                    drop(Joint.Crest, gold, floatArrayOf(16f * s, -56f, 2f), floatArrayOf(16f * s, -47f, 2f), .9f)
                    ball(Joint.Crest, gold, 16f * s, -46f, 2f, 8f, 2.2f, 8f)
                }
            }
            8 -> {
                // Archer : arc et flèche dans la patte gauche, bandoulière du carquois sur le ventre.
                val wood = paint(0xFF9A6A43.toInt(), .45f)
                val bow = paint(0xFF6E4326.toInt(), .4f)
                for (i in 0 until 21) {
                    val a = Math.toRadians(90.0 + 180.0 * i / 20)
                    ball(Joint.ArmL, bow, -30f + 10f * cos(a).toFloat(), 20f + 27f * sin(a).toFloat(), 16f, 3.3f, 3.3f, 3.3f)
                }
                drop(Joint.ArmL, white, floatArrayOf(-30f, -7f, 16f), floatArrayOf(-30f, 47f, 16f), .55f)
                drop(Joint.ArmL, paint(0xFFE9E4DA.toInt(), .5f), floatArrayOf(-22f, 20f, 18f), floatArrayOf(-56f, 20f, 18f), 1.2f)
                drop(Joint.ArmL, gold, floatArrayOf(-54f, 20f, 18f), floatArrayOf(-62f, 20f, 18f), 3.2f)
                for (s in listOf(-1f, 1f)) drop(Joint.ArmL, paint(0xFFE5484D.toInt(), .5f),
                    floatArrayOf(-22f, 20f, 18f), floatArrayOf(-17f, 20f + 4.5f * s, 18f), 2f)
                for (i in 0..9) onBelly(Joint.Root, wood, 19f - i * 4.2f, 5f + i * 4.4f, 2.6f)
                // Carquois dans le dos, plumes qui dépassent derrière l'épaule.
                drop(Joint.Root, wood, floatArrayOf(-10f, 36f, -22f), floatArrayOf(14f, -4f, -24f), 7f)
                for (i in 0..2) ball(Joint.Root, paint(0xFFE5484D.toInt(), .5f), 16f + i * 4f, -10f - i * 3f, -24f, 3f, 6f, 1.6f, az = -30f)
            }
            9 -> {
                // Chèvre des mers : grandes cornes annelées rabattues vers l'arrière, barbiche,
                // et corps qui finit en queue de poisson bleue dressée derrière l'épaule.
                val horn = paint(0xFF5E4D42.toInt(), .38f)
                val ridge = paint(0xFF8A7666.toInt(), .42f)
                for (s in listOf(-1f, 1f)) for (i in 0..13) {
                    val t = i / 13f
                    val r = 6.8f - 3.6f * t
                    ball(Joint.Head, if (i % 2 == 0) horn else ridge, s * cubic(t, 13f, 19f, 27f, 33f),
                        cubic(t, -30f, -56f, -70f, -60f), cubic(t, 6f, 2f, -10f, -24f), r, r * .8f, r)
                }
                drop(Joint.Head, paint(WHITE, .9f), floatArrayOf(0f, 18f, 26f), floatArrayOf(0f, 40f, 25f), 6.5f)
                val sea = paint(0xFF3AA6C9.toInt(), .32f)
                fishTail(sea, paint(0xFF1F7FA8.toInt(), .3f), sea)
            }
            10 -> {
                // Amphore tenue dans la patte gauche, d'où s'écoule un filet d'eau animé.
                val urn = paint(0xFF3D7BE0.toInt(), .3f)
                ball(Joint.ArmL, urn, -32f, 14f, 18f, 9.5f, 10.5f, 8.5f, az = 30f)
                drop(Joint.ArmL, urn, floatArrayOf(-34f, 8f, 18f), floatArrayOf(-43f, 0f, 19f), 4.2f)
                ball(Joint.ArmL, gold, -32f, 13f, 18f, 10f, 1.8f, 9f, az = 30f)
                ball(Joint.ArmL, gold, -43.5f, -.5f, 19f, 4.6f, 1.6f, 4.6f, az = 30f)
                val water = paint(0xFF6FC3FF.toInt(), .1f, true)
                for (i in 0 until 9) {
                    val y = 2f + i * 6f
                    ball(Joint.Stream, water, -46f - 2.2f * sin(i * .9f), y, 20f, 3f - i * .15f, 3.6f, 3f - i * .15f)
                }
            }
            11 -> {
                // Poisson : nageoire dorsale, queue en éventail et bulles.
                val fin = paint(0xFF8C7CFF.toInt(), .25f)
                for (i in -1..1) ball(Joint.Crest, fin, i * 6f, -41f, 4f, 2.6f, 10f - abs(i) * 2f, 7f, az = i * 28f)
                fishTail(fur, fin)
                // Ouïes sur les joues.
                role = Role.Tint
                for (s in listOf(-1f, 1f)) for (i in 0..2) drop(Joint.Head, paint(mix(c, INK, .35f), .6f),
                    floatArrayOf((27f + i * 3.5f) * s, -2f, 19f - i * 3f), floatArrayOf((28f + i * 3.5f) * s, 9f, 18f - i * 3f), 1f)
                role = Role.Rigid
                // Les deux poissons du signe tournent autour d'elle en sens opposé l'un de l'autre.
                for ((side, color) in listOf(1f to 0xFF8C7CFF.toInt(), -1f to 0xFFFF8FB1.toInt())) {
                    val p = paint(color, .25f)
                    val x = 46f * side
                    val nose = -side // sens de nage, tangent au cercle
                    ball(Joint.Fishes, p, x, 0f, 0f, 3.6f, 4.8f, 8.5f)
                    for (u in listOf(-1f, 1f)) ball(Joint.Fishes, p, x, 2.8f * u, -nose * 10f, 1.4f, 4.2f, 3.2f, ax = 35f * u * nose)
                    ball(Joint.Fishes, eye, x + 2.6f * side, -1.2f, nose * 5f, 1.1f, 1.1f, 1.1f)
                    ball(Joint.Fishes, white, x + 2.9f * side, -1.6f, nose * 5.4f, .4f, .4f, .4f)
                }
                val bubble = paint(0xFFE9FBFF.toInt(), .05f, true)
                for ((i, r) in listOf(4.5f, 3.2f, 2.2f).withIndex()) {
                    ball(Joint.Bubbles, bubble, -38f + i * 5f, -28f - i * 11f, 14f, r, r, r)
                    ball(Joint.Bubbles, white, -39f + i * 5f, -29.5f - i * 11f, 14f + r * .8f, r * .3f, r * .3f, r * .2f)
                }
            }
        }
        role = Role.Skin
    }

    /**
     * Queue de poisson qui part du bas du dos et se dresse à droite jusqu'à hauteur de tête,
     * terminée par une nageoire en V (Capricorne, Poissons). [scales] ajoute des écailles brillantes.
     */
    private fun fishTail(fur: Int, fin: Int, scales: Int? = null) {
        role = Role.Skin
        for (i in 0..9) {
            val t = i / 9f
            val x = cubic(t, 14f, 50f, 62f, 52f)
            val y = cubic(t, 36f, 46f, 14f, -12f)
            val r = 8f - 3.5f * t
            ball(Joint.Tail, fur, x, y, -8f - 4f * t, r, r, r)
            if (scales != null && i in 2..8) {
                role = Role.Rigid
                ball(Joint.Tail, paint(mix(paints[scales].argb, WHITE, .35f), .2f), x - 2f, y, -8f - 4f * t + r * .75f, r * .45f, r * .3f, r * .25f)
                role = Role.Skin
            }
        }
        role = Role.Rigid
        // Nageoire en éventail, bien visible de face, de profil et en vol.
        for (s in listOf(-1f, 1f)) ball(Joint.Tail, fin, 52f + 9f * s, -26f, -12f, 6.5f, 14f, 3f, az = -32f * s)
        ball(Joint.Tail, fin, 52f, -14f, -12f, 5f, 5f, 4f)
    }

    /**
     * Props of the mascot interactions, all rigid and hidden by default. Held objects go to the
     * first twin only; hats, scarf and glasses are worn by every twin.
     */
    private fun accessories(holder: Boolean, eye: Int, cream: Int, gold: Int) {
        role = Role.Rigid
        val white = paint(WHITE, .5f)
        val red = paint(0xFFE5484D.toInt(), .62f)
        val violet = paint(0xFF7C6CF2.toInt(), .45f)
        val mint = paint(0xFF4FD1C5.toInt(), .45f)
        val grey = paint(0xFF5A5870.toInt(), .4f)
        // Bonnet d'hiver à pompon.
        ball(Joint.Beanie, paint(0xFF5B8DEF.toInt(), .8f), 0f, -27f, 0f, 31f, 15f, 29f)
        hoop(Joint.Beanie, cream, -22f, 31f, 28f, 18, 4.5f)
        ball(Joint.Beanie, cream, 0f, -45f, 0f, 8f, 8f, 8f)
        // Bonnet de Noël, pointe tombante.
        drop(Joint.Santa, red, floatArrayOf(0f, -28f, 0f), floatArrayOf(12f, -58f, -6f), 23f)
        hoop(Joint.Santa, white, -23f, 31f, 28f, 18, 5f)
        ball(Joint.Santa, white, 13f, -60f, -6f, 6f, 6f, 6f)
        // Chapeau pointu du Nouvel An.
        drop(Joint.Party, violet, floatArrayOf(0f, -33f, 0f), floatArrayOf(5f, -62f, 0f), 13f)
        hoop(Joint.Party, gold, -33f, 13f, 13f, 10, 2.4f)
        ball(Joint.Party, gold, 5f, -63f, 0f, 4.5f, 4.5f, 4.5f)
        // Chapeau de sorcière pour Halloween.
        ball(Joint.Witch, paint(0xFF3B2A5A.toInt(), .7f), 0f, -33f, 0f, 36f, 2.5f, 33f)
        drop(Joint.Witch, paint(0xFF3B2A5A.toInt(), .7f), floatArrayOf(0f, -34f, 0f), floatArrayOf(9f, -64f, -5f), 16f)
        hoop(Joint.Witch, paint(0xFFFF9F43.toInt(), .5f), -37f, 15f, 15f, 12, 2.2f)
        // Écharpe rayée et son pan.
        hoop(Joint.Scarf, red, 12f, 29f, 25f, 22, 5f, white)
        drop(Joint.Scarf, red, floatArrayOf(12f, 13f, 24f), floatArrayOf(15f, 33f, 27f), 5f)
        // Lunettes de soleil.
        for (s in listOf(-1f, 1f)) ball(Joint.Shades, eye, 15f * s, 0f, 28f, 10f, 10f, 2.5f, ay = 18f * s)
        block(Joint.Shades, eye, 0f, 0f, 29.5f, 6f, 1.3f, 1f)
        // Skis sous les pattes.
        for (s in listOf(-1f, 1f)) {
            block(Joint.Skis, mint, 12f * s, 48f, 6f, 5f, 1.3f, 27f)
            ball(Joint.Skis, mint, 12f * s, 46f, 32f, 5f, 2.6f, 3f)
        }
        if (!holder) return
        // Carnet tenu contre le ventre, crayon dans la main droite.
        block(Joint.Book, violet, -6f, 33f, 31f, 14f, 10f, 1.5f)
        block(Joint.Book, cream, -6f, 32.4f, 32.8f, 12.5f, 8.6f, .6f)
        for (i in 0..2) block(Joint.Book, paint(0xFFB9B2D6.toInt(), .6f), -7f, 28f + i * 3.6f, 33.5f, 8.5f, .45f, .3f)
        drop(Joint.Pencil, paint(0xFFFFC94D.toInt(), .5f), floatArrayOf(11f, 22f, 36f), floatArrayOf(4f, 31f, 35f), 2.1f)
        ball(Joint.Pencil, paint(0xFFFF8FA3.toInt(), .6f), 11.4f, 21.4f, 36f, 2.3f, 2.3f, 2.3f)
        // Parapluie tenu sur le côté, toile bien au-dessus des oreilles et des cornes.
        drop(Joint.Umbrella, grey, floatArrayOf(22f, 30f, 16f), floatArrayOf(17f, -52f, 4f), 1.5f)
        ball(Joint.Umbrella, grey, 23f, 31f, 16f, 2.4f, 2.4f, 2.4f)
        val canopy = paint(0xFFFF6B8B.toInt(), .45f)
        ball(Joint.Umbrella, canopy, 14f, -54f, 2f, 40f, 11f, 37f)
        for (i in 0 until 14) {
            val a = 2 * PI * i / 14
            ball(Joint.Umbrella, if (i % 2 == 0) canopy else white, 14f + 39f * cos(a).toFloat(), -49f,
                2f + 36f * sin(a).toFloat(), 4.5f, 2.8f, 4.5f)
        }
        ball(Joint.Umbrella, grey, 14f, -66f, 2f, 2.4f, 2.8f, 2.4f)
        // Petit ventilateur à main : poignée fixe, hélice qui tourne.
        drop(Joint.Fan, grey, floatArrayOf(26f, 30f, 22f), floatArrayOf(30f, 12f, 27f), 1.8f)
        arc(Joint.Fan, mint, 30f, 6f, 11f, 11f, 0f, 337.5f, 16, 1f, 28f)
        for (i in 0 until 4) {
            val a = 2 * PI * i / 4 + PI / 4
            ball(Joint.Blades, white, 30f + 5.5f * cos(a).toFloat(), 6f + 5.5f * sin(a).toFloat(), 28.5f, 5.5f, 2.4f, .8f,
                az = Math.toDegrees(-a).toFloat())
        }
        ball(Joint.Blades, grey, 30f, 6f, 29.5f, 2.4f, 2.4f, 1.4f)
        // Avion en papier.
        drop(Joint.Plane, white, floatArrayOf(16f, 18f, 24f), floatArrayOf(36f, 12f, 24f), 6f)
        drop(Joint.Plane, paint(0xFFE7E3FF.toInt(), .5f), floatArrayOf(18f, 20f, 25f), floatArrayOf(36f, 12f, 25f), 2.6f)
        role = Role.Skin
    }

    /** The fused body of each twin (one for most signs), built on first use off the main thread. */
    val skins: List<Skin> by lazy {
        (0 until twins).map { k ->
            fun prims(r: Role) = parts.filter { it.twin == k && it.role == r }.map { Sculpt.Prim(it, paints[it.paint].argb) }
            Sculpt.build(prims(Role.Skin), prims(Role.Tint), Joint.entries.size)
        }
    }

    /** Joint matrices of twin [k] after [animate], one 4×4 column-major matrix per [Joint]. */
    fun bones(k: Int, out: FloatArray) {
        val g = joints[k]
        for (j in g.indices) g[j].copyInto(out, j * 16)
    }

    // --- Builders. Inputs use Familiar coordinates (y down); y is flipped here. ---

    private fun paint(argb: Int, rough: Float, glow: Boolean = false): Int {
        val p = Paint(argb, rough, glow)
        val i = paints.indexOf(p)
        return if (i >= 0) i else { paints += p; paints.size - 1 }
    }

    private fun ball(j: Joint, p: Int, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float,
        ax: Float = 0f, ay: Float = 0f, az: Float = 0f) {
        val m = M.mul(M.translate(x, -y, z), M.mul(M.rotY(ay), M.mul(M.rotX(ax), M.mul(M.rotZ(az), M.scale(rx, ry, rz)))))
        parts += Part(j, twin, Shape.Ball, p, m, role)
    }

    /** Rounded cone from [base] to [tip], both in Familiar coordinates. */
    private fun drop(j: Joint, p: Int, base: FloatArray, tip: FloatArray, r: Float) {
        val d = floatArrayOf(tip[0] - base[0], -(tip[1] - base[1]), tip[2] - base[2])
        val len = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2])
        val m = M.mul(M.translate(base[0], -base[1], base[2]), M.mul(M.alignY(d), M.scale(r, len, r)))
        parts += Part(j, twin, Shape.Drop, p, m, role)
    }

    /** Beads along an elliptical arc, angles in degrees as in Compose drawArc. */
    private fun arc(j: Joint, p: Int, cx: Float, cy: Float, rx: Float, ry: Float, start: Float, sweep: Float,
        count: Int, r: Float, z: Float) {
        for (i in 0 until count) {
            val a = Math.toRadians((start + sweep * i / (count - 1)).toDouble())
            ball(j, p, cx + rx * cos(a).toFloat(), cy + ry * sin(a).toFloat(), z, r, r, r)
        }
    }

    private fun ring(j: Joint, p: Int, x: Float, y: Float, z: Float, radius: Float, tilt: Float) {
        parts += Part(j, twin, Shape.Ring, p, M.mul(M.translate(x, -y, z), M.mul(M.rotX(tilt), M.scale(radius, radius, radius))))
    }

    private fun block(j: Joint, p: Int, x: Float, y: Float, z: Float, hx: Float, hy: Float, hz: Float) {
        parts += Part(j, twin, Shape.Block, p, M.mul(M.translate(x, -y, z), M.scale(hx, hy, hz)))
    }

    // --- Animation ---

    private val joints = Array(twins + 1) { Array(Joint.entries.size) { M.identity() } }

    /**
     * Fills [out] with one model matrix per part for the given Familiar cycle time, mood and
     * reaction progress. Matrices are relative to the asset root, in the same units as Familiar.
     */
    fun animate(seconds: Float, mood: String, progress: Float, item: String, out: Array<FloatArray>,
        props: Set<String> = emptySet(), gaze: Float = Float.NaN, pitch: Float = 0f) {
        // pitch : regard vertical imposé, de -1 (en haut) à 1 (en bas).
        val up = if (gaze.isNaN()) 0f else pitch.coerceIn(-1f, 1f)
        val pose = poseAt(seconds, mood, progress).let { if (gaze.isNaN()) it else it.copy(gaze = gaze) }
        val write = mood == "write"
        val tickle = mood == "tickle" || mood == "giggle"
        // Crayon : petites boucles de gauche à droite, puis ligne suivante.
        val scribbleX = 4f * sin(seconds * 16f)
        val scribbleY = 3.6f * ((seconds * .8f) % 3f).toInt()
        val umbrella = Props.UMBRELLA in props
        val fan = Props.FAN in props && !umbrella
        val throwing = mood == "plane" && progress < 1f
        val t = seconds / 4f
        val breath = sin(t * 2f * PI).toFloat()
        val joy = mood in listOf("love", "haha", "match", "wow", "like", "care", "level", "tickle", "giggle", "purr")
        val hug = mood == "love" || mood == "match"
        val jump = pose.lift
        val closed = mood == "sleep" || pose.blink || pose.yawn > .55f || pose.tuck > .5f || mood == "haha" ||
            tickle || mood == "purr"
        val squash = .15f * pose.crouch - .075f * pose.stretch
        val hidden = M.scale(1e-4f, 1e-4f, 1e-4f)

        for (k in 0..twins) {
            val g = joints[k]
            val base = when {
                k == twins -> M.identity()                      // parts shared by twins
                twins == 2 -> M.mul(M.translate(if (k == 0) -26f else 26f, 0f, 0f), M.scale(.68f, .68f, .68f))
                else -> M.identity()
            }
            val shrink = (34f - jump) / 34f
            g[Joint.Shadow.ordinal] = M.about(0f, -48f, 0f, M.scale(shrink, 1f, shrink))
            val root = M.mul(base, M.mul(M.translate(5 * pose.gaze, -breath * 1.6f + jump, 0f),
                M.about(0f, -46f, 0f, M.scale(1 + squash * .3f, 1 - squash, 1 + squash * .3f))))
            g[Joint.Root.ordinal] = if (egg) M.mul(root, M.about(0f, -32f, 0f,
                M.rotZ(-(5f * breath + pose.tilt + pose.wag * .45f)))) else root
            val head = M.mul(root, M.mul(M.translate(3 * pose.gaze, -(pose.crouch * 9 - pose.stretch * 5), 0f),
                M.mul(M.rotZ(-(pose.tilt + breath * 3f)), M.mul(M.rotY(pose.gaze * 16f), M.rotX(up * 16f)))))
            g[Joint.Head.ordinal] = head
            for (s in listOf(-1f, 1f)) {
                val a = s * (pose.ear * (if (s > 0) 1f else -.4f) + pose.crouch * 14f - pose.stretch * 12f)
                val flap = if (sign == 11) 18f * breath * s else 0f
                g[(if (s < 0) Joint.EarL else Joint.EarR).ordinal] =
                    M.mul(head, M.about(26f * s, 26f, 0f, M.rotZ(-(a + flap) * .8f)))
                val wing = breath * 12f + pose.wag
                g[(if (s < 0) Joint.WingL else Joint.WingR).ordinal] =
                    M.mul(root, M.about(24f * s, -22f, -12f, M.mul(M.rotY(s * wing * .9f), M.rotZ(-s * wing * .35f))))

                val foot = s * pose.step
                g[(if (s < 0) Joint.FootL else Joint.FootR).ordinal] =
                    M.mul(root, M.translate(foot * 6f, 10f * max(foot, 0f), 0f))

                val wave = if (s > 0) pose.wave else 0f
                val reach = max(pose.stretch, wave)
                val px = when {
                    write && s > 0 -> 12f + scribbleX
                    write -> -18f
                    (umbrella || fan) && s > 0 -> if (umbrella) 22f else 26f
                    else -> s * ((if (hug) 14f else 24f) - 10 * pose.tuck + reach * 15 + wave * pose.wag * .24f)
                }
                val py = when {
                    hug -> 30f
                    write && s > 0 -> 24f + scribbleY
                    write -> 33f
                    tickle -> 20f - jump + 7f * sin(seconds * 22f + s)
                    throwing && s > 0 -> 27f - 40f * sin(PI.toFloat() * min(progress / .45f, 1f))
                    umbrella && s > 0 -> 29f
                    fan && s > 0 -> 29f
                    mood == "drag" -> 36f
                    mood == "haha" -> 22f - jump
                    item == "wave" -> 8f + pose.wag * .4f
                    else -> 27f - 34 * reach - 21 * pose.tuck + s * pose.step * 10
                }
                val pz = when {
                    write -> if (s > 0) 32f else 28f
                    (umbrella || fan) && s > 0 -> if (umbrella) 16f else 22f
                    else -> 10f + reach * 6f + (if (hug) 16f else 0f)
                }
                g[(if (s < 0) Joint.ArmL else Joint.ArmR).ordinal] =
                    M.mul(root, M.translate(px - 24f * s, -(py - 27f), pz - 10f))
                val sx = 19f * s; val sy = -26f; val sz = 6f
                val d = floatArrayOf(px - sx, -py - sy, pz - sz)
                val len = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]).coerceAtLeast(1f)
                g[(if (s < 0) Joint.LimbL else Joint.LimbR).ordinal] = M.mul(root,
                    M.mul(M.translate(sx + d[0] / 2, sy + d[1] / 2, sz + d[2] / 2), M.mul(M.alignY(d), M.scale(1f, len / 2, 1f))))

                val eyeScale = when { closed -> .14f; mood == "wow" -> 1.25f; else -> 1f }
                g[(if (s < 0) Joint.EyeL else Joint.EyeR).ordinal] = M.mul(head,
                    M.mul(M.translate(4f * pose.gaze, -3f * up, 0f), M.about(15f * s, 0f, 26f, M.scale(1f, eyeScale, 1f))))
            }
            g[Joint.Shine.ordinal] = if (closed) hidden else M.mul(head, M.translate(4f * pose.gaze, -3f * up, 0f))
            g[Joint.Tail.ordinal] = M.mul(root, M.about(16f, -32f, -8f, M.mul(M.rotY(pose.wag * .7f), M.rotZ(-pose.wag * .45f))))
            val open = pose.yawn > .05f || mood == "wow" || mood == "pant" || mood == "hot"
            g[Joint.Joy.ordinal] = if (joy && !open) M.mul(head, M.about(0f, -14f, 28f, M.scale(1f, 1f + abs(pose.wag) * .006f, 1f))) else hidden
            g[Joint.Mouth.ordinal] = when {
                open -> M.mul(head, M.about(0f, -12.5f, 29f, M.scale(.9f, if (mood == "wow") 3.4f else 1f + 3.5f * pose.yawn, 1f)))
                joy -> hidden
                else -> head
            }
            g[Joint.Heart.ordinal] = if (hug && egg) g[Joint.Root.ordinal] else if (hug) M.mul(root, M.about(0f, -30f, 33f, M.scale(1f + abs(pose.wag) * .008f, 1f, 1f))) else hidden
            g[Joint.Mail.ordinal] = if (mood == "mail") M.mul(root, M.translate(0f, -breath * 4f, 0f)) else hidden
            g[Joint.Snooze.ordinal] = if (mood == "sleep") M.mul(head, M.translate(0f, (seconds * 4f) % 10f, 0f)) else hidden
            g[Joint.Halo.ordinal] = M.mul(M.translate(0f, 4f, 0f), M.rotY(t * 90f))
            fun show(on: Boolean, m: FloatArray) = if (on) m else hidden
            g[Joint.Book.ordinal] = show(write, root)
            g[Joint.Pencil.ordinal] = show(write, M.mul(root, M.translate(scribbleX, -scribbleY, 0f)))
            g[Joint.Umbrella.ordinal] = show(umbrella, root)
            g[Joint.Fan.ordinal] = show(fan, root)
            g[Joint.Blades.ordinal] = show(fan, M.mul(root, M.about(30f, -6f, 28.5f, M.rotZ(seconds * 900f))))
            val hat = when {
                Props.SANTA in props -> Joint.Santa
                Props.PARTY in props -> Joint.Party
                Props.WITCH in props -> Joint.Witch
                Props.BEANIE in props -> Joint.Beanie
                else -> null
            }
            for (j in listOf(Joint.Santa, Joint.Party, Joint.Witch, Joint.Beanie)) g[j.ordinal] = show(j == hat, head)
            // Fréquences multiples du cycle de 24 s : aucune saute quand il reboucle.
            val w = seconds * (2 * PI / 24).toFloat()
            // Cimier du signe, caché sous un chapeau ; la balance oscille comme un fléau.
            g[Joint.Crest.ordinal] = show(hat == null, if (sign == 6) M.mul(head, M.about(0f, 56f, 2f,
                M.rotZ(7f * sin(w * 6f)))) else head)
            g[Joint.Stream.ordinal] = M.mul(g[Joint.ArmL.ordinal], M.translate(0f, -((seconds * 30f) % 6f), 0f))
            g[Joint.Fishes.ordinal] = M.mul(root, M.mul(M.translate(0f, -24f + 4f * sin(w * 8f), 0f),
                M.mul(M.rotY(seconds * 45f), M.rotZ(6f * sin(w * 12f)))))
            g[Joint.Bubbles.ordinal] = M.mul(head, M.translate(1.5f * sin(w * 9f), 3f * sin(w * 5f), 0f))
            g[Joint.Scarf.ordinal] = show(Props.SCARF in props, root)
            g[Joint.Shades.ordinal] = show(Props.SHADES in props && !closed, head)
            g[Joint.Skis.ordinal] = show(mood == "ski", root)
            // L'avion part de la main, file vers le haut à droite et rapetisse.
            val flight = ((progress - .4f) / .6f).coerceIn(0f, 1f)
            g[Joint.Plane.ordinal] = show(throwing && progress > .2f, if (flight <= 0f) root else M.mul(root,
                M.about(26f, -15f, 24f, M.mul(M.translate(90f * flight, 70f * flight, 30f * flight),
                    M.mul(M.rotZ(20f * flight), M.scale(1f - .6f * flight, 1f - .6f * flight, 1f - .6f * flight))))))
        }
        for (i in parts.indices) {
            val part = parts[i]
            val g = joints[if (part.twin < 0) twins else part.twin]
            M.mul(g[part.joint.ordinal], part.local, out[i])
        }
    }

    companion object {
        const val INK = 0xFF292043.toInt()
        const val LIGHT = 0xFFFFF6DD.toInt()
        const val GOLD = 0xFFFFD86B.toInt()
        const val WHITE = -1

        /** Drawing units to scene units, with the creature centred vertically. */
        val fit: FloatArray = M.mul(M.scale(1f / 56f, 1f / 56f, 1f / 56f), M.translate(0f, -4f, 0f))

        fun mix(a: Int, b: Int, f: Float): Int {
            fun ch(s: Int) = (((a shr s) and 255) * (1 - f) + ((b shr s) and 255) * f).roundToInt() shl s
            return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
        }

        private fun cubic(t: Float, a: Float, b: Float, c: Float, d: Float): Float {
            val u = 1 - t
            return u * u * u * a + 3 * u * u * t * b + 3 * u * t * t * c + t * t * t * d
        }
    }
}
