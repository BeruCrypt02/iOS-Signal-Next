package io.github.berucrypt02.iossignalnext

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.catalog.components.*
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.os.Build
import android.os.Bundle
import android.widget.ImageView
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.text.style.TextAlign

internal fun LazyListScope.aboutItems(panel: Panel) {
    item {
        GlassCard {
            Column(Modifier.padding(21.dp),horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val monochrome = colors.monochrome
                AndroidView({ ImageView(it).apply { setImageResource(R.mipmap.launcher) } },Modifier.size(70.dp)) {
                    if (monochrome) it.colorFilter = android.graphics.ColorMatrixColorFilter(
                        android.graphics.ColorMatrix().apply { setSaturation(0f) })
                    else it.clearColorFilter()
                }
                Label(panel.getString(R.string.title),22,bold = true,center = true)
                Label(stringResource(R.string.module_version,BuildConfig.VERSION_NAME),14,colors.accent,true)
                Label(panel.getString(R.string.about_intro),14,colors.sub,center = true)
                Divider()
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.open_github)) {
                    panel.openWebLink(Releases.PROJECT_URL)
                }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label(stringResource(R.string.edition_credits),14,colors.sub,modifier = Modifier.weight(1f))
                    Label(stringResource(R.string.edition_author),15,colors.accent,bold = true)
                }
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.open_releases)) {
                    panel.openWebLink(Releases.WEB)
                }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label(stringResource(R.string.releases),14,colors.sub)
                    androidx.compose.foundation.text.BasicText(stringResource(R.string.project_link),
                        Modifier.weight(1f), style = androidx.compose.ui.text.TextStyle(
                            colors.accent,13.sp,textAlign = TextAlign.End))
                    Symbol(Art.Next,colors.accent,16.dp)
                }
                Action(stringResource(R.string.check_updates),Modifier.fillMaxWidth(),true) { panel.checkRelease(true) }
            }
        }
    }
    item(key = "appearanceTitle", contentType = "heading") { Section(stringResource(R.string.appearance)) }
    item(key = "appearance", contentType = "settings") {
        GlassCard {
            val appearance = panel.appearance
            BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup().padding(6.dp)) {
                val columns = if (maxWidth < 288.dp * LocalDensity.current.fontScale) 2 else 4
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Finish.entries.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { finish ->
                                FinishChoice(finish,Modifier.weight(1f)) { appearance.select(finish) }
                            }
                        }
                    }
                }
            }
            if (colors.winter) {
                Divider()
                Setting(stringResource(R.string.snow_label),stringResource(R.string.snow_hint),
                    appearance.snow,!colors.reduced,appearance::snowfall)
            }
            Divider()
            Setting(stringResource(R.string.reduce_effects),stringResource(R.string.reduce_hint),
                colors.reduced,change = appearance::reduceEffects)
        }
    }
    item { Section(stringResource(R.string.environment)) }
    item {
        GlassCard {
            SelectionContainer {
                Column {
                    val framework = remember(panel.connected) { panel.framework() }
                    listOf(stringResource(R.string.model_name) to panel.modelName,stringResource(R.string.build_name) to Build.DISPLAY,
                        "Android" to panel.androidVersion(),stringResource(R.string.system_ui) to remember { panel.systemVersion() },
                        stringResource(R.string.framework_name) to framework).forEachIndexed { i,(title, value) ->
                        if (i > 0) Divider()
                        Row(Modifier.padding(17.dp,14.dp),verticalAlignment = Alignment.CenterVertically) {
                            Label(title,14,colors.sub,modifier = Modifier.weight(.38f).padding(end = 10.dp))
                            androidx.compose.foundation.text.BasicText(value,Modifier.weight(.62f),
                                style = androidx.compose.ui.text.TextStyle(colors.ink,14.sp,textAlign = TextAlign.End))
                        }
                    }
                }
            }
        }
    }
    item { Action(stringResource(R.string.diagnostics),Modifier.fillMaxWidth()) { panel.diagnostics() } }
}

@Composable
private fun FinishChoice(finish: Finish, modifier: Modifier, select: () -> Unit) {
    val selected = colors.finish == finish
    val gradient = remember(finish) { Brush.linearGradient(listOf(finish.start,finish.end)) }
    Column(modifier.clip(RoundedCornerShape(19.dp))
        .background(if (selected) colors.accent.copy(.11f) else Color.Transparent)
        .selectable(selected, role = Role.RadioButton, onClick = select).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(36.dp).background(gradient,CircleShape).border(1.dp,colors.rim,CircleShape),
            contentAlignment = Alignment.Center) {
            if (selected) Symbol(Art.Check,Color.White,20.dp)
            else if (finish == Finish.Winter) Symbol(Art.Snow,Color.White,22.dp)
        }
        Label(stringResource(finish.label),13,if (selected) colors.accent else colors.ink,selected,center = true)
    }
}

