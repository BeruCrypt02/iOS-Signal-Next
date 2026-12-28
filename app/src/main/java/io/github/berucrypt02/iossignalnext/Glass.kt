package io.github.berucrypt02.iossignalnext

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.catalog.components.*
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.*
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

internal enum class Finish(val label: Int, val start: Color, val end: Color) {
    Winter(R.string.winter_theme,Color(0xFF82F2FF),Color(0xFF494CDD)),
    Ocean(R.string.blue_theme,Color(0xFF13C7CF),Color(0xFF2754CE)),
    Sunset(R.string.sunset_theme,Color(0xFFFFAA5D),Color(0xFFAB265D)),
    Graphite(R.string.monochrome_theme,Color(0xFFADB1BA),Color(0xFF272932))
}

internal class Appearance(private val prefs: android.content.SharedPreferences, private val dark: Boolean) {
    private val saved = prefs.getString("glassFinish",null)
    var palette by mutableStateOf(Palette(dark, Finish.entries.find { it.name == saved }
        ?: if (prefs.getBoolean("monochrome",false)) Finish.Graphite else Finish.Winter,
        prefs.getBoolean("reduceEffects",false)))
        private set
    var snow by mutableStateOf(prefs.getBoolean("snowfall",true))
        private set
    var powerSaving by mutableStateOf(false)

    fun select(finish: Finish) {
        if (palette.finish == finish) return
        prefs.edit().putString("glassFinish",finish.name).putBoolean("monochrome",finish == Finish.Graphite).apply()
        palette = Palette(dark,finish,palette.reduced)
    }

    fun snowfall(enabled: Boolean) {
        prefs.edit().putBoolean("snowfall",enabled).apply()
        snow = enabled
    }

    fun reduceEffects(enabled: Boolean) {
        prefs.edit().putBoolean("reduceEffects",enabled).apply()
        palette = Palette(dark,palette.finish,enabled)
    }
}

internal class Palette(val dark: Boolean, val finish: Finish = Finish.Winter, val reduced: Boolean = false) {
    private fun shade(light: Long, night: Long) = Color(if (dark) night else light)
    val winter = finish == Finish.Winter
    val monochrome = finish == Finish.Graphite
    val sunset = finish == Finish.Sunset
    val ink = if (monochrome) shade(0xFF18191C,0xFFF5F5F7) else if (sunset) shade(0xFF391527,0xFFFFF4FA) else shade(0xFF0E2542,0xFFF4F8FF)
    val sub = if (monochrome) shade(0xFF50525B,0xFFC1C3CB) else if (sunset) shade(0xFF704055,0xFFF1C6D8) else shade(0xFF344E68,0xFFC4D4EC)
    val accent = when (finish) {
        Finish.Winter -> shade(0xFF2448A4,0xFFAADFFF)
        Finish.Ocean -> shade(0xFF004DAB,0xFF92DFFF)
        Finish.Sunset -> shade(0xFF96174A,0xFFFFB0C2)
        Finish.Graphite -> ink
    }
    val tint = when (finish) {
        Finish.Winter -> shade(0xFFF9FCFF,0xFF101F42)
        Finish.Ocean -> shade(0xFFF7FCFF,0xFF10263E)
        Finish.Sunset -> shade(0xFFFFF9F7,0xFF30172C)
        Finish.Graphite -> shade(0xFFFCFCFE,0xFF202125)
    }
    val background = when (finish) {
        Finish.Winter -> shade(0xFFD1E8FF,0xFF091637)
        Finish.Ocean -> shade(0xFFE3F3FF,0xFF08172B)
        Finish.Sunset -> shade(0xFFFFE8DD,0xFF200D1B)
        Finish.Graphite -> shade(0xFFF1F2F5,0xFF0A0B0D)
    }
    val shadow = if (dark) Color.Black.copy(.18f) else finish.end.copy(.12f)
    val rim = Brush.linearGradient(listOf(Color.White.copy(if (dark) .35f else .91f),
        Color.White.copy(.08f),finish.start.copy(.22f),Color.White.copy(if (dark) .22f else .66f)))
    val warn = if (monochrome) ink else shade(0xFF884300, 0xFFFFCA84)
    val primary = if (monochrome) ink else if (sunset) Color(0xFFA52051) else if (winter) Color(0xFF3355C6) else Color(0xFF085AC8)
    val onPrimary = if (monochrome && dark) Color.Black else Color.White
    val secondary = lerp(tint,accent,if (dark) .14f else .085f).copy(.85f)
    val previewInk = ink.toArgb()
    fun accentArgb(): Int = accent.toArgb()
    fun subArgb(): Int = sub.toArgb()
}

