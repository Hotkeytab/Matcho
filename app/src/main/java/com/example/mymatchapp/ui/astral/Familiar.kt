package com.example.mymatchapp.ui.astral

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

private val signIds = listOf(R.string.sign_0, R.string.sign_1, R.string.sign_2, R.string.sign_3, R.string.sign_4, R.string.sign_5,
    R.string.sign_6, R.string.sign_7, R.string.sign_8, R.string.sign_9, R.string.sign_10, R.string.sign_11)
/** Noms des signes dans la langue de l'appli (les prénoms des mascottes, eux, ne se traduisent pas). */
internal val signs: List<String> get() = signIds.map { AppText.get(it) }
internal val names = listOf("Pyro","Terra","Zéphyr","Luma","Soléo","Sylva","Aeris","Nyx","Orion","Atlas","Nova","Némoa")
internal val coats = listOf(0xFFFF8150,0xFFB78853,0xFFA099FF,0xFFFF8CA3,0xFFFFBD44,0xFFFF904E,
    0xFFD8B8FF,0xFF9573D9,0xFFED8063,0xFFC4AE96,0xFF61CCF5,0xFF51CEC3)
private val ink = Color(0xFF292043)
private val light = Color(0xFFFFF6DD)
private val gold = Color(0xFFFFD86B)

/** Coat colour of a companion, with the shop tints applied. */
internal fun coatOf(sign: Int, item: String): Color = when (item) {
    "tint" -> Color(0xFF61D8C6)
    "rare" -> Color(0xFFE88BFF)
    "legend" -> gold
    else -> Color(coats[sign.coerceIn(0, 11)])
}