internal class Details : Screen() {
    private var autoCheck by mutableStateOf(false)
    private var feedback by mutableStateOf("")
    private var warning by mutableStateOf(false)
    private var report by mutableStateOf("")
    private var stamp by mutableStateOf("")
    private var busy by mutableStateOf(false)
    private var exportText: String? = null
    private var exportStamp = 0L
    private enum class Format { TXT, DIAGNOSTIC, FULL }
    private var format = Format.TXT
    private var original by mutableStateOf<Uri?>(null)
    private val pickLog = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        original = uri?.takeIf { it.scheme == "content" }
    }
    private val export = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val pack = format
        val source = if (pack == Format.TXT) null else original.also { original = null }
        val text = exportText ?: return@registerForActivityResult
        exportText = null
        val uri = result.data?.data ?: return@registerForActivityResult
        if (result.resultCode != RESULT_OK || uri.scheme != "content") return@registerForActivityResult
        if (uri == source) {
            toast(getString(R.string.export_same_file))
            return@registerForActivityResult
        }
        Thread({
            val message = try {
                requireNotNull(contentResolver.openOutputStream(uri,"wt")).use {
                    if (pack == Format.TXT) {
                        it.write(text.toByteArray())
                        getString(R.string.report_exported)
                    } else {
                        val attachment = source?.let { file ->
                            DiagnosticArchive.Attachment { requireNotNull(contentResolver.openInputStream(file)) }
                        }
                        Survey.archive(this,text,it,pack == Format.FULL,attachment)
                    }
                }
            } catch (e: Exception) {
                ModuleLog.error("Export report",e)
                getString(R.string.export_failed)
            }
            runOnUiThread { toast(message) }
        },"ReportExport").start()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        // Keep large reports out of the activity state Binder transaction.
        exportStamp = state?.getLong("exportStamp") ?: 0L
        if (exportStamp != 0L && exportStamp == local.getLong("last",0L)) {
            refreshPage()
            exportText = report
        } else if (exportStamp != 0L) toast(getString(R.string.export_outdated))
        format = Format.entries.getOrNull(state?.getInt("format") ?: 0) ?: Format.TXT
        original = state?.getParcelable("original",Uri::class.java)
        autoCheck = autoEnabled()
        feedback = if (autoCheck) getString(R.string.checking_status) else getString(R.string.auto_disabled)
        setContent {
            val file = original
            var fileName by remember(file) { mutableStateOf("") }
            LaunchedEffect(file) {
                if (file == null) return@LaunchedEffect
                val name = withContext(Dispatchers.IO) {
                    runCatching {
                        contentResolver.query(file,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                            if (it.moveToFirst()) it.getString(0) else null
                        }
                    }.getOrNull().orEmpty()
                }
                if (name.substringAfterLast('.',"").lowercase() in listOf("log","txt","zip")) {
                    fileName = name.take(200)
                } else {
                    original = null
                    toast(getString(R.string.invalid_log))
                }
            }
            GlassPage(stringResource(R.string.diagnostics),rememberLazyListState()) {
                item {
                    GlassCard {
                        Setting(stringResource(R.string.auto_diagnostics),stringResource(R.string.auto_help),autoCheck) {
                            autoCheck = it
                            local.edit().putBoolean("auto",it).apply()
                            warning = false
                            feedback = if (it) getString(R.string.checking_status) else getString(R.string.auto_disabled)
                            if (it) scheduleCheck()
                        }
                        Column(Modifier.padding(start = 16.dp,end = 16.dp,bottom = 16.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Action(stringResource(R.string.collect_now),Modifier.fillMaxWidth(),true) { probe(MANUAL) }
                            Note(stringResource(R.string.collect_help))
                            Label(feedback,14,if (warning) colors.warn else colors.accent)
                        }
                    }
                }
                item {
                    GlassCard {
                        Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Label(stringResource(R.string.local_report),18,bold = true)
                            Note(stamp)
                            val ready = report.isNotEmpty() && !busy
                            val zipReady = ready && (file == null || fileName.isNotEmpty())
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Action(stringResource(R.string.export_txt),Modifier.weight(1.35f),enabled = ready) { save(Format.TXT) }
                                Action(stringResource(R.string.copy_text),Modifier.weight(1f),enabled = ready) {
                                    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(getString(R.string.clipboard_title),report))
                                    toast(getString(R.string.report_copied))
                                }
                                Action(stringResource(R.string.clear_report),Modifier.weight(1f),enabled = true) {
                                    confirm(getString(R.string.clear_title),getString(R.string.clear_body),getString(R.string.clear_report)) {
                                        local.edit().remove("report").remove("stamp").remove("survey").remove("result").remove("last").remove("appCrash").apply()
                                        original = null
                                        runCatching { StartupReceiver.clear(this@Details) }
                                            .onFailure { toast(getString(R.string.clear_start_failed)) }
                                        ModuleLog.clear()
                                        runCatching {
                                            val channel = requireNotNull(service).getRemotePreferences(Protocol.CHANNEL)
                                            channel.edit().putString("clearLogs",java.util.UUID.randomUUID().toString()).apply()
                                        }.onFailure { toast(getString(R.string.clear_remote_failed)) }
                                        refreshPage()
                                    }
                                }
                            }
                            Action(stringResource(R.string.export_zip),Modifier.fillMaxWidth(),true,enabled = zipReady) { save(Format.DIAGNOSTIC) }
                            Note(stringResource(R.string.zip_contents))
                            Action(stringResource(R.string.export_full),Modifier.fillMaxWidth(),enabled = zipReady) {
                                confirm(getString(R.string.export_full_title),getString(R.string.export_full_body,Survey.size(this@Details)),getString(R.string.choose_target)) { save(Format.FULL) }
                            }
                            Action(if (original == null) stringResource(R.string.attach_log) else stringResource(R.string.detach_log),Modifier.fillMaxWidth(),enabled = ready) {
                                if (original != null) original = null
                                else confirm(getString(R.string.attach_title),getString(R.string.attach_body),getString(R.string.choose_log)) {
                                    try {
                                        pickLog.launch(arrayOf("text/plain","application/zip","application/x-zip-compressed","application/octet-stream","application/x-log"))
                                    } catch (e: android.content.ActivityNotFoundException) { toast(getString(R.string.picker_missing)) }
                                }
                            }
                            if (file != null) Note(if (fileName.isEmpty()) stringResource(R.string.checking_file) else stringResource(R.string.attached_file,fileName))
                            Note(stringResource(R.string.report_privacy))
                            if (report.isEmpty()) Note(stringResource(R.string.collect_empty))
                        }
                    }
                }
                items(sections) { part ->
                    GlassCard {
                        Column(Modifier.padding(16.dp)) {
                            SelectionContainer { Label(part,13) }
                        }
                    }
                }
            }
        }
    }

    override fun onCollecting() { feedback = getString(R.string.reading_system_ui) }
    override fun onResult(ok: Boolean, result: String) {
        warning = !ok
        feedback = result
        refreshPage()
    }
    private var sections by mutableStateOf<List<String>>(emptyList())
    override fun refreshPage() {
        val value = local.getString("report","").orEmpty()
        busy = value.isNotEmpty() && !local.contains("survey")
        stamp = if (value.isEmpty()) getString(R.string.no_report) else local.getString("stamp","").orEmpty() + if (busy) "  ·  " + getString(R.string.scanning_interfaces) else ""
        val next = if (value.isEmpty()) "" else value+"\n\n"+local.getString("survey","")
        if (report != next) {
            report = next
            sections = next.split("\n\n").filter { it.isNotBlank() }.flatMap { block ->
                block.lines().chunked(24).map { it.joinToString("\n") }
            }
        }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (exportText != null) outState.putLong("exportStamp",exportStamp)
        outState.putInt("format",format.ordinal)
        outState.putParcelable("original",original)
    }
    private fun save(pack: Format) {
        exportText = report
        exportStamp = local.getLong("last",0L)
        format = pack
        val suffix = when (pack) {
            Format.TXT -> ".txt"
            Format.DIAGNOSTIC -> "-diagnostics.zip"
            Format.FULL -> "-full.zip"
        }
        try {
            export.launch(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(android.content.Intent.CATEGORY_OPENABLE)
                .setType(if (pack == Format.TXT) "text/plain" else "application/zip")
                .putExtra(android.content.Intent.EXTRA_TITLE,"iOS-Signal-Next-"+System.currentTimeMillis()+suffix))
        } catch (e: android.content.ActivityNotFoundException) { exportText = null; ModuleLog.error("Open export picker",e); toast(getString(R.string.copy_instead)) }
    }
}
