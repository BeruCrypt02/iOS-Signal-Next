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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.catalog.components.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import io.github.berucrypt02.iossignalnext.Presets.*
import kotlinx.coroutines.launch

internal fun LazyListScope.presetItems(panel: Panel, scroll: LazyListState) {
    val data = panel.catalog
    val revision = panel.catalogVersion
    val tab = data.tab
    val idle = !data.uploading && !data.fetching
    fun hint(text: String) = item { Note(text,Modifier.padding(horizontal = 10.dp)) }
    fun section(title: String, list: List<Preset>, source: String) {
        if (list.isEmpty()) return
        if (title.isNotEmpty()) item { Section(title) }
        items(list) { preset -> panel.PresetCard(preset,source,revision) }
    }
    item {
        val scope = rememberCoroutineScope()
        GlassCard {
            Row(Modifier.padding(17.dp,16.dp), verticalAlignment = Alignment.CenterVertically) {
                Symbol(Art.Phone,colors.accent)
                Label(panel.modelName,17,bold = true,modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                Note("${data.dpi()} dpi")
            }
            Row(Modifier.padding(start = 9.dp,end = 9.dp,bottom = 9.dp),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val tabs = listOf(R.string.preset_featured to 1f,R.string.preset_community to 1.3f,R.string.preset_mine to .7f)
                tabs.forEachIndexed { i, (title, weight) ->
                    Action(panel.getString(title),Modifier.weight(weight).semantics { selected = tab == i },tab == i) {
                        data.select(i)
                        scope.launch { scroll.scrollToItem(0) }
                    }
                }
            }
        }
    }
    if (!panel.connected) hint(panel.getString(R.string.preset_disconnected))
    if (data.unreadable) {
        hint(panel.getString(R.string.preset_unreadable))
        return
    }
    when (tab) {
        0 -> {
            val featured = data.feed.filter { it.featured }
            if (featured.isNotEmpty()) hint(panel.getString(R.string.preset_featured_hint))
            else if (data.fetching) hint(panel.getString(R.string.preset_featured_loading))
            else if (data.feedError.isEmpty()) hint(panel.getString(R.string.preset_featured_empty))
            if (data.feedError.isNotEmpty()) item {
                Action(panel.getString(R.string.preset_featured_retry),Modifier.fillMaxWidth(),enabled = idle) { data.sync() }
            }
            section("",featured,COMMUNITY)
        }
        1 -> {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Action(panel.getString(if (data.uploading) R.string.preset_uploading else R.string.preset_upload_current),
                        Modifier.weight(1.35f),true,idle) {
                        data.capture(null)?.let { panel.publish(it,null) }
                    }
                    Action(panel.getString(if (data.fetching) R.string.preset_refreshing else R.string.preset_refresh),
                        Modifier.weight(1f),enabled = idle) { data.sync() }
                }
            }
            hint(when {
                data.fetching -> panel.getString(R.string.preset_community_loading)
                data.feedError.isNotEmpty() -> data.feedError + " " + panel.getString(
                    if (data.feed.isEmpty()) R.string.preset_offline_hint else R.string.preset_cached_hint)
                data.feed.isEmpty() -> panel.getString(R.string.preset_community_empty)
                data.settingsSupported -> panel.getString(R.string.preset_community_settings)
                data.modern -> panel.getString(R.string.preset_community_layout)
                else -> panel.getString(R.string.preset_community_legacy)
            })
            section("",data.feed.filter { it.listed },COMMUNITY)
        }
        2 -> {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Action(panel.getString(R.string.preset_save_layout),Modifier.weight(1f),true) { panel.saveLayout() }
                    Action(panel.getString(R.string.preset_import_title),Modifier.weight(1f)) { panel.importOptions() }
                }
            }
            hint(panel.getString(if (data.settingsSupported) R.string.preset_mine_settings else R.string.preset_mine_layout))
            section(panel.getString(R.string.preset_my_uploads),data.feed.filter { it.mine },COMMUNITY)
            section("${panel.getString(R.string.preset_starred)} · ${data.stars.size}",data.stars,FAVORITES)
            if (data.mine.isEmpty() && data.stars.isEmpty()) hint(panel.getString(R.string.preset_mine_empty))
            section(panel.getString(R.string.preset_saved_locally),data.mine,MINE)
            section(panel.getString(R.string.preset_backups),data.history,HISTORY)
        }
    }
}

