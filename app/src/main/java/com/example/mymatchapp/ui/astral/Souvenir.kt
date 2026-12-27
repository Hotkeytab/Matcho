package com.example.mymatchapp.ui.astral

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*

internal val stops = linkedMapOf("FR" to "France", "JP" to "Japon", "CN" to "Chine",
    "RU" to "Russie", "IT" to "Italie", "TN" to "Tunisie", "US" to "États-Unis")

private val cocoa = Color(0xFF492636)
private val brass = Color(0xFFFFBD55)
private val red = Color(0xFFEF4055)
private val aqua = Color(0xFF82EBFF)
private val cream = Color(0xFFFFF3D0)
private fun DrawScope.ball(x:Float,y:Float,r:Float,c:Color) = drawCircle(c,r,Offset(x,y))
private fun DrawScope.bar(x:Float,y:Float,u:Float,v:Float,w:Float,c:Color) =
    drawLine(c,Offset(x,y),Offset(u,v),w,StrokeCap.Round)

internal fun DrawScope.aviator(time:Float) {
    val wave = 7*sin(time*28)
    drawPath(Path().apply {
        moveTo(-15f,23f)
        cubicTo(-39f,10f,-46f,39f+wave,-73f,18f+wave)
        lineTo(-65f,32f+wave)
        cubicTo(-45f,46f+wave,-35f,22f,-15f,31f)
    },red)
    bar(-19f,24f,19f,24f,8f,red)
    drawArc(cocoa,180f,180f,true,Offset(-37f,-42f),Size(74f,51f))
    bar(-36f,-12f,36f,-12f,7f,cocoa)
    bar(-16f,-12f,16f,-12f,5f,brass)
    for (x in listOf(-15f,15f)) {
        ball(x,-12f,15f,cocoa)
        ball(x,-12f,13f,brass)
        drawCircle(Brush.linearGradient(listOf(aqua,Color(0xFF334987)),Offset(x-6,-20f),Offset(x+5,-6f)),
            10.5f,Offset(x,-12f))
        bar(x-6,-12f,x,-18f,2.6f,Color.White)
    }
}

internal fun DrawScope.souvenir(code:String,progress:Float) {
    val t = progress.coerceIn(0f,1f)
    val hop = sin(t*PI.toFloat())
    val hit = ((t-.42f)*3).coerceIn(0f,1f)
    fun paw(x:Float,y:Float) {
        ball(x,y,6f,cocoa)
        ball(x,y,4.7f,cream)
    }
    when (code) {
        "FR" -> rotate(12f*hop, Offset.Zero) {
            bar(-26f,36f,30f,11f,17f,cocoa)
            bar(-26f,36f,30f,11f,14f,brass)
            for(i in -2..2) bar(i*10f-2,21f-i*4,i*10f+3,26f-i*4,3f,cream)
            paw(-18f,35f); paw(19f,20f)
        }
        "JP" -> {
            val y = 27-48*hop+22*hit
            for (s in listOf(-1f,1f)) {
                val x = -26+s*(4+hit*12)
                ball(x,y,9f,red)
                if (hit>0) bar(x-s*5,y-6,x-s*5,y+6,3f,cream)
                else if (s>0) bar(x-3,y-9,x+2,y-14,4f,Color(0xFF66CA53))
            }
            val cut = ((t-.27f)*3.6f).coerceIn(0f,1f)
            rotate(-115f*cut,Offset(24f,24f)) {
                bar(24f,25f,22f,-41f,6f,Color(0xFF426280))
                bar(24f,25f,21f,-41f,4f,Color.White)
                bar(16f,10f,31f,10f,4f,brass)
                bar(24f,14f,24f,30f,6f,cocoa)
                paw(24f,23f)
            }
            if(t in .38f.. .56f) bar(-51f,-12f,5f,-28f,3f,aqua)
        }
        "CN" -> translate(0f, -7*hop) {
            rotate(14*sin(2*PI*t).toFloat(),Offset(0f,26f)) {
                ball(0f,34f,14f,cocoa)
                ball(0f,36f,10f,cream)
                for(s in listOf(-1f,1f)) ball(s*12,9f,7f,cocoa)
                ball(0f,19f,16f,Color.White)
                for(s in listOf(-1f,1f)) {
                    ball(s*7,18f,5f,cocoa); ball(s*7,17f,1.8f,Color.White)
                    paw(s*15,31f)
                }
                ball(0f,24f,2.5f,cocoa)
            }
        }
        "RU" -> {
            for(i in 0..2) {
                val open = ((t-i*.2f)*3).coerceIn(0f,1f)
                val r = 14f-i*3
                val x = (i-1)*25f*open
                val y = 38-r-9*sin(open*PI.toFloat())
                val paint = listOf(red,Color(0xFF2878A9),brass)[i]
                ball(x,y,r,paint); ball(x,y-r,r*.86f,paint)
                ball(x,y-r,r*.64f,cream)
                for(s in listOf(-1f,1f)) ball(x+s*r*.24f,y-r,1f,cocoa)
                ball(x,y+3,r*.31f,cream)
            }
        }
        "IT" -> translate(9*hop,-12*hop) {
            drawPath(Path().apply {
                moveTo(-14f,13f); lineTo(21f,19f); lineTo(3f,45f); close()
            },brass)
            bar(-13f,13f,21f,19f,8f,Color(0xFFBB542A))
            ball(-3f,21f,4f,red); ball(10f,24f,4f,red); ball(3f,32f,3.8f,red)
            bar(-4f,13f,0f,13f+12*hop,2.4f,cream)
            paw(14f,31f)
        }
        "TN" -> {
            translate(-17f*(1-hit),13f*(1-hit)) {
                bar(-19f,19f,-15f,12f,4f,Color(0xFF66A335))
                bar(-16f,18f,-6f,19f,9f,red)
                bar(-6f,19f,0f,14f,5f,red)
                paw(-19f,24f)
            }
            if(hit>0) scale(hit,hit,Offset(0f,14f)) {
                for(i in 0..4) {
                    val y = 13f+i*2*sin(29*t+i)
                    val x = i*13f
                    ball(x,y,5f+i*2,Color(0xFFFF5B22))
                    ball(x,y,3f+i,brass)
                }
                bar(2f,14f,36f,13f,4f,cream)
            }
        }
        "US" -> {
            bar(55f,-34f,55f,-5f,5f,cream)
            for(i in 0..3) bar(29f+i*7,-12f,33f+i*5,2f,2f,Color.White)
            bar(27f,-13f,55f,-13f,4f,red)
            val u = (t*1.25f).coerceAtMost(1f)
            val x = -26+67*u
            val y = 23-35*u-50*sin(PI.toFloat()*u)+hit*7+max(0f,t-.8f)*188
            rotate(440*t,Offset(x,y)) {
                ball(x,y,11f,cocoa); ball(x,y,10f,Color(0xFFFF8434))
                bar(x-10,y,x+10,y,1.8f,cocoa); bar(x,y-10,x,y+10,1.8f,cocoa)
            }
        }
        else -> rotate(12*hop,Offset.Zero) {
            drawRoundRect(cream,Offset(-23f,10f),Size(46f,30f),CornerRadius(3f))
            ball(-10f,20f,6f,brass)
            bar(-16f,32f,13f,32f,5f,aqua)
            ball(13f,18f,4f,red)
            paw(-19f,34f); paw(19f,34f)
        }
    }
}