private val LocalPalette = staticCompositionLocalOf { Palette(false) }
internal val colors @Composable get() = LocalPalette.current
internal val LocalGlassBackground = staticCompositionLocalOf<Backdrop> { error("Missing glass background") }

@Composable
internal fun Label(text: String, size: Int = 15, color: Color = colors.ink, bold: Boolean = false,
                   modifier: Modifier = Modifier, center: Boolean = false) {
    BasicText(text, modifier, style = TextStyle(color, size.sp,
        if (bold && size >= 20) FontWeight.Bold else if (bold) FontWeight.SemiBold else FontWeight.Normal,
        lineHeight = (size * 1.38f).sp, textAlign = if (center) TextAlign.Center else TextAlign.Start))
}

@Composable
internal fun Note(text: String, modifier: Modifier = Modifier) =
    Label(text, 13, colors.sub, modifier = modifier)

@Composable
internal fun Section(text: String) =
    Label(text, 18, bold = true, modifier = Modifier.padding(start = 5.dp, top = 9.dp).semantics { heading() })

@Composable
internal fun Divider() {
    Spacer(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(0.7.dp).background(colors.sub.copy(.16f)))
}

internal val glassCardRadius = 25.dp

@Composable
internal fun GlassCard(modifier: Modifier = Modifier, opacity: Float = .68f,
                       radius: Dp = glassCardRadius,
                       exportedBackdrop: LayerBackdrop? = null,
                       content: @Composable ColumnScope.() -> Unit) {
    val palette = colors
    val shape = RoundedCornerShape(radius)
    val surface = remember(palette,opacity) {
        val alpha = if (palette.reduced) .94f else opacity
        Brush.linearGradient(0f to palette.tint.copy((alpha+.19f).coerceAtMost(1f)),
            .42f to palette.tint.copy(alpha), .83f to palette.tint.copy((alpha-.12f).coerceAtLeast(0f)),
            1f to palette.tint.copy((alpha+.05f).coerceAtMost(1f)))
    }
    val card = modifier.fillMaxWidth().border(1.dp,palette.rim,shape)
    if (palette.reduced) {
        Column(card.clip(shape).background(surface),content = content)
        return
    }
    Column(card.drawBackdrop(
        backdrop = LocalGlassBackground.current, shape = { shape },
        exportedBackdrop = exportedBackdrop,
        effects = {
            blur(5.dp.toPx())
            lens(9.dp.toPx(), 11.dp.toPx(), depthEffect = false, chromaticAberration = false)
        },
        highlight = { Highlight.Default.copy(alpha = if (palette.dark) .52f else .79f) },
        shadow = { Shadow(radius = 6.dp, color = palette.shadow) },
        innerShadow = { null },
        onDrawSurface = { drawRect(surface) }
    ), content = content)
}

@Composable
internal fun Action(text: String, modifier: Modifier = Modifier, primary: Boolean = false,
                    enabled: Boolean = true, onClick: () -> Unit) {
    val stepper = text == "+" || text == "−"
    LiquidButton(onClick, LocalGlassBackground.current, modifier.alpha(if (enabled) 1f else .45f),
        reduced = colors.reduced || stepper,
        enabled = enabled, surfaceColor = if (primary) colors.primary else colors.secondary) {
        Label(text, if (stepper) 21 else 14, if (primary) colors.onPrimary else colors.accent, true, center = true)
    }
}

@Composable
internal fun Setting(title: String, detail: String, checked: Boolean, enabled: Boolean = true,
                     change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().alpha(if (enabled) 1f else .56f)
        .toggleable(checked, interactionSource = null, indication = null,
            enabled = enabled, role = Role.Switch, onValueChange = change)
        .padding(18.dp, 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 15.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(title, 16, bold = true)
            if (detail.isNotEmpty()) Note(detail)
        }
        LiquidToggle({ checked }, change, LocalGlassBackground.current, Modifier.clearAndSetSemantics {}, enabled,
            monochrome = colors.monochrome, accentColor = if (colors.dark) colors.accent else colors.primary,
            reduced = colors.reduced)
    }
}

