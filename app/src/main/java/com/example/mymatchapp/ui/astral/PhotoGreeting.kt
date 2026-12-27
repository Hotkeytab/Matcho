package com.example.mymatchapp.ui.astral

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.*
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

@Composable
internal fun BoxScope.PhotoGreeting(approval:Boolean = false) {
    val session = LocalSky.current ?: return
    val sky = session.sky ?: return
    val pet = sky.state
    if (pet.hidden) return
    val motion = remember { Animatable(0f) }
    LaunchedEffect(Unit) { motion.animateTo(1f, tween(1750,easing=LinearEasing)) }
    val finished by remember { derivedStateOf { motion.value >= 1f } }
    if (finished) return
    DisposableEffect(session) {
        session.onPhoto = true
        onDispose { session.onPhoto = false }
    }
    Box(Modifier.align(if (approval) Alignment.CenterEnd else Alignment.BottomStart)
        .safeDrawingPadding().padding(12.dp).size(145.dp)
        .graphicsLayer { alpha = min(1f,(1-motion.value)*5) }
        .semantics { contentDescription = AppText.get(if (approval) R.string.photo_liked else R.string.companion_kisses) }) {
        Familiar(pet.sign,Modifier.align(if(approval) Alignment.BottomEnd else Alignment.BottomStart)
            .size(98.dp), mood=if(approval) "like" else "care")
        Canvas(Modifier.fillMaxSize()) {
            val p = motion.value
            val unit = size.width/145f
            scale(unit,unit,Offset.Zero) {
                repeat(if(approval) 1 else 3) { i ->
                    val t = ((p-i*.15f)/.65f).coerceIn(0f,1f)
                    if(t>0f) translate(if(approval) 94-59*t else 50+(78-17*i)*t,100-(67+6*i)*t-14*sin(t*PI.toFloat())) {
                        val r = if(approval) 1f+1.15f*t else .55f+.4f*t
                        scale(r,r,Offset.Zero) {
                            if(approval) {
                                drawCircle(Color(0xFF195657),16f,Offset.Zero)
                                drawCircle(Color(0xFF76FFD6),16f,Offset.Zero,style=Stroke(1.5f))
                            }
                            val heart = Path().apply {
                                moveTo(0f,10f)
                                cubicTo(-24f,-7f,-7f,-14f,0f,-6f)
                                cubicTo(7f,-14f,24f,-7f,0f,10f)
                            }
                            drawPath(heart,Color.White,style=Stroke(2f))
                            drawPath(heart,Color(0xFFFF436E))
                            if(approval && t>.8f) repeat(8) { j ->
                                rotate(45f*j,Offset.Zero) {
                                    drawLine(Color(0xFFFBDC71),Offset(0f,19f),Offset(0f,23f),2f)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
