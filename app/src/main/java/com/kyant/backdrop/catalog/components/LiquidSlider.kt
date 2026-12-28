// Adapted for iOS-Signal from Kyant0/AndroidLiquidGlass (kmp catalog), Apache-2.0.
package com.kyant.backdrop.catalog.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

@Composable
internal fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier,
    onFinished: () -> Unit,
    reduced: Boolean,
    accentColor: Color
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValueChange)
    val finish by rememberUpdatedState(onFinished)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dark = isSystemInDarkTheme()
    var dragging by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (dragging && !reduced) 1f else 0f, tween(105), label = "Glass thumb")
    val low = valueRange.start
    val high = valueRange.endInclusive
    val progress = { ((current-low)/(high-low)).coerceIn(0f,1f) }
    Spacer(modifier.fillMaxWidth()
        .pointerInput(rtl, valueRange) {
            detectTapGestures { point ->
                val track = SliderTrack(size.width.toFloat(), 40.dp.toPx(), rtl)
                if (!track.thumbOffset(point.x,progress()).isNaN()) return@detectTapGestures
                change(lerp(low, high, track.fraction(point.x)))
                finish()
            }
        }
        .pointerInput(rtl, valueRange) {
            lateinit var track: SliderTrack
            var grab = 0f
            val end = { dragging = false; finish() }
            try {
                detectDragGestures(
                    orientationLock = Orientation.Horizontal,
                    onDragStart = { down, _, _ ->
                        track = SliderTrack(size.width.toFloat(), 40.dp.toPx(), rtl)
                        grab = track.thumbOffset(down.position.x,progress()).let { if (it.isNaN()) 0f else it }
                        dragging = true
                    },
                    onDragEnd = { end() }, onDragCancel = end
                ) { event, _ ->
                    change(lerp(low, high, track.fraction(event.position.x-grab)))
                }
            } finally {
                dragging = false
            }
        }
        .drawWithCache {
            val track = SliderTrack(size.width, 40.dp.toPx(), rtl)
            val rail = accentColor.copy(if (dark) .25f else .15f)
            val height = 25.dp.toPx()
            val corner = CornerRadius(height / 2)
            val thumb = Size(track.thumbWidth, height)
            val stroke = Stroke(1.dp.toPx())
            val glass = Brush.verticalGradient(0f to Color.White, .45f to Color.White.copy(.46f),
                .76f to Color.White.copy(.22f), 1f to Color.White.copy(.86f), endY = height)
            val edge = Brush.verticalGradient(listOf(Color.White, accentColor.copy(.26f), Color.White), endY = height)
            val shadow = Color.Black.copy(if (dark) .23f else .10f)
            val trackHeight = 7.dp.toPx()
            val start = track.center(0f)
            onDrawBehind {
                val x = track.center(progress())
                val y = center.y
                val t = press
                drawLine(rail, Offset(start,y),Offset(track.center(1f),y),trackHeight, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(accentColor,Offset(start,y),Offset(x,y),trackHeight, androidx.compose.ui.graphics.StrokeCap.Round)
                withTransform({
                    translate(x-thumb.width/2,y-height/2)
                    scale(lerp(1f,SliderTrack.PRESSED_SCALE,t),1f+.24f*t,Offset(thumb.width/2,height/2))
                }) {
                    drawRoundRect(shadow,Offset(0f,2.dp.toPx()),thumb,corner)
                    drawRoundRect(Color.White.copy(1f-.84f*t),size=thumb,cornerRadius=corner)
                    if (t > 0f) {
                        val w = thumb.width * .42f
                        drawRoundRect(accentColor.copy(.91f*t),Offset(if (rtl) thumb.width/2 else thumb.width/2-w,height*.28f),
                            Size(w,height*.44f),CornerRadius(height*.22f))
                    }
                    drawRoundRect(glass,size=thumb,cornerRadius=corner)
                    drawRoundRect(edge,size=thumb,cornerRadius=corner,style=stroke)
                }
            }
        })
}