internal enum class Art { Adjust, Icons, Phone, Info, Back, Reload, Clock, Size, Gap, Margin, Next, Check,
    Layers, Snow, Return, Notifications, Signal, Battery }

@Composable
internal fun Symbol(id: Art, tint: Color = colors.ink, side: Dp = 24.dp) {
    val stroke = remember { Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round) }
    Canvas(Modifier.size(side)) {
        scale(size.width / 24, pivot = Offset.Zero) {
            fun line(x: Int, y: Int, a: Int, b: Int, width: Float = 1.9f) =
                drawLine(tint, Offset(x.toFloat(), y.toFloat()), Offset(a.toFloat(), b.toFloat()), width, StrokeCap.Round)
            fun circle(x: Int, y: Int, r: Float) =
                drawCircle(tint, r, Offset(x.toFloat(), y.toFloat()), style = stroke)
            fun rect(x: Int, y: Int, w: Int, h: Int, r: Float = 2f) =
                drawRoundRect(tint, Offset(x.toFloat(), y.toFloat()), androidx.compose.ui.geometry.Size(w.toFloat(), h.toFloat()),
                    androidx.compose.ui.geometry.CornerRadius(r), style = stroke)
            when (id) {
                Art.Adjust -> {
                    line(4,5,4,10); line(4,16,4,20); circle(4,13,2.6f)
                    line(12,4,12,5); line(12,11,12,20); circle(12,8,2.6f)
                    line(20,5,20,12); line(20,18,20,20); circle(20,15,2.6f)
                }
                Art.Icons -> {
                    rect(3,3,7,7,2.5f); rect(3,14,7,7,2.5f); rect(14,14,7,7,2.5f)
                    drawPath(Path().apply {
                        moveTo(17f,1f); quadraticTo(18f,5f,22f,6f); quadraticTo(18f,7f,17f,11f)
                        quadraticTo(16f,7f,12f,6f); quadraticTo(16f,5f,17f,1f)
                    },tint)
                }
                Art.Layers -> {
                    line(2,8,12,3); line(12,3,22,8); line(2,8,12,13); line(12,13,22,8)
                    line(3,13,12,17); line(12,17,21,13); line(3,17,12,21); line(12,21,21,17)
                }
                Art.Snow -> {
                    line(12,2,12,22); line(3,7,21,17); line(3,17,21,7)
                    line(9,4,12,7); line(12,7,15,4); line(9,20,12,17); line(12,17,15,20)
                    line(4,11,8,10); line(8,10,7,6); line(17,18,16,14); line(16,14,20,13)
                    line(4,13,8,14); line(8,14,7,18); line(17,6,16,10); line(16,10,20,11)
                }
                Art.Return -> {
                    line(9,4,3,10,2.5f); line(3,10,9,16,2.5f)
                    drawPath(Path().apply { moveTo(3f,10f); lineTo(14f,10f); quadraticTo(21f,10f,21f,18f) },
                        tint,style = Stroke(2.5f,cap = StrokeCap.Round))
                }
                Art.Phone -> { rect(5,2,14,20,4f); line(9,19,15,19,2.2f); line(11,5,13,5) }
                Art.Clock -> {
                    drawCircle(tint.copy(alpha = .19f),9.5f,Offset(12f,12f))
                    circle(12,12,9.5f); line(12,6,12,12,2.2f); line(12,12,16,14,2.2f)
                    drawCircle(tint,1.45f,Offset(12f,12f))
                }
                Art.Notifications -> {
                    val bell = Path().apply {
                        moveTo(4f,17f)
                        cubicTo(8f,12f,3f,4f,12f,4f)
                        cubicTo(21f,4f,16f,12f,20f,17f)
                        close()
                    }
                    drawPath(bell,tint.copy(alpha = .32f))
                    drawPath(bell,tint,style = stroke)
                    line(12,2,12,4)
                    drawArc(tint,15f,150f,false,Offset(9.5f,16.5f),androidx.compose.ui.geometry.Size(5f,5f),style = stroke)
                }
                Art.Signal -> repeat(4) { i ->
                    drawLine(tint,Offset(4.5f + 5*i,19f),Offset(4.5f + 5*i,16f - 4*i),3.5f,StrokeCap.Round)
                }
                Art.Battery -> {
                    rect(2,6,17,12,3f); line(22,10,22,14)
                    drawRoundRect(tint,Offset(4.5f,8.5f),androidx.compose.ui.geometry.Size(9f,7f),androidx.compose.ui.geometry.CornerRadius(1.5f))
                }
                Art.Info -> { circle(12,12,9.5f); line(12,11,12,17); drawCircle(tint,1.3f,Offset(12f,7f)) }
                Art.Reload -> {
                    drawArc(tint, 9f, 317f, false, Offset(4f,4f), androidx.compose.ui.geometry.Size(16f,16f), style = stroke)
                    line(19,2,19,8); line(13,8,19,8)
                }
                Art.Size -> {
                    rect(3,11,10,10,3f); line(13,11,21,3); line(15,3,21,3); line(21,3,21,9)
                    line(3,6,3,3); line(3,3,6,3); line(18,21,21,21); line(21,21,21,18)
                }
                Art.Gap -> { line(2,5,2,19); line(22,5,22,19); line(6,12,18,12); line(6,12,9,9); line(6,12,9,15); line(18,12,15,9); line(18,12,15,15) }
                Art.Margin -> {
                    line(3,8,3,4); line(3,4,7,4); line(17,4,21,4); line(21,4,21,8)
                    line(3,16,3,20); line(3,20,7,20); line(17,20,21,20); line(21,20,21,16)
                    rect(7,8,10,8,2f)
                }
                Art.Next -> { line(9,6,15,12); line(15,12,9,18) }
                Art.Back -> { line(15,6,9,12); line(9,12,15,18) }
                Art.Check -> { line(4,12,10,18); line(10,18,21,6) }
            }
        }
    }
}

