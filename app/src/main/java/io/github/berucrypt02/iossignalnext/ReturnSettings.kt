package io.github.berucrypt02.iossignalnext

import android.content.SharedPreferences
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.berucrypt02.iossignalnext.ReturnPolicy.Option
import kotlin.math.roundToInt

internal class ReturnSettings {
    private val values = mutableStateMapOf<Option,Int>()
    private var names by mutableStateOf("")
    private var excluded by mutableStateOf("")

    fun read(prefs: SharedPreferences?) {
        for (opt in Option.entries) values[opt] = opt.limit(prefs?.getInt(opt.key,opt.initial) ?: opt.initial)
        names = prefs?.getString(ReturnPolicy.ALIASES,"").orEmpty()
        excluded = prefs?.getString(ReturnPolicy.BLOCKED,"").orEmpty()
    }

    fun items(list: LazyListScope, panel: Panel, fonts: StatusFonts, apple: Boolean) = with(list) {
        item {
            GlassCard {
                Sample(fonts,apple,panel.tuning.dp(Tuning.Option.LEFT))
                Divider()
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (opt in Option.entries) {
                        val n = values[opt] ?: opt.initial
                        val (title,display) = when (opt) {
                            Option.SIZE -> R.string.back_name_size to "$n dp"
                            Option.WEIGHT -> R.string.back_name_weight to "$n"
                            Option.ARROW -> R.string.back_arrow_size to "$n%"
                            Option.LEFT -> R.string.back_margin to "${n / 10}.${n % 10} dp"
                            Option.GAP -> R.string.back_gap to "$n dp"
                            Option.OFFSET -> R.string.back_offset to "$n dp"
                            Option.DURATION -> R.string.back_duration to if (n == 0) stringResource(R.string.option_off) else "$n ms"
                            Option.TIMEOUT -> R.string.back_timeout to if (n == 0) stringResource(R.string.back_never) else stringResource(R.string.back_seconds,n)
                        }
                        AdjustSlider(stringResource(title),display,n,opt.min,opt.max,if (opt == Option.DURATION) 20 else 1,
                            { values[opt] = it }, {
                                val value = values.getValue(opt)
                                if (panel.connected) panel.save { putInt(opt.key,value) }
                            })
                    }
                    Action(stringResource(R.string.reset_back),Modifier.fillMaxWidth()) {
                        if (panel.connected) panel.save { Option.entries.forEach { remove(it.key) } }
                        else Option.entries.forEach { values[it] = it.initial }
                    }
                }
            }
        }
        item {
            GlassCard {
                Entry(stringResource(R.string.app_aliases),count(names)) { editNames(panel) }
                Divider()
                Entry(stringResource(R.string.app_blocklist),count(excluded)) {
                    panel.dialogs.show {
                        AppBlocklist(panel,excluded) { value ->
                            if (!panel.connected) excluded = value
                            else if (!panel.save { putString(ReturnPolicy.BLOCKED,value) }) return@AppBlocklist
                            panel.dialogs.close()
                        }
                    }
                }
            }
        }
        item { Note(stringResource(R.string.back_conditions),Modifier.padding(horizontal = 12.dp)) }
    }

    @Composable
    private fun count(text: String) = text.lineSequence().count { it.isNotBlank() }.let {
        if (it == 0) stringResource(R.string.rules_none) else stringResource(R.string.rules_count,it)
    }
    private fun editNames(panel: Panel) = panel.dialogs.show {
        var input by remember { mutableStateOf(names) }
        val valid = input.lineSequence().all {
            it.isBlank() || ('=' in it && it.substringBefore('=').isNotBlank() && it.substringAfter('=').isNotBlank())
        }
        panel.dialogs.Sheet(stringResource(R.string.app_aliases),footer = {
            panel.dialogs.Actions(stringResource(if (panel.connected) R.string.save_changes else R.string.preview_changes),valid) {
                val value = input.trim()
                if (!panel.connected) names = value
                else if (!panel.save { putString(ReturnPolicy.ALIASES,value) }) return@Actions
                panel.dialogs.close()
            }
        }) {
            Note(stringResource(R.string.alias_format))
            Field(stringResource(R.string.alias_example),input,2048,7) { input = it }
            if (!valid) Note(stringResource(R.string.alias_error))
        }
    }

    @Composable
    private fun Sample(fonts: StatusFonts, apple: Boolean, clockLeftDp: Float) {
        val host = LocalView.current
        val ink = colors.ink.toArgb()
        val mark = remember { ReturnMark() }
        val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF,600,false)
        } }
        var show by remember { mutableStateOf(true) }
        val options = Option.entries.map { values[it] ?: it.initial }.toIntArray()
        val progress by animateFloatAsState(if (show) 1f else 0f,
            tween(options[Option.DURATION.ordinal],easing = CubicBezierEasing(.22f,.75f,.24f,1f)))
        Column(Modifier.fillMaxWidth().clickable { show = !show }.padding(16.dp)) {
            Note(stringResource(R.string.back_preview))
            Canvas(Modifier.fillMaxWidth().height(54.dp)) {
                paint.color = ink
                paint.textSize = 17.dp.toPx()
                drawIntoCanvas {
                    val canvas = it.nativeCanvas
                    for ((index,name) in listOf("WeChat","Safari").withIndex()) {
                        val x = index*size.width/2
                        val y = size.height/2
                        val left = (2+options[Option.LEFT.ordinal]/10f).dp.roundToPx()
                        val room = ReturnPolicy.promptWidth((size.width/2-6.dp.toPx()).toInt(),
                            paint.measureText("9:41").roundToInt(),left,0)
                        mark.style(host,fonts,apple,options)
                        val w = (mark.measure(name,room,density,options[Option.GAP.ordinal])*progress).roundToInt()
                        mark.draw(canvas,x+left,y,paint.textSize,ink,w,progress)
                        val digits = ReturnPolicy.clockLeft((16+clockLeftDp).dp.roundToPx(),ReturnPolicy.overlap(left,w),0)
                        canvas.drawText("9:41",x+digits,y-(paint.ascent()+paint.descent())/2,paint)
                    }
                }
            }
        }
    }
}
