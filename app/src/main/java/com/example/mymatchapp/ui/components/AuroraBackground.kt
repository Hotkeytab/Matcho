package com.example.mymatchapp.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.tooling.preview.Preview
import com.example.mymatchapp.ui.theme.MatchoApricot
import com.example.mymatchapp.ui.theme.MatchoRaspberry
import com.example.mymatchapp.ui.theme.MatchoPeach
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fond « aurore » animé : trois halos de couleur de marque qui dérivent lentement.
 * Android 13+ : shader AGSL calculé par le GPU (fondu continu, grain anti-banding).
 * Avant : repli sur des dégradés radiaux Canvas, visuellement proche.
 *
 * [intensity] permet d'atténuer le fond derrière du contenu dense (0..1).
 */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, intensity: Float = 1f) {
    val base = MaterialTheme.colorScheme.background
    val dark = base.luminance() < 0.5f
    // Clair : halo discret, le fond reste crème comme la maquette validée.
    val strength = intensity * if (dark) 0.20f else 0.06f
    // Clair : pas de framboise dans le fond (elle le rosissait : #FCEAE8 au lieu du crème #FFF6F0) ;
    // le halo principal devient pêche, les accents framboise restent sur les boutons et bulles.
    val lead = if (dark) MatchoRaspberry else MatchoPeach
    val transition = rememberInfiniteTransition(label = "aurora")
    val time = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1_000_000, easing = LinearEasing), RepeatMode.Restart),
        label = "time",
    )

    Box(modifier.fillMaxSize().background(base)) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ShaderAurora({ time.value }, base, strength, lead)
        } else {
            CanvasAurora({ time.value }, strength, lead)
        }
    }
}

private const val AURORA_AGSL = """
uniform float2 size;
uniform float time;
uniform float strength;
layout(color) uniform half4 base;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;
layout(color) uniform half4 c3;

float blob(float2 uv, float2 center, float radius) {
    float d = distance(uv, center);
    return exp(-(d * d) / (radius * radius));
}

float hash(float2 p) {
    return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
}

half4 main(float2 coord) {
    float aspect = size.x / size.y;
    float2 uv = coord / size;
    uv.x *= aspect;
    float t = time * 0.12;
    float2 p1 = float2((0.25 + 0.20 * sin(t * 1.10)) * aspect, 0.20 + 0.12 * cos(t * 0.90));
    float2 p2 = float2((0.80 + 0.18 * cos(t * 0.80)) * aspect, 0.45 + 0.18 * sin(t * 1.30));
    float2 p3 = float2((0.40 + 0.25 * sin(t * 0.60 + 2.0)) * aspect, 0.90 + 0.10 * cos(t * 1.70));
    float w1 = blob(uv, p1, 0.38);
    float w2 = blob(uv, p2, 0.34);
    float w3 = blob(uv, p3, 0.42);
    half3 color = base.rgb;
    color = mix(color, c1.rgb, half(w1 * strength));
    color = mix(color, c2.rgb, half(w2 * strength * 0.9));
    color = mix(color, c3.rgb, half(w3 * strength * 0.8));
    float grain = (hash(coord + fract(time)) - 0.5) / 255.0 * 3.0;
    return half4(color + half3(grain), 1.0);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun ShaderAurora(time: () -> Float, base: Color, strength: Float, lead: Color) {
    val shader = remember { runCatching { RuntimeShader(AURORA_AGSL) }.getOrNull() }
    if (shader == null) {
        CanvasAurora(time, strength, lead)
        return
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    Canvas(Modifier.fillMaxSize()) {
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("time", time())
        shader.setFloatUniform("strength", strength)
        shader.setColorUniform("base", base.toArgb())
        shader.setColorUniform("c1", lead.toArgb())
        shader.setColorUniform("c2", MatchoPeach.toArgb())
        shader.setColorUniform("c3", MatchoApricot.toArgb())
        drawRect(brush)
    }
}

@Composable
private fun CanvasAurora(time: () -> Float, strength: Float, lead: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val t = time() * 0.12f
        val r = size.maxDimension * 0.42f
        fun halo(color: Color, x: Float, y: Float, alpha: Float) {
            val center = Offset(x * size.width, y * size.height)
            drawCircle(
                brush = Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center, r),
                radius = r,
                center = center,
            )
        }
        halo(lead, 0.25f + 0.20f * sin(t * 1.1f), 0.20f + 0.12f * cos(t * 0.9f), strength * 0.8f)
        halo(MatchoPeach, 0.80f + 0.18f * cos(t * 0.8f), 0.45f + 0.18f * sin(t * 1.3f), strength * 0.7f)
        halo(MatchoApricot, 0.40f + 0.25f * sin(t * 0.6f + 2f), 0.90f + 0.10f * cos(t * 1.7f), strength * 0.6f)
    }
}

@Preview(widthDp = 360, heightDp = 640)
@Composable
private fun AuroraPreview() {
    MyMatchappTheme(darkTheme = true) { AuroraBackground() }
}