// Adapted from Kyant0's ProgressiveBlurContent. The mask fades before the first unobscured row.
private const val EDGE = """
uniform shader content;
uniform float height;
half4 main(float2 p) {
    float fade = 1.0 - smoothstep(height * 0.60, height, p.y);
    return content.eval(p) * fade;
}
"""

@Composable
private fun Screen.GlassWallpaper(wallpaper: LayerBackdrop) {
    val palette = appearance.palette
    Canvas(Modifier.fillMaxSize().then(if (palette.reduced) Modifier else Modifier.layerBackdrop(wallpaper))) {
        drawRect(palette.background)
        fun glow(x: Float, y: Float, radius: Float, light: Long, dark: Long) {
            val c = Color(if (night) dark else light)
            drawRect(Brush.radialGradient(listOf(c, c.copy(0f)),
                Offset(size.width*x, size.height*y), size.minDimension * radius))
        }
        when (palette.finish) {
            Finish.Winter -> {
                winterSky(palette.dark)
                return@Canvas
            }
            Finish.Graphite -> {
                glow(.03f,.02f,.9f,0xFFFFFFFF,0xFF373940)
                glow(.96f,.18f,.8f,0xFFC6C8D1,0xFF101115)
                glow(.1f,.8f,1f,0xFFDDE0E7,0xFF303238)
            }
            Finish.Sunset -> {
                glow(.1f,.03f,1f,0xFFFFE3AD,0xFF65322E)
                glow(.95f,.16f,.88f,0xFFFF91A6,0xFF702546)
                glow(.02f,.62f,.83f,0xFFF9BAE0,0xFF46164E)
                glow(.96f,1f,.96f,0xFFFFCAA6,0xFF65392E)
            }
            Finish.Ocean -> {
                glow(.05f,.08f,1f,0xFFABF6ED,0xFF0C4D56)
                glow(.95f,.15f,.84f,0xFF80B4FF,0xFF173E80)
                glow(0f,.53f,.96f,0xFFC6C9FF,0xFF302F69)
                glow(.96f,.94f,1f,0xFF91E7F6,0xFF084361)
            }
        }
        val w = size.width
        val h = size.height
        val edge = Color.White.copy(if (night) .12f else .46f)
        val band = Brush.linearGradient(listOf(palette.finish.start.copy(.23f),edge, palette.finish.end.copy(.15f)))
        for (y in listOf(.23f,.78f)) {
            val wave = Path().apply {
                moveTo(-w*.1f,h*(y+.1f))
                cubicTo(w*.35f,h*(y-.20f),w*.56f,h*(y+.14f),w*1.1f,h*(y-.18f))
                cubicTo(w*.76f,h*(y+.24f),w*.26f,h*(y-.1f),-w*.1f,h*(y+.16f))
                close()
            }
            drawPath(wave,band)
            drawPath(wave,edge,style = Stroke(1.dp.toPx()))
        }
    }
}

