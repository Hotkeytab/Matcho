package com.example.mymatchapp.ui.astral

import kotlin.math.*

// Coordonnées du dessin (132 unités). Les courbes reviennent au repos aux deux extrémités.
internal data class Pose(
    val gaze: Float, val tilt: Float, val lift: Float, val crouch: Float,
    val wave: Float, val tuck: Float, val stretch: Float, val wag: Float,
    val step: Float, val blink: Boolean, val yawn: Float, val ear: Float,
)

/** Durée d'une humeur jouée une fois (secondes) : les danses et les petites scènes durent plus qu'une réaction. */
internal fun moodSeconds(mood: String): Float = when (mood) {
    "dance", "boogie" -> 4.2f
    "boss", "dream" -> 3.4f
    "hello" -> 2.2f
    else -> 1.65f
}

internal fun poseAt(seconds: Float, mood: String, progress: Float): Pose {
    fun wave(turns: Float) = sin(turns * 2f * PI).toFloat()
    fun beat(time: Float, start: Float, end: Float): Float {
        val x = ((time-start)/(end-start)).coerceIn(0f,1f)
        return .5f - .5f*cos(x*2f*PI).toFloat()
    }
    val t = seconds % 24f
    val p = progress.coerceIn(0f,1f)
    val idle = if (mood.isEmpty()) 1f else 0f
    // Pensif : la pose se tient tant que l'humeur dure (tête penchée, regard de côté, queue lente).
    val think = if (mood=="think") .5f - .5f*cos(PI.toFloat()*p) else 0f
    // Humeurs tenues tant qu'elles durent : écrire, chatouilles, ronron, frissons, ski, chaleur.
    val write = if (mood=="write") 1f else 0f
    val tickle = when (mood) { "tickle" -> 1f; "giggle" -> 1.7f; else -> 0f }
    val purr = if (mood=="purr") 1f else 0f
    val shiver = if (mood=="shiver") 1f else 0f
    val ski = if (mood=="ski") 1f else 0f
    val hot = if (mood=="hot") 1f else 0f
    val pant = if (mood=="pant") beat(p,0f,1f) else 0f
    // Tournis (changements d'onglet très rapides) : elle vacille et son regard tourne.
    val dizzy = if (mood=="dizzy") beat(p,0f,1f) else 0f
    // Danses : chaloupée (balancement, pas chassés) et boogie (sautillements, bras en l'air).
    val dance = if (mood=="dance") beat(p,0f,1f) else 0f
    val boogie = if (mood=="boogie") beat(p,0f,1f) else 0f
    // Parrain (lunettes noires) : menton levé, lent hochement ; rêverie : regard au loin, balancement doux.
    val boss = if (mood=="boss") beat(p,0f,1f) else 0f
    val dream = if (mood=="dream") beat(p,0f,1f) else 0f
    val hello = if (mood=="hello") beat(p,0f,1f) else 0f
    val look = (beat(t,1f,4f)-beat(t,4f,7f)+beat(t,15f,18f))*idle
    val greet = beat(t,7f,10f)*idle + when (mood) {
        "wake","like","mail","level" -> beat(p,.26f,1f)
        "hello" -> 1.3f*hello
        "dance" -> .7f*dance*(.5f+.5f*wave(4*p))
        "boogie" -> 1.1f*boogie
        else -> 0f
    }
    val stretch = beat(t,11f,14f)*idle + if (mood=="wake") beat(p,0f,.52f) else 0f
    val yawn = beat(t,19f,22f)*idle
    val direction = when (mood) { "left" -> -1f; "right" -> 1f; else -> 0f }
    val run = direction * beat(p,0f,.56f)
    val hide = if (mood=="hide") beat(p,0f,.85f) else 0f
    val sleepy = if (mood=="sleep") 1f else 0f
    val bounce = when (mood) {
        "love","match","wow","care","level","like","mail" -> beat(p,.09f,.43f)+.46f*beat(p,.47f,.71f)
        "sneeze" -> .8f*beat(p,.47f,.65f)
        "land" -> .45f*beat(p,.08f,.3f)
        "haha" -> abs(wave(3*p))*beat(p,0f,1f)
        "drag" -> .4f
        "tickle","giggle" -> abs(sin(t*(9f+6f*tickle)))*.5f*tickle
        "ski" -> .15f*abs(sin(t*3f))
        "plane" -> .3f*beat(p,.3f,.6f)
        "dance" -> .55f*dance*abs(wave(4*p))
        "boogie" -> .9f*boogie*abs(wave(6*p))
        "hello" -> .35f*beat(p,0f,.3f)
        "dream" -> .15f*dream*abs(wave(p))
        else -> 0f
    }
    val squash = when (mood) {
        "sneeze" -> beat(p,.19f,.5f) + .75f*beat(p,.65f,.85f)
        "land" -> beat(p,0f,.13f)
        "love","match","wow","care","level","like","mail" -> beat(p,0f,.13f)+beat(p,.38f,.51f)
        "sad" -> beat(p,0f,1f)
        else -> 0f
    }
    val step = run*wave(6*p) + dance*wave(4*p) + .5f*boogie*wave(6*p)
    val tilt = when (mood) {
        "sneeze" -> -14f*beat(p,.2f,.47f)+22f*beat(p,.48f,.78f)
        "sad" -> 16f*beat(p,0f,1f)
        "drag" -> 15f*wave(t*.8f)
        "angry" -> 9f*wave(4*p)*beat(p,0f,1f)
        "care" -> 18f*wave(p)
        "think" -> -13f*think
        "write" -> 5f + 3f*sin(t*.7f)
        "tickle","giggle" -> 13f*tickle*sin(t*(11f+8f*tickle))
        "purr" -> 9f*sin(t*.9f)
        "shiver" -> 3.5f*sin(t*45f)
        "ski" -> -11f + 4f*sin(t*3f)
        "hot" -> 6f*sin(t*.8f)
        "pant" -> 8f*pant
        "dizzy" -> 12f*dizzy*sin(t*6.5f)
        "dance" -> 14f*dance*wave(2*p)
        "boogie" -> 8f*boogie*wave(3*p)
        "boss" -> boss*(-6f + 4f*wave(2*p))
        "dream" -> dream*(-10f + 5f*wave(p))
        "hello" -> 8f*hello*wave(2*p)
        else -> look*16 + greet*10 + run*12 - sleepy*10
    }
    val greetAll = greet + (if (mood=="plane") beat(p,0f,.5f) else 0f)
    val slow = sleepy>0 || think>0 || purr>0 || write>0 || boss>0 || dream>0
    val fast = tickle>0 || hot>0 || dance>0 || boogie>0
    return Pose(look+run-.7f*think-.25f*write+.5f*ski+.8f*dizzy*sin(t*5f)+.6f*dance*wave(2*p)-.8f*dream,tilt,
        9f*bounce+4f*abs(step),
        squash+hide+sleepy+.25f*think+.3f*write+.35f*purr+.4f*shiver+.45f*ski+.45f*pant+.2f*dizzy
            +.25f*boogie*abs(wave(3*p))+.1f*boss+.1f*dream,
        greetAll,hide+.5f*shiver,stretch, wave(t*(if (slow) .25f else if (fast) 3f else 1.25f))*(14+greet*20+bounce*24+12*tickle),
        step, t%4f<.13f || t in 8.29f..8.42f, yawn+.3f*hot,
        22f*(beat(t,2f,2.4f)+beat(t,2.48f,2.9f)+beat(t,16f,16.55f)))
}
