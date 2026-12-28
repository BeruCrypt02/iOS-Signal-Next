package io.github.berucrypt02.iossignalnext

import android.animation.ValueAnimator
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import kotlin.random.Random

internal fun DrawScope.winterSky(dark: Boolean) {
    val w = size.width
    val h = size.height
    fun shade(day: Long, night: Long) = Color(if (dark) night else day)
    drawRect(Brush.verticalGradient(0f to shade(0xFFA6CFFF,0xFF071333),
        .34f to shade(0xFFDBF6FF,0xFF183669),.64f to shade(0xFFC8C8FF,0xFF39367B),
        1f to shade(0xFF92CAFF,0xFF0C2451)))
    val light = shade(0xFFEAFFFF,0xFF298EAD)
    drawRect(Brush.radialGradient(listOf(light,light.copy(0f)),Offset(.73f*w,.09f*h),w*.58f))
    val aurora = Path().apply {
        moveTo(0f,h*.32f)
        cubicTo(w*.30f,h*.06f,w*.52f,h*.26f,w*.94f,0f)
        lineTo(w*.65f,0f)
        cubicTo(w*.46f,h*.19f,w*.12f,h*.05f,0f,h*.18f)
        close()
    }
    drawPath(aurora,Brush.linearGradient(listOf(light.copy(0f),shade(0x897FFFF2,0x5932F6D3),
        shade(0x97FEFDFF,0x61569AFA),light.copy(0f)),Offset.Zero,Offset(w*.48f,h*.23f)))
    drawPath(aurora,Color.White.copy(if (dark) .10f else .35f),style = Stroke(.8.dp.toPx()))

    fun peak(x: Float, y: Float, span: Float, rock: Color, snow: Color) {
        val top = Offset(w*x,h*y)
        val width = w*span
        val foot = top.y + width*.79f
        val ridge = Path().apply {
            moveTo(top.x,top.y)
            lineTo(top.x+width,foot)
            lineTo(top.x+width,h)
            lineTo(top.x-width,h)
            lineTo(top.x-width,foot)
            close()
        }
        drawPath(ridge,Brush.verticalGradient(listOf(rock,snow),top.y,foot))
        val ice = Path().apply {
            moveTo(top.x,top.y)
            lineTo(top.x+width*.32f,top.y+width*.253f)
            lineTo(top.x+width*.16f,top.y+width*.19f)
            lineTo(top.x+width*.18f,top.y+width*.29f)
            lineTo(top.x+width*.03f,top.y+width*.17f)
            lineTo(top.x-width*.21f,top.y+width*.42f)
            lineTo(top.x-width*.15f,top.y+width*.27f)
            lineTo(top.x-width,foot)
            close()
        }
        drawPath(ice,snow)
    }
    peak(.47f,.62f,.75f,shade(0xFF7E91E1,0xFF35366F),shade(0xFFE8EFFF,0xFF687ACA))
    peak(.90f,.69f,.87f,shade(0xFF628FD9,0xFF152959),shade(0xFFDBF7FF,0xFF4562A8))
    peak(.10f,.77f,.86f,shade(0xFF78B8E9,0xFF0B1B44),shade(0xFFF9FFFF,0xFF2D507F))
}

@Composable
internal fun WinterSnow(appearance: Appearance) {
    val palette = appearance.palette
    if (!palette.winter || palette.reduced || !appearance.snow || !LocalWindowInfo.current.isWindowFocused) return
    if (appearance.powerSaving || !ValueAnimator.areAnimatorsEnabled()) return
    val drift = rememberInfiniteTransition(label = "Snowfall")
    val phase by drift.animateFloat(0f,1f,infiniteRepeatable(tween(10500,easing = LinearEasing)),label = "Drift")
    val band = 172.dp
    Box(Modifier.fillMaxWidth().height(band).clipToBounds()) {
        Canvas(Modifier.fillMaxWidth().requiredHeight(band*2).graphicsLayer {
            translationY = (phase-.5f)*size.height*.5f
            translationX = sin(phase*6.2831855f)*6.dp.toPx()
        }) {
            val random = Random(82)
            val repeatHeight = size.height*.5f
            repeat((size.width/10.dp.toPx()).toInt().coerceIn(22,72)) { i ->
                val x = random.nextFloat()*size.width
                val y = random.nextFloat()*repeatHeight
                val radius = (.8f + random.nextFloat()*1.35f).dp.toPx()
                val color = Color.White.copy(.45f+random.nextFloat()*.5f)
                repeat(2) { row ->
                    val center = Offset(x,y+row*repeatHeight)
                    if (i%9 == 0) {
                        val r = 4.dp.toPx()
                        fun arm(dx: Float, dy: Float) {
                            val end = Offset(dx*r,dy*r)
                            drawLine(color,center-end,center+end,1.25.dp.toPx(),StrokeCap.Round)
                        }
                        arm(0f,1f); arm(.866f,.5f); arm(.866f,-.5f)
                    } else drawCircle(color,radius,center)
                }
            }
        }
    }
}