@Composable
internal fun TabPages(pager: PagerState, modifier: Modifier, enabled: Boolean, content: @Composable (Int) -> Unit) {
    HorizontalPager(state = pager, modifier = modifier,
        userScrollEnabled = enabled) { index ->
        content(index)
    }
}

@Composable
internal fun Screen.GlassTabs(pager: PagerState, covered: Boolean, tabs: @Composable (Backdrop) -> Unit,
                              content: @Composable (Int, LayerBackdrop) -> Unit) {
    val wallpaper = rememberLayerBackdrop()
    val pages = rememberLayerBackdrop()
    val bottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    CompositionLocalProvider(LocalPalette provides appearance.palette, LocalGlassBackground provides wallpaper) {
        Box(Modifier.fillMaxSize().then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)) {
            GlassWallpaper(wallpaper)
            if (!covered && !dialogs.busy()) WinterSnow(appearance)
            Box(Modifier.fillMaxSize().then(if (colors.reduced) Modifier else Modifier.layerBackdrop(pages))) {
                TabPages(pager, Modifier.fillMaxSize(), !covered && !dialogs.busy()) { index ->
                    content(index, wallpaper)
                }
            }
            Box(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(start = 16.dp, end = 16.dp, bottom = bottom + 12.dp).widthIn(max = 328.dp)) {
                tabs(rememberCombinedBackdrop(wallpaper,pages))
            }
            if (!covered) dialogs.Render(wallpaper)
        }
    }
}

@Composable
internal fun Screen.GlassPage(title: String, state: LazyListState, tabWallpaper: LayerBackdrop? = null,
                              pinned: (@Composable (Float) -> Unit)? = null,
                              onBack: (() -> Unit)? = null,
                              covered: Boolean = false,
                              content: LazyListScope.() -> Unit) {
    val palette = appearance.palette
    val wallpaper = tabWallpaper ?: rememberLayerBackdrop()
    val list = rememberLayerBackdrop()
    val page = if (tabWallpaper == null) list else rememberCombinedBackdrop(wallpaper, list)
    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    val threshold = with(LocalDensity.current) { 44.dp.toPx() }
    val progress = {
        if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / threshold).coerceIn(0f,1f)
    }
    CompositionLocalProvider(LocalPalette provides palette, LocalGlassBackground provides wallpaper) {
        Box(Modifier.fillMaxSize().then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().then(if (palette.reduced) Modifier else Modifier.layerBackdrop(list))) {
                    if (tabWallpaper == null) GlassWallpaper(wallpaper)
                    LazyColumn(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .widthIn(max = 640.dp).fillMaxSize(), state,
                        contentPadding = PaddingValues(16.dp, top + 77.dp, 16.dp, bottom + if (tabWallpaper == null) 24.dp else 88.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
                }
                val edge = Modifier.fillMaxWidth().height(top + if (pinned == null) 86.dp else 160.dp)
                    .graphicsLayer { alpha = progress() }
                if (palette.reduced) {
                    Box(edge.background(Brush.verticalGradient(0f to palette.tint,.74f to palette.tint,1f to Color.Transparent)))
                } else {
                    Box(edge.drawPlainBackdrop(page, { RectangleShape }, {
                        blur(8.dp.toPx())
                        runtimeShaderEffect("SignalScrollEdge", EDGE, "content") { setFloatUniform("height", size.height) }
                    }, onDrawSurface = {
                        drawRect(Brush.verticalGradient(0f to palette.tint.copy(.80f), .6f to palette.tint.copy(.55f), 1f to Color.Transparent))
                    }))
                }
                Row(Modifier.align(Alignment.TopCenter).padding(top = top)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .widthIn(max = 640.dp).fillMaxWidth().height(68.dp).padding(horizontal = 21.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (tabWallpaper == null) {
                        TopButton(Art.Back, stringResource(R.string.go_back), page, onBack ?: { finish() })
                        Spacer(Modifier.width(12.dp))
                    }
                    Label(title, if (tabWallpaper == null) 22 else 27, bold = true, modifier = Modifier.weight(1f).graphicsLayer {
                        transformOrigin = TransformOrigin(0f,.5f)
                        scaleX = 1f - .22f * progress()
                        scaleY = scaleX
                    }.semantics { heading() })
                    if (tabWallpaper != null) TopButton(Art.Reload, stringResource(R.string.restart_system), page) { restart() }
                }
                if (pinned != null) {
                    Box(Modifier.align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .widthIn(max = 640.dp).padding(horizontal = 16.dp).padding(top = top + 73.dp)) {
                        CompositionLocalProvider(LocalGlassBackground provides page) { pinned(if (palette.reduced) 1f else progress()) }
                    }
                }
            }
            if (tabWallpaper == null && !covered) dialogs.Render(wallpaper)
        }
    }
}