/** Flat drawing of the companion, kept for previews and devices without OpenGL ES 3. */
@Composable
internal fun FlatFamiliar(sign: Int, modifier: Modifier, egg: Boolean = false, mood: String = "",
    level: Int = 1, item: String = "", animate: Boolean = true, gesture: Int = 0,
    flight: (() -> Float)? = null, destination: String? = null) {
    val index = sign.coerceIn(0,11)
    val motion = if (animate) rememberInfiniteTransition(label = "Respiration").animateFloat(
        0f,24f,infiniteRepeatable(tween(24000,easing = LinearEasing)), label = "Cycle") else null
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(mood,egg,gesture) {
        if (animate && mood.isNotBlank()) {
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween((moodSeconds(mood) * 1000).toInt(), easing = LinearEasing))
        }
    }
    val coat = coatOf(index, item)
    Canvas(modifier) {
        val seconds = motion?.value ?: .5f
        val pose = poseAt(seconds,mood,pulse.value)
        val t = seconds / 4f
        val breath = sin(t * 2f * PI).toFloat()
        val joy = mood in listOf("love","haha","match","wow","like","care","level")
        val hug = mood == "love" || mood == "match"
        val jump = pose.lift
        val unit = size.minDimension / 132f
        translate(size.width / 2, size.height / 2) {
            scale(unit,unit,Offset.Zero) {
                fun dot(c:Color,x:Float,y:Float,r:Float) = drawCircle(c,r,Offset(x,y))
                fun oval(c:Color,x:Float,y:Float,w:Float,h:Float) =
                    drawOval(c,Offset(x-w,y-h),Size(2*w,2*h))
                fun stroke(c:Color,x:Float,y:Float,w:Float,h:Float,start:Float,sweep:Float,line:Float) =
                    drawArc(c,start,sweep,false,Offset(x-w,y-h),Size(2*w,2*h),style=Stroke(line,cap=StrokeCap.Round))
                fun point(x:Float,y:Float,r:Float,c:Color) = drawPath(Path().apply {
                    moveTo(x,y-r); lineTo(x+r*.34f,y-r*.28f); lineTo(x+r*.8f,y)
                    lineTo(x+r*.34f,y+r*.25f); lineTo(x,y+r); lineTo(x-r*.34f,y+r*.25f)
                    lineTo(x-r*.8f,y); lineTo(x-r*.34f,y-r*.28f); close()
                },c)
                val dark = lerp(coat,ink,.5f)
                val glow = lerp(coat,light,.48f)
                oval(ink.copy(.24f),0f,48f,34f-jump,6f-jump*.3f)
                if (level>=10 || item in listOf("stars","legend","frame","moon")) {
                    rotate(t*360f,Offset.Zero) {
                        stroke(coat,0f,0f,55f,55f,30f,105f,1.8f)
                        stroke(glow,0f,0f,55f,55f,210f,105f,1.8f)
                        point(0f,55f,6f,gold)
                        point(0f,-55f,6f,glow)
                    }
                }
                if (level >= 100) rotate(-t*360f,Offset.Zero) {
                    repeat(8) { i ->
                        rotate(45f*i,Offset.Zero) {
                            drawLine(light.copy(.65f),Offset(0f,-58f),Offset(41f,-41f),1f)
                            point(0f,-58f,5f,gold)
                        }
                    }
                }
                val squash = .15f*pose.crouch - .075f*pose.stretch
                translate(5*pose.gaze,breath*1.6f-jump) {
                    scale(1f+squash*.3f,1f-squash,Offset(0f,46f)) {
                        if (egg) {
                            rotate(5f*breath+pose.tilt+pose.wag*.45f,Offset(0f,32f)) {
                                drawOval(Brush.radialGradient(listOf(light,glow,coat,dark),Offset(-14f,-17f),73f),
                                    Offset(-36f,-45f),Size(72f,90f))
                                stroke(light,0f,8f,35f,13f,0f,180f,4f)
                                point(2f,-5f,14f,Color.White)
                                dot(light,-15f,-24f,5f)
                            }
                        } else {
                            fun creature() {
                                if (index !in listOf(3,7,11)) {
                                    rotate(pose.wag,Offset(17f,32f)) {
                                        val tail = Path().apply {
                                            moveTo(16f,32f)
                                            cubicTo(39f,48f,53f,28f,43f,9f)
                                        }
                                        drawPath(tail,dark,style=Stroke(13f,cap=StrokeCap.Round))
                                        drawPath(tail,coat,style=Stroke(9f,cap=StrokeCap.Round))
                                        oval(light,43f,10f,6f,8f)
                                    }
                                }
                                if (index==7) {
                                    stroke(dark,32f,6f,23f,28f,270f,190f,10f)
                                    point(32f,-24f,11f,coat)
                                }
                                if (index==4) repeat(12) {
                                    rotate(it*30f,Offset(0f,-6f)) { dot(Color(0xFFEA682F),0f,-40f,13f) }
                                }
                                for (side in listOf(-1f,1f)) scale(side,1f,Offset.Zero) {
                                    rotate(pose.tilt*side + pose.ear*(if (side>0) 1f else -.4f) +
                                        pose.crouch*14f - pose.stretch*12f,Offset(0f,0f)) {
                                        when (index) {
                                            0,1,9 -> {
                                                stroke(dark,28f,-27f,14f,15f,-72f,260f,10f)
                                                if (index!=0) drawPath(Path().apply {
                                                    moveTo(25f,-32f); quadraticTo(40f,-40f,38f,-57f)
                                                    quadraticTo(19f,-43f,17f,-28f); close()
                                                },if(index==9) ink else light)
                                            }
                                            3,7 -> {
                                                stroke(dark,44f,-6f,10f,11f,-36f,267f,9f)
                                                oval(coat,44f,6f,7f,11f)
                                            }
                                            11 -> rotate(18f*breath,Offset(35f,6f)) {
                                                oval(glow,38f,4f,15f,12f)
                                                oval(coat,39f,13f,12f,7f)
                                            }
                                            4 -> dot(gold,28f,-30f,10f)
                                            10 -> {
                                                oval(glow,26f,-36f,9f,16f)
                                                point(25f,-48f,6f,gold)
                                            }
                                            else -> {
                                                val tip = if(index==8) -56f else -46f
                                                drawPath(Path().apply {
                                                    moveTo(10f,-28f); quadraticTo(22f,-49f,34f,tip)
                                                    quadraticTo(41f,-29f,29f,-10f); close()
                                                },dark)
                                                oval(Color(0xFFFFBFA4),27f,-30f,6f,9f)
                                            }
                                        }
                                    }
                                    if (index==6 || index==10 || level>=50 || item=="cape") {
                                        rotate(breath*12f+pose.wag,Offset(24f,22f)) {
                                            for (i in 0..2) oval(if(item=="cape") dark else light,39f-i*4,15f+i*8,15f-i*2,6f)
                                        }
                                    }
                                    val foot = side*pose.step
                                    oval(dark,16f+foot*6,41f-10*foot.coerceAtLeast(0f),11f,7f)
                                }
                                drawOval(Brush.radialGradient(listOf(glow,coat,dark),Offset(-6f,16f),34f),
                                    Offset(-27f,0f),Size(54f,46f))
                                oval(light,0f,27f,18f,15f)
                                translate(3*pose.gaze,pose.crouch*9-pose.stretch*5) {
                                    rotate(pose.tilt+breath*3f,Offset.Zero) {
                                        drawOval(Brush.radialGradient(listOf(glow,coat,dark),Offset(-12f,-24f),63f),
                                            Offset(-37f,-38f),Size(74f,63f))
                                        oval(light,0f,5f,31f,19f)
                                        for (side in listOf(-1f,1f)) {
                                            val x = 15f*side + 4f*pose.gaze
                                            oval(Color(0xFFFA8A85),22f*side,9f,6f,3.5f)
                                            if (mood=="sleep" || mood=="purr" || (mood=="wink" && side>0 && pulse.value in .1f.. .7f) || pose.blink || pose.yawn>.55f || pose.tuck>.5f || mood=="haha")
                                                stroke(ink,x,0f,7f,4.5f,if(mood=="haha") 192f else 12f,156f,3f)
                                            else {
                                                oval(ink,x,0f,6.6f,if(mood=="wow") 10f else 8f)
                                                dot(Color.White,x-2,-3f,2.6f)
                                                dot(glow,x+2,3f,1.5f)
                                            }
                                            if (mood=="miss") dot(Color.White,x+2f,3f,3.8f)
                                            if (mood=="hide") oval(Color(0xFFFF5484),23f*side,9f,8f,5f)
                                            if (mood=="sad") oval(Color(0xFF53B6EF),x,12f+4*breath,2.5f,4f)
                                            if (mood=="angry") drawLine(ink,Offset(x-6f*side,-8f),Offset(x+5f*side,-13f),3f)
                                            if (item=="shades") dot(ink.copy(.9f),x,0f,10f)
                                        }
                                        if (item=="shades") drawLine(ink,Offset(-10f,0f),Offset(10f,0f),3f)
                                        oval(ink,0f,6f,3f,2f)
                                        if (mood=="tease") {
                                            oval(ink,0f,14f,7f,4f)
                                            oval(Color(0xFFFF6187),2f,18f,4f,6f)
                                        } else if (pose.yawn>.05f || mood=="wow") oval(ink,0f,14f,4f,if(mood=="wow") 5f else 6f*pose.yawn)
                                        else if (joy) {
                                            oval(ink,0f,14f,6f,4f+abs(pose.wag)*.06f)
                                            oval(Color(0xFFFF7984),0f,16f,4f,2f)
                                        }
                                        else stroke(ink,0f,12f,5f,3f,if(mood=="sad") 190f else 10f,160f,2f)
                                        point(0f,-23f,if(level>=20) 10f else 6f,light)
                                        if(index==5) repeat(5) { rotate(72f*it, Offset(-22f,-25f)) { dot(light,-22f,-31f,4f) } }
                                        if (item=="hat" || level>=75) {
                                            oval(gold,0f,-34f,24f,4f)
                                            drawRoundRect(gold,Offset(-15f,-49f),Size(30f,17f),CornerRadius(5f))
                                        }
                                    }
                                }
                                if (item=="bow" || level>=5) {
                                    oval(dark,-6f,25f,7f,5f); oval(dark,6f,25f,7f,5f); dot(gold,0f,25f,4f)
                                }
                                if (hug) {
                                    scale(1f+abs(pose.wag)*.008f,1f,Offset(0f,28f)) {
                                        drawPath(Path().apply {
                                            moveTo(0f,21f)
                                            cubicTo(-15f,6f,-29f,25f,0f,41f)
                                            cubicTo(29f,25f,15f,6f,0f,21f)
                                        }, Color(0xFFFF385D))
                                        dot(light,-7f,21f,2f)
                                    }
                                }
                                for (side in listOf(-1f,1f)) {
                                    val wave = if (side>0) pose.wave else 0f
                                    val reach = max(pose.stretch, wave)
                                    val x = side*((if (hug) 14f else 24f) - 10*pose.tuck +
                                        reach*15 + wave*pose.wag*.24f)
                                    val y = when {
                                        hug -> 30f
                                        mood=="drag" -> 36f
                                        mood=="haha" -> 22f-jump
                                        item=="wave" -> 8f+pose.wag*.4f
                                        else -> 27f-34*reach-21*pose.tuck+side*pose.step*10
                                    }
                                    drawLine(dark,Offset(side*20,27f),Offset(x,y),12f,StrokeCap.Round)
                                    oval(dark,x,y,8.5f,9.5f)
                                    oval(glow,x,y,7f,8f)
                                    if (reach>.3f) dot(Color(0xFFFF9985),x,y,3.8f)
                                }
                            }
                            if(index==2) for (side in listOf(-1,1)) translate(side*26f,0f) {
                                scale(.68f,.68f,Offset.Zero) { creature() }
                            } else creature()
                        }
                    }
                    flight?.let { progress ->
                        val value = progress()
                        if (value < 0f) aviator(value) else souvenir(destination.orEmpty(),value)
                    }
                    if (hug && egg) {
                        val heart = Path().apply {
                            moveTo(32f,-44f); cubicTo(19f,-58f,10f,-41f,32f,-29f)
                            cubicTo(54f,-41f,45f,-58f,32f,-44f)
                        }
                        drawPath(heart,Color(0xFFFF5268))
                    }
                    if (mood=="mail") {
                        val top = 14f + breath*4
                        drawRoundRect(light,Offset(5f,top),Size(43f,30f),CornerRadius(5f))
                        drawLine(dark,Offset(7f,top+3),Offset(26f,top+17),2.5f)
                        drawLine(dark,Offset(26f,top+17),Offset(46f,top+3),2.5f)
                        dot(Color(0xFFFF5A6D),46f,top,6f)
                    }
                    if (mood=="sleep") repeat(3) {
                        val rise = (seconds*.5f+it/3f)%1f
                        dot(glow.copy(1f-rise),35f+rise*12,-15f-rise*40,3f+rise*4)
                    }
                    if (level>=30 || item=="stars" || joy) {
                        point(-43f,-33f,6f+breath*2,gold)
                        point(44f,26f,5f-breath*2,light)
                    }
                }
            }
        }
    }
}

@Composable
internal fun StarMap(modifier: Modifier, sign: Int) {
    Canvas(modifier) {
        val random = kotlin.random.Random(sign)
        repeat(46) {
            drawCircle(Color.White.copy(alpha=.2f+random.nextFloat()*.52f),
                (.45f+random.nextFloat()*.85f).dp.toPx(),Offset(random.nextFloat()*size.width,random.nextFloat()*size.height))
        }
        for (i in 0..1) {
            var tail: Offset? = null
            repeat(5) { k ->
                val dot = Offset(size.width*(.03f + k*.054f + .73f*i),size.height*(.2f+.6f*random.nextFloat()))
                tail?.let { drawLine(Color.White.copy(.28f),it,dot,.65f.dp.toPx()) }
                drawCircle(light.copy(.82f),1.6f.dp.toPx(),dot)
                drawCircle(light.copy(.14f),4.5f.dp.toPx(),dot)
                tail=dot
            }
        }
    }
}
