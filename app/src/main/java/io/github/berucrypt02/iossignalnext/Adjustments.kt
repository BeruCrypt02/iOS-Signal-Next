package io.github.berucrypt02.iossignalnext

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.catalog.components.*
import io.github.berucrypt02.iossignalnext.Tuning.Option
import io.github.berucrypt02.iossignalnext.Tuning.Option.*
import kotlin.math.roundToInt

private class Group(val name: Int, val icon: Art, val color: Long, val hint: Int, vararg val options: Option)
private val groups = listOf(
    Group(R.string.clock_group,Art.Clock,0xFF2864D9,R.string.clock_hint,SIZE,WEIGHT,TOP,BOTTOM,LEFT,RIGHT),
    Group(R.string.size_group,Art.Size,0xFF7552C6,R.string.size_hint,ALL,SIGNAL,RAT,WIFI,BATTERY),
    Group(R.string.spacing_group,Art.Gap,0xFF007C78,R.string.spacing_hint,SIGNAL_WIFI,WIFI_BATTERY,SIGNAL_RAT,RAT_BATTERY),
    Group(R.string.margins_group,Art.Margin,0xFFC95324,R.string.margins_hint,ICON_TOP,ICON_BOTTOM,ICON_LEFT,ICON_RIGHT)
)

@Composable
internal fun Entry(title: String, value: String, icon: Art? = null, color: Color = colors.accent,
                   enabled: Boolean = true, modifier: Modifier = Modifier, click: () -> Unit) {
    Row(modifier.fillMaxWidth().clickable(role = Role.Button, enabled = enabled, onClick = click)
        .alpha(if (enabled) 1f else .6f).padding(16.dp,13.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)) {
        if (icon != null) {
            val palette = colors
            val gloss = remember(palette,color) {
                val base = when (palette.finish) {
                    Finish.Winter -> lerp(color,palette.primary,.24f)
                    Finish.Graphite -> palette.ink
                    Finish.Sunset -> lerp(color,palette.primary,.62f)
                    Finish.Ocean -> color
                }
                Brush.linearGradient(0f to lerp(base,Color.White,.4f),.44f to base,
                    .9f to lerp(base,Color.Black,.15f),1f to lerp(base,Color.White,.15f))
            }
            val shape = RoundedCornerShape(13.dp)
            Box(Modifier.size(42.dp).clip(shape).background(gloss).border(1.dp,palette.rim,shape),Alignment.Center) {
                Spacer(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(20.dp)
                    .background(Color.White.copy(.13f),RoundedCornerShape(bottomEnd = 18.dp)))
                Symbol(icon,palette.onPrimary,24.dp)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Label(title,16,bold = true)
            if (value.isNotBlank()) Note(value)
        }
        Symbol(Art.Next,colors.sub,16.dp)
    }
}

internal fun LazyListScope.layoutItems(panel: Panel) {
    item { Section(stringResource(R.string.layout_heading)) }
    item {
        GlassCard {
            groups.forEachIndexed { i, group ->
                if (i > 0) Divider()
                val count = group.options.count { panel.tuning.get(it) != it.initial }
                Entry(stringResource(group.name), if (count == 0) stringResource(R.string.default_value) else stringResource(R.string.adjusted_count,count), group.icon, Color(group.color)) {
                    panel.editLayout(group)
                }
            }
        }
    }
}

private fun Panel.editLayout(group: Group) = dialogs.show {
    var draft by remember { mutableStateOf(tuning) }
    dialogs.Sheet(stringResource(group.name),header = {
        StatusPreview(draft,true,Modifier.background(colors.sub.copy(.09f),RoundedCornerShape(17.dp)))
    },footer = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action(stringResource(R.string.reset_group),Modifier.weight(1f)) {
                draft = Tuning().apply { read { if (it in group.options) it.initial else draft.get(it) } }
            }
            Action(stringResource(R.string.cancel_changes),Modifier.weight(1f)) { dialogs.close() }
            Action(stringResource(R.string.apply_changes),Modifier.weight(1f),true,connected) {
                val sizeChanged = SIZE in group.options && draft.get(SIZE) != tuning.get(SIZE)
                if (save { group.options.filter { draft.get(it) != tuning.get(it) }.forEach { putInt(it.key,draft.get(it)) } }) {
                    dialogs.close()
                    if (sizeChanged) toast(getString(R.string.clock_saved))
                }
            }
        }
    }) {
        Note(stringResource(group.hint))
        if (!connected) Label(stringResource(R.string.apply_requires_scope),13,colors.warn)
        group.options.forEach { option ->
            val n = draft.get(option)
            val step = if (option in listOf(TOP,BOTTOM,LEFT,RIGHT)) 10 else 1
            AdjustSlider(option.title,option.display(n),n,option.min,option.max,step,{ next ->
                draft = Tuning().apply { read(draft::get); set(option,next) }

            })
        }
    }
}

@Composable
internal fun AdjustSlider(title: String, display: String, value: Int, min: Int, max: Int, step: Int,
                          change: (Int) -> Unit, finished: () -> Unit = {}) {
    val range = min.toFloat()..max.toFloat()
    fun snap(n: Float) = (min + ((n-min)/step).roundToInt()*step).coerceIn(min,max)
    val decrease = stringResource(R.string.decrease_value,title)
    val increase = stringResource(R.string.increase_value,title)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(title,15,bold = true,modifier = Modifier.weight(1f))
            Label(display,14,colors.accent,true,Modifier.background(colors.accent.copy(.08f),CircleShape).padding(10.dp,3.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Action("−",Modifier.size(48.dp).semantics { contentDescription = decrease }) {
                change((value-step).coerceAtLeast(min)); finished()
            }
            LiquidSlider({ value.toFloat() },{ change(snap(it)) },range,.01f,LocalGlassBackground.current,
                Modifier.weight(1f).height(49.dp).semantics {
                    contentDescription = title
                    stateDescription = display
                    progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(),range,(max-min)/step-1)
                    setProgress { change(snap(it)); finished(); true }
                },finished, monochrome = colors.monochrome, accentColor = colors.accent)
            Action("+",Modifier.size(48.dp).semantics { contentDescription = increase }) {
                change((value+step).coerceAtMost(max)); finished()
            }
        }
    }
}