@Composable
private fun TopButton(icon: Art, label: String, layer: Backdrop, action: () -> Unit) {
    LiquidButton(action, layer, Modifier.size(48.dp).semantics { contentDescription = label },
        reduced = colors.reduced, surfaceColor = colors.tint.copy(if (colors.reduced) .94f else .52f)) { Symbol(icon) }
}

internal class GlassDialogs {
    private var body by mutableStateOf<(@Composable () -> Unit)?>(null)
    fun busy() = body != null
    fun close() { body = null }
    fun show(content: @Composable () -> Unit) { body = content }
    fun confirm(title: String, text: String, action: String, run: Runnable, extra: View?) {
        show {
            Sheet(title, footer = { Actions(action) { close(); run.run() } }) {
                if (text.isNotBlank()) Label(text, 15, colors.sub)
                if (extra != null) AndroidView({ extra }, Modifier.fillMaxWidth()
                    .heightIn(max = 224.dp)
                    .background(colors.sub.copy(.055f),RoundedCornerShape(15.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 11.dp))
            }
        }
    }
    fun confirm(title: String, action: String, run: Runnable, header: View?, extra: View?) {
        show {
            Sheet(title, footer = { Actions(action) { close(); run.run() } }) {
                if (header != null) AndroidView({ header }, Modifier.fillMaxWidth())
                if (extra != null) AndroidView({ extra }, Modifier.fillMaxWidth()
                    .heightIn(max = 224.dp)
                    .background(colors.sub.copy(.055f),RoundedCornerShape(15.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 11.dp))
            }
        }
    }

    @Composable
    fun Actions(title: String, enabled: Boolean = true, onClick: () -> Unit) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Action(stringResource(R.string.cancel_changes), Modifier.weight(1f)) { close() }
            Action(title, Modifier.weight(1.4f), true, enabled, onClick)
        }
    }

    @Composable
    fun Sheet(title: String, header: @Composable () -> Unit = {}, footer: @Composable () -> Unit = {},
              content: @Composable ColumnScope.() -> Unit) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Label(title, 19, bold = true)
            header()
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp), content = content)
            footer()
        }
    }

    @Composable
    fun Render(backdrop: Backdrop) {
        val current = body ?: return
        BackHandler { close() }
        // Controls only sample the opaque dialog surface. Never refract the screen behind it.
        val tint = colors.tint
        val surface = rememberBackdrop(backdrop) { paint ->
            paint()
            drawRect(tint.copy(.86f))
        }
        val pane = stringResource(R.string.settings_pane)
        Box(Modifier.fillMaxSize(),contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(.32f)).clickable(null, null) { close() })
            CompositionLocalProvider(LocalGlassBackground provides surface) {
                GlassCard(Modifier.safeDrawingPadding().imePadding().padding(12.dp).widthIn(max = 416.dp).clickable(null, null) {}
                    .semantics { paneTitle = pane }, .58f) {
                    key(current) { current() }
                }
            }
        }
    }
}