@Composable
@Suppress("UNUSED_PARAMETER")
private fun Panel.PresetCard(p: Preset, source: String, revision: Int) {
    val data = catalog
    val starred = p.`in`(data.stars)
    val device = DeviceNames.display(p.model,p.market)
    val title = p.displayName(device)
    val author = p.displayAuthor()
    val layout = remember(p,tuning) { p.merged(tuning) }
    GlassCard {
        Column(Modifier.padding(17.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(title,18,bold = true,modifier = Modifier.weight(1f))
                if (starred) Label(getString(R.string.preset_starred),13,colors.accent,true,modifier = Modifier.padding(start = 8.dp))
            }
            Note("$device  ·  ${p.dpi} dpi" + if (data.same(p)) "  ·  ${getString(R.string.preset_same_model)}" else "")
            Note("${p.system}  ·  $author")
            if (source == COMMUNITY && p.legacy) Label(getString(R.string.preset_legacy),13,colors.sub)
            if (p.id > 0) Label((if (p.featured) "${getString(R.string.preset_featured)}  ·  " else "") +
                getString(R.string.preset_counts,p.uses,p.stars),13,colors.accent)
            StatusPreview(layout,presetSettings = p.settings,
                modifier = Modifier.background(colors.sub.copy(.09f),RoundedCornerShape(17.dp)))
            val layoutText = p.values.filter { (o,n) -> n != o.initial || p.values.size < 14 }
                .map { (o,n) -> o.title+" "+o.display(n) }.joinToString("  ·  ").ifEmpty { getString(R.string.preset_defaults) }
            Note(layoutText + if (p.settingCount() == 0) "" else "\n${p.settingSummary()}")
            Action(getString(R.string.preset_view_details),Modifier.fillMaxWidth()) { showPresetDetails(p) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (source == MINE) {
                    Action(getString(R.string.preset_delete),Modifier.weight(1f)) {
                        confirm(getString(R.string.preset_delete_title),title,getString(R.string.preset_delete)) { data.remove(p) }
                    }
                } else {
                    Action(getString(if (starred) R.string.preset_unstar else R.string.preset_star),Modifier.weight(1f),
                        enabled = p.id == 0L || (!data.uploading && !data.fetching)) { data.toggleFavorite(p) }
                }
                if (source == MINE || source == FAVORITES) {
                    Action(getString(R.string.preset_share),Modifier.weight(1f)) {
                        options(getString(R.string.preset_share_title),getString(R.string.preset_export_file),
                            { data.export(p) },getString(R.string.preset_share_text)) { data.shareText(p) }
                    }
                }
                Action(getString(if (source == HISTORY) R.string.preset_restore else R.string.preset_apply),
                    Modifier.weight(1f),true) { data.review(p) }
            }
            if (p.id > 0 && source == COMMUNITY && data.modern && (data.admin || p.mine)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (p.mine) Action(getString(R.string.preset_edit),Modifier.weight(1f)) {
                        options(getString(R.string.preset_edit_title,title),getString(R.string.preset_rename),
                            { publish(p,p) },getString(R.string.preset_replace_layout)) {
                            data.capture(p)?.let { publish(it,p) }
                        }
                    }
                    if (data.admin) {
                        val action = getString(if (p.featured) R.string.preset_unfeature else R.string.preset_feature)
                        Action(action,Modifier.weight(1.5f)) {
                            confirm(getString(if (p.featured) R.string.preset_unfeature_title else R.string.preset_feature_title),
                                "$title · $author",action) { data.change(p,"feature") }
                        }
                    }
                    Action(getString(R.string.preset_delete),Modifier.weight(1f)) {
                        confirm(getString(if (p.mine) R.string.preset_delete_public else R.string.preset_delete_admin),
                            "“$title” · $author\n$device · #${p.id}\n\n${getString(R.string.preset_delete_warning)}",
                            getString(R.string.preset_delete)) { data.change(p,"delete") }
                    }
                }
            }
        }
    }
}

private fun Panel.showPresetDetails(p: Preset) {
    val device = DeviceNames.display(p.model,p.market)
    dialogs.show {
        dialogs.Sheet(getString(R.string.preset_details),footer = {
            Action(getString(R.string.preset_close),Modifier.fillMaxWidth()) { dialogs.close() }
        }) {
            Note("${p.displayName(device)}  ·  $device\n${p.system}  ·  ${p.displayAuthor()}  ·  ${p.dpi} dpi")
            Label(p.detailText(),14)
        }
    }
}

private fun Panel.options(title: String, a: String, first: () -> Unit, b: String, second: () -> Unit) = dialogs.show {
    dialogs.Sheet(title,footer = { Action(getString(R.string.preset_cancel),Modifier.fillMaxWidth()) { dialogs.close() } }) {
        Action(a,Modifier.fillMaxWidth()) { dialogs.close(); first() }
        Action(b,Modifier.fillMaxWidth()) { dialogs.close(); second() }
    }
}

