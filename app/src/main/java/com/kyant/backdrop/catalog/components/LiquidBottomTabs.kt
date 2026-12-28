// Adapted for iOS-Signal from Kyant0/AndroidLiquidGlass (kmp catalog), Apache-2.0.
package com.kyant.backdrop.catalog.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.Capsule
import kotlin.math.roundToInt

@Composable
internal fun LiquidBottomTabs(
    pagePosition: () -> Float,
    onTabSelected: suspend (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    monochrome: Boolean,
    accentColor: Color,
    reduced: Boolean,
    content: @Composable RowScope.() -> Unit
) {
    val dark = isSystemInDarkTheme()
    val base = if (dark) Color(0xFF11141C) else Color(0xFFFDFEFF)
    val surface = base.copy(if (reduced) .96f else if (dark) .73f else .68f)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val last = (tabsCount - 1).toFloat()
    val tabs = rememberLayerBackdrop()
    var drag by remember { mutableFloatStateOf(Float.NaN) }
    var target by remember { mutableStateOf<Int?>(null) }
    val press by animateFloatAsState(if (!drag.isNaN() && !reduced) 1f else 0f, tween(105), label = "Tab lens")
    LaunchedEffect(target) {
        val index = target ?: return@LaunchedEffect
        try { onTabSelected(index) } finally { if (target == index) target = null }
    }
    val dock = if (reduced) Modifier.background(surface,Capsule()).border(1.dp,accentColor.copy(.2f),Capsule())
        else Modifier.layerBackdrop(tabs).drawBackdrop(
            backdrop = backdrop, shape = { Capsule() },
            effects = {
                blur(9.dp.toPx())
                lens(13.dp.toPx(),17.dp.toPx(),depthEffect = true,chromaticAberration = !monochrome)
            }, onDrawSurface = { drawRect(surface) })
    Box(Modifier.fillMaxWidth().height(56.dp).pointerInput(rtl, tabsCount) {
        try {
            detectHorizontalDragGestures(
                onDragStart = { target = null },
                onDragCancel = { drag = Float.NaN },
                onDragEnd = {
                    if (!drag.isNaN()) target = drag.roundToInt()
                    drag = Float.NaN
                }
            ) { event, _ ->
                val x = if (rtl) size.width - event.position.x else event.position.x
                val width = (size.width - 8.dp.toPx()).coerceAtLeast(1f) / tabsCount
                drag = ((x - 4.dp.toPx()) / width - .5f).coerceIn(0f,last)
            }
        } finally { drag = Float.NaN }
    },contentAlignment = Alignment.CenterStart) {
        Row(Modifier.fillMaxSize().then(dock).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,content = content)
        val tint = accentColor.copy(if (dark) .18f else .13f)
        val indicator = if (reduced) Modifier.background(tint,Capsule()) else Modifier.drawBackdrop(
            backdrop = tabs, shape = { Capsule() },
            effects = { lens(10.dp.toPx()*press,13.dp.toPx()*press,chromaticAberration = !monochrome) },
            highlight = { Highlight.Default.copy(alpha = .55f+.45f*press) },
            shadow = { null },
            layerBlock = { scaleX = 1f + .08f*press; scaleY = 1f + .12f*press },
            onDrawSurface = { drawRect(tint,alpha = 1f-.7f*press) })
        Box(Modifier.padding(horizontal = 4.dp).fillMaxWidth(1f/tabsCount).height(48.dp)
            .graphicsLayer {
                val index = if (!drag.isNaN()) drag else target?.toFloat() ?: pagePosition().coerceIn(0f,last)
                translationX = index * size.width * if (rtl) -1f else 1f
            }.then(indicator))
    }
}