@Composable
internal fun Field(hint: String, text: String, limit: Int, lines: Int = 1, onChange: (String) -> Unit) {
    BasicTextField(text,{ onChange(it.take(limit)) },
        Modifier.fillMaxWidth().background(colors.tint.copy(.75f),RoundedCornerShape(16.dp))
            .padding(14.dp).semantics { contentDescription = hint },
        textStyle = TextStyle(color = colors.ink,fontSize = 16.sp), singleLine = lines == 1,maxLines = lines,
        cursorBrush = SolidColor(colors.accent), decorationBox = {
            Box { if (text.isEmpty()) Note(hint); it() }
        })
}

private fun Panel.importOptions() = options(getString(R.string.preset_import_title),getString(R.string.preset_choose_file),
    catalog::open,getString(R.string.preset_paste_text)) {
    dialogs.show {
        var text by remember { mutableStateOf("") }
        dialogs.Sheet(getString(R.string.preset_paste_title),footer = {
            dialogs.Actions(getString(R.string.preset_import)) { dialogs.close(); catalog.importText(text) }
        }) { Field(getString(R.string.preset_paste_hint),text,Preset.FILE_LIMIT+1,6) { text = it } }
    }
}

private fun Panel.saveLayout() {
    if (!connected) return toast(getString(R.string.preset_connect_first))
    dialogs.show {
        var name by remember { mutableStateOf("") }
        var author by remember { mutableStateOf("") }
        dialogs.Sheet(getString(R.string.preset_save_title),footer = {
            dialogs.Actions(getString(R.string.preset_save)) { dialogs.close(); catalog.saveLayout(name.trim(),author.trim()) }
        }) {
            Field(getString(R.string.preset_name_hint),name,40) { name = it }
            Field(getString(R.string.preset_author_hint),author,32) { author = it }
        }
    }
}

private fun Panel.publish(p: Preset, original: Preset?) {
    val modern = catalog.modern
    val includeSettings = catalog.settingsSupported && p.settings.isNotEmpty()
    val localBadge = includeSettings && p.winterBadge()
    val shared = when {
        !includeSettings -> null
        localBadge -> p.settings + (Protocol.CUSTOM to "NONE")
        else -> p.settings
    }
    val count = p.values.keys.count { (modern || !it.isIconMargin) && (catalog.ratSupported && modern || it != Tuning.Option.RAT) }
    if (!catalog.ratSupported && (p.values[Tuning.Option.RAT] ?: 100) != 100) return toast(getString(R.string.preset_refresh_rat))
    if (!modern && p.values.any { it.key.isIconMargin && it.value != 0 }) return toast(getString(R.string.preset_unsupported_margins))
    val device = DeviceNames.display(p.model,p.market)
    val defaultName = p.displayName(device).takeIf { it != p.name }
    dialogs.show {
        var name by remember { mutableStateOf(if (defaultName == null) original?.name.orEmpty() else "") }
        var author by remember { mutableStateOf(original?.author?.takeUnless { it == Preset.ANONYMOUS }.orEmpty()) }
        dialogs.Sheet(getString(if (original == null) R.string.preset_publish_title else R.string.preset_edit_public),footer = {
            dialogs.Actions(getString(if (original == null) R.string.preset_upload else R.string.preset_save_changes)) {
                if (listOf(name,author).any { it.isNotBlank() && !Preset.allowedName(it.trim()) }) toast(getString(R.string.preset_name_invalid))
                else if (catalog.publish(p,original,name.trim(),author.trim(),includeSettings)) dialogs.close()
            }
        }) {
            StatusPreview(p.merged(tuning), presetSettings = shared)
            if (localBadge) Note(getString(R.string.preset_winter_local))
            val hint = if (defaultName == null) getString(R.string.preset_name_hint) else getString(R.string.preset_default_name_hint,defaultName)
            Field(hint,name,24) { name = it }
            if (modern) Field(getString(R.string.preset_public_author_hint),author,24) { author = it }
            Note("$device · ${p.system}\n${p.dpi} dpi · ${getString(R.string.preset_layout_count,count)}" +
                if (includeSettings) " · ${p.settingSummary()}" else "")
            Note(getString(if (includeSettings) R.string.preset_public_settings
                else if (modern) R.string.preset_public_layout else R.string.preset_public_legacy))
            if (modern) Note(getString(if (original?.featured == true) R.string.preset_review_again else R.string.preset_manage_warning))
        }
    }
}
