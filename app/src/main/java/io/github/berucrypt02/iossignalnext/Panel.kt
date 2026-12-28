package io.github.berucrypt02.iossignalnext

import androidx.compose.foundation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.catalog.components.*
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import io.github.berucrypt02.iossignalnext.Protocol.*
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.navBackStackOf
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.nav.transition.navTransitionSource
import kotlinx.coroutines.launch

private val titles = listOf(R.string.panel_title, R.string.icons_title, R.string.tab_presets, R.string.tab_about)
private val labels = listOf(R.string.tab_layout, R.string.tab_icons, R.string.tab_presets, R.string.tab_about)
private val icons = listOf(Art.Adjust, Art.Icons, Art.Layers, Art.Info)
private data object PanelHome : NavKey, java.io.Serializable
private enum class IconPage(val title: Int, val art: Art, val tint: Long) : NavKey {
    CLOCK(R.string.clock_icons, Art.Clock, 0xFF2864D9),
    RETURN(R.string.status_back, Art.Return, 0xFF1770A9),
    NOTIFICATIONS(R.string.notification_icons, Art.Notifications, 0xFF7552C6),
    NETWORK(R.string.signal_network, Art.Signal, 0xFF007C78),
    BATTERY(R.string.battery_charging, Art.Battery, 0xFF178454),
    NAVIGATION(R.string.gesture_bar, Art.Phone, 0xFFC95324)
}
private val features = mapOf("inside" to Match.BATTERY, APPLE_BATTERY to Match.BATTERY,
    APPLE_RAT to Match.LARGE, "hide" to Match.TEXT, "large" to Match.LARGE,
    "arrows" to Match.ARROWS, "merge" to Match.VPN)
private val defaults = mapOf(AppleFont.RAT.custom to false, AppleFont.BATTERY.custom to false,
    APPLE_RAT to false, APPLE_BATTERY to false, "style" to true, "inside" to false, "hide" to true, "large" to true,
    "arrows" to true, "merge" to true, AUTO_LOCATION to true, GLYPHS to true, ANIMATE to true,
    FOCUS to false, CAPSULES to false, HIDE_APPS to false, NOTIFICATION_SIZE to false,
    IMMERSIVE_NAV to false, ReturnPolicy.ENABLED to false, ReturnPolicy.APPLE to true,
    ReturnPolicy.SETTINGS to true, ReturnPolicy.NOTIFICATIONS to true)


internal class Panel : Screen() {
    private val live = LiveStatus(this)
    private val fonts = StatusFonts(null)
    private var weights by mutableStateOf(AppleFont.entries.associateWith { REGULAR })
    private val liveWeights = mutableStateMapOf<AppleFont,Int>()
    private var livePercent by mutableStateOf<Int?>(null)
    private var settings: SharedPreferences? = null
    private val returns = ReturnSettings()
    var connected by mutableStateOf(false)
        private set
    var tuning by mutableStateOf(Tuning())
        private set
    private var flags by mutableStateOf(defaults)
    private var mask by mutableIntStateOf(0)
    private var custom by mutableStateOf(Protocol.Symbol.NONE)
    private var percent by mutableIntStateOf(NOTIFICATION_DEFAULT)
    private var handleLengthDp by mutableIntStateOf(LENGTH_DEFAULT)
    private var handleBottomTenths by mutableIntStateOf(BOTTOM_DEFAULT)
    private var status by mutableStateOf("")
    private var warning by mutableStateOf("")
    private var styleNote by mutableStateOf("")
    private var update by mutableStateOf<Releases?>(null)
    var modelName by mutableStateOf("")
    lateinit var catalog: Presets
    var catalogVersion by mutableIntStateOf(0)
    private var available by mutableIntStateOf(-1)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (!BuildConfig.DEBUG && !hasReleaseSignature()) {
            toast(getString(R.string.unverified_release))
            finish()
            return
        }
        enableEdgeToEdge()
        // ColorOS 17 only delivered the initial BackEvent until the attached window
        // received a layout update. Keep the existing IME mode and window format.
        if (android.os.Build.VERSION.SDK_INT == 37) {
            window.decorView.post { window.attributes = window.attributes }
        }
        ClockGlyph.load(resources)
        catalog = Presets(this, state)
        modelName = device()
        DeviceNames.whenReady(this) { modelName = device() }
        Thread({ runCatching { CommunityKey.get(applicationContext) } }, "PrepareCommunityKey").start()
        setContent {
            val stack = rememberSaveable { navBackStackOf(PanelHome) }
            val preview = remember { BackPreview() }
            val radius = rememberNavSystemCornerRadius()
            val reduced = appearance.palette.reduced
            NavDisplay(backStack = stack, transition = if (reduced) NavTransitions.None else NavTransitions.Expansion,
                effects = NavDisplayEffects(cornerClipRadius = radius),
                modifier = Modifier.background(lerp(appearance.palette.background, Color.Black, .3f))
                    .graphicsLayer { if (!reduced) preview.transform(this, radius) }) {
                entry<PanelHome> {
                    Home(covered = stack.last() != PanelHome) { target ->
                        if (stack.last() == PanelHome) {
                            preview.reset()
                            stack.add(target)
                        }
                    }
                }
                entry<IconPage> { detail ->
                    val covered = stack.last() != detail
                    val back: () -> Unit = {
                        if (stack.last() == detail) stack.removeAt(stack.lastIndex)
                    }
                    preview.Handler(enabled = !covered && !dialogs.busy(), onBack = back)
                    IconDetail(detail, covered, back)
                }
            }
        }
    }

    private fun hasReleaseSignature(): Boolean {
        val digest = "88af94d1e2b922695a56eec6e07e5bd4a07ea282db289eb8cd00753ccfaeb353".hexToByteArray()
        return packageName == APP && packageManager.hasSigningCertificate(packageName,digest,PackageManager.CERT_INPUT_SHA256)
    }

    @Composable
    private fun Home(covered: Boolean, open: (IconPage) -> Unit) {
        val pager = rememberPagerState { titles.size }
        val scroll = List(titles.size) { rememberLazyListState() }
        val scope = rememberCoroutineScope()
        val reduced = appearance.palette.reduced
        suspend fun selectTab(index: Int) {
            if (reduced) pager.scrollToPage(index)
            else pager.animateScrollToPage(index, animationSpec = tween(240))
        }
        LaunchedEffect(pager.settledPage) { if (pager.settledPage == 2) catalog.enter() }
        GlassTabs(pager, covered, tabs = { layer ->
            LiquidBottomTabs(
                reduced = reduced,
                pagePosition = { pager.currentPage + pager.currentPageOffsetFraction },
                onTabSelected = { selectTab(it) },
                backdrop = layer, tabsCount = titles.size, monochrome = colors.monochrome, accentColor = colors.accent
            ) {
                titles.forEachIndexed { i, title ->
                    LiquidBottomTab({
                        scope.launch {
                            if (pager.currentPage == i && !pager.isScrollInProgress) {
                                if (reduced) scroll[i].scrollToItem(0) else scroll[i].animateScrollToItem(0)
                            } else selectTab(i)
                        }
                    }, Modifier.semantics { selected = pager.currentPage == i; contentDescription = getString(title) }) {
                        val tint = if (pager.currentPage == i) colors.accent else colors.ink
                        Symbol(icons[i], tint, 22.dp)
                        val size = (12f / LocalDensity.current.fontScale.coerceAtLeast(1f)).sp
                        androidx.compose.foundation.text.BasicText(getString(labels[i]),
                            style = androidx.compose.ui.text.TextStyle(color = tint, fontSize = size,
                                fontWeight = FontWeight.SemiBold), maxLines = 1)
                    }
                }
            }
        }) { index, wallpaper ->
            GlassPage(getString(titles[index]), scroll[index], tabWallpaper = wallpaper,
                pinned = if (index == 1) { fraction -> PinnedPreview(fraction) } else null) {
                if (index < 2) {
                    if (index == 0) item { LivePreview() } else item { Spacer(Modifier.height(103.dp)) }
                    if (index == 0) connectionItems()
                }
                when (index) {
                    0 -> layoutItems(this@Panel)
                    1 -> iconItems(open)
                    2 -> presetItems(this@Panel, scroll[index])
                    3 -> aboutItems(this@Panel)
                }
            }
        }
    }

    @Composable
    private fun IconDetail(detail: IconPage, covered: Boolean, onBack: () -> Unit) {
        val preview = detail != IconPage.NAVIGATION && detail != IconPage.RETURN
        GlassPage(getString(detail.title), rememberLazyListState(), onBack = onBack, covered = covered,
            pinned = if (preview) { fraction -> PinnedPreview(fraction) } else null) {
            if (preview) {
                item { Spacer(Modifier.height(103.dp)) }
                if (!connected) item { Note(getString(R.string.preview_unsaved),Modifier.padding(horizontal = 10.dp)) }
            }
            when (detail) {
                IconPage.CLOCK -> clockItems()
                IconPage.RETURN -> {
                    item {
                        GlassCard {
                            Toggle(ReturnPolicy.ENABLED,getString(R.string.status_back),if (connected) getString(R.string.status_back_help) else getString(R.string.preview_unsaved))
                            if (flags.getValue(ReturnPolicy.ENABLED)) {
                                Divider()
                                Toggle(ReturnPolicy.APPLE,getString(R.string.sf_pro),getString(R.string.sf_pro_back_help))
                            }
                        }
                    }
                    if (flags.getValue(ReturnPolicy.ENABLED)) {
                        item {
                            GlassCard {
                                Label(getString(R.string.back_scenarios),16,bold = true,modifier = Modifier.padding(16.dp))
                                Divider()
                                Toggle(ReturnPolicy.SETTINGS,getString(R.string.back_settings),getString(R.string.back_settings_help))
                                Divider()
                                Toggle(ReturnPolicy.NOTIFICATIONS,getString(R.string.back_notifications),getString(R.string.back_notifications_help))
                            }
                        }
                        returns.items(this,this@Panel,fonts,flags.getValue(ReturnPolicy.APPLE))
                    }
                }
                IconPage.NOTIFICATIONS -> notificationItems()
                IconPage.NETWORK -> networkItems()
                IconPage.BATTERY -> batteryItems()
                IconPage.NAVIGATION -> navigationItems()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        live.start()
        checkRelease(false)
        refreshUpdate()
    }

    override fun onPause() {
        live.stop()
        super.onPause()
    }

    override fun refreshUpdate() {
        update = Releases.cachedUpdate(local.getString("releaseUrl", null), BuildConfig.VERSION_NAME, local.getString("releaseNotes",""))
        update?.let { if (!releaseChecks.running() && it.shouldPrompt(BuildConfig.VERSION_NAME,local.getString("releaseShown",""))) showRelease(it) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        catalog.saveState(outState)
    }

    fun catalogChanged() { catalogVersion++ }

    override fun refreshPage() {
        warning = protection.orEmpty()
        try {
            val framework = service
            val p = framework?.getRemotePreferences("icons")
            connected = p != null && framework.scope.contains(SYSTEM)
            settings = if (connected) p else null
            tuning = Tuning().apply { read { p?.getInt(it.key,it.initial) ?: it.initial } }
            available = matched
            flags = defaults.mapValues { (key, initial) -> supported(key) && (p?.getBoolean(key, initial) ?: initial) }
            returns.read(p)
            weights = AppleFont.entries.associateWith { font ->
                AppleFont.resolve(true,true,p?.getInt(font.weight,REGULAR) ?: REGULAR)
            }
            mask = ClockSlot.selection(p?.getInt(CLOCK_SLOTS,-1) ?: -1,p?.getInt(LEGACY_CLOCK_SLOTS,0) ?: 0)
            custom = Protocol.Symbol.custom(p?.getString(CUSTOM,"NONE"))
            percent = notificationPercent(p?.getInt(NOTIFICATION_PERCENT,NOTIFICATION_DEFAULT) ?: NOTIFICATION_DEFAULT)
            handleLengthDp = handleLength(p?.getInt(HANDLE_LENGTH,LENGTH_DEFAULT) ?: LENGTH_DEFAULT)
            handleBottomTenths = handleBottom(p?.getInt(HANDLE_BOTTOM,BOTTOM_DEFAULT) ?: BOTTOM_DEFAULT)
            styleNote = when {
                !connected -> getString(R.string.preview_unsaved)
                matched < 0 -> getString(R.string.reload_style)
                flags["style"] != runningStyle -> getString(R.string.restart_pending)
                else -> styleStatus.orEmpty()
            }
            status = when {
                p == null -> getString(R.string.enable_module)
                !connected -> getString(R.string.enable_scope)
                matched < 0 -> getString(R.string.connected_scope)
                matched != Match.ALL -> getString(R.string.partial_match,matched.countOneBits(),Match.COUNT)
                !textReached -> getString(R.string.pending_draw)
                else -> Match.status(matched)
            }
        } catch (e: RuntimeException) {
            ModuleLog.error("Read settings panel",e)
            settings = null
            connected = false
            status = getString(R.string.check_lsposed)
        }
    }

    override fun onResult(ok: Boolean, message: String) {
        refreshPage()
        if (!ok && connected && matched < 0) status = when {
            message == getString(R.string.outdated_module) -> getString(R.string.updated_restart)
            message == getString(R.string.system_timeout) -> getString(R.string.timeout_diagnostics)
            else -> getString(R.string.issue_diagnostics)
        }
    }

    fun save(edit: SharedPreferences.Editor.() -> Unit): Boolean {
        try {
            val p = settings ?: error("Disconnected")
            if (service?.scope?.contains(SYSTEM) != true) error("No scope")
            p.edit().apply(edit).apply()
            ModuleLog.event("Settings","Saved")
            refreshPage()
            return true
        } catch (e: RuntimeException) {
            ModuleLog.error("Save settings",e)
            toast(getString(R.string.save_failed))
            refreshPage()
            return false
        }
    }

    @Composable
    fun StatusPreview(layout: Tuning, editing: Boolean = false, modifier: Modifier = Modifier,
                      presetSettings: Map<String, Any?>? = null) {
        fun settingBoolean(key: String, fallback: Boolean) =
            (presetSettings?.get(key) as? Boolean) ?: fallback
        fun settingInt(key: String, fallback: Int) =
            (presetSettings?.get(key) as? Number)?.toInt() ?: fallback
        fun settingSymbol(key: String, fallback: Protocol.Symbol) =
            (presetSettings?.get(key) as? String)?.let { Protocol.Symbol.custom(it) } ?: fallback
        AndroidView({ Preview(this@Panel) }, modifier.fillMaxWidth().height(66.dp)) { v ->
            v.model = layout
            v.editing = editing
            val builtIn = settingBoolean("style",flags.getValue("style"))
            val hideApps = settingBoolean(HIDE_APPS,flags.getValue(HIDE_APPS))
            val notificationSize = settingBoolean(NOTIFICATION_SIZE,flags.getValue(NOTIFICATION_SIZE))
            v.builtIn = builtIn
            v.notifications = !hideApps
            v.notificationScale = if (notificationSize)
                settingInt(NOTIFICATION_PERCENT,livePercent ?: percent)/100f else 0f
            v.inside = settingBoolean("inside",flags.getValue("inside"))
            v.merge = settingBoolean("merge",flags.getValue("merge"))
            v.arrows = settingBoolean("arrows",flags.getValue("arrows"))
            v.large = settingBoolean("large",flags.getValue("large"))
            fun previewWeight(font: AppleFont) = AppleFont.resolve(
                settingBoolean(font.enabled,flags.getValue(font.enabled)),
                settingBoolean(font.custom,flags.getValue(font.custom)),
                settingInt(font.weight,liveWeights[font] ?: weights.getValue(font)))
            v.fonts(fonts,previewWeight(AppleFont.RAT),previewWeight(AppleFont.BATTERY))
            v.hide = settingBoolean("hide",flags.getValue("hide"))
            val savedMask = settingInt("clock_slots",mask)
            val slots = savedMask or if (settingBoolean(AUTO_LOCATION,flags.getValue(AUTO_LOCATION)))
                ClockSlot.LOCATION.bit else 0
            v.update(live.state,slots,settingSymbol(CUSTOM,custom),
                settingBoolean(FOCUS,flags.getValue(FOCUS)),
                settingBoolean(CAPSULES,flags.getValue(CAPSULES)),
                settingBoolean(GLYPHS,flags.getValue(GLYPHS)),
                settingBoolean(ANIMATE,flags.getValue(ANIMATE)))
        }
    }

    @Composable
    private fun PinnedPreview(fraction: Float) {
        GlassCard(opacity = .56f + fraction * .34f) {
            Column(Modifier.padding(horizontal = 16.dp,vertical = (12f-6f*fraction).dp)) {
                PreviewTitle(13)
                StatusPreview(tuning,modifier = Modifier.height((60f-13f*fraction).dp))
            }
        }
    }

    @Composable
    private fun PreviewTitle(size: Int) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(getString(R.string.preview_title),size,bold = true,modifier = Modifier.weight(1f))
            val synced = live.state.containsKey(SESSION)
            Row(Modifier.background(colors.accent.copy(.08f),CircleShape).padding(10.dp,3.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Spacer(Modifier.size(6.dp).background(if (synced) colors.accent else colors.sub,CircleShape))
                Label(getString(if (synced) R.string.system_ui else R.string.preview_source_local),12,colors.accent,true)
            }
        }
    }

    @Composable
    private fun LivePreview() {
        GlassCard(opacity = .43f, radius = 33.dp) {
            Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PreviewTitle(17)
                StatusPreview(tuning,modifier = Modifier.background(colors.tint.copy(.60f),CircleShape)
                    .border(1.dp,Color.White.copy(if (colors.dark) .15f else .62f),CircleShape))
            }
        }
    }

    @Composable
    private fun Connection() {
        GlassCard {
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = getString(R.string.diagnostics)) { diagnostics() }
                .padding(18.dp,14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val ready = connected && warning.isEmpty() && (available < 0 || available == Match.ALL)
                val dot = if (colors.monochrome) {
                    if (ready) Modifier.background(colors.ink, CircleShape) else Modifier.border(1.5.dp, colors.sub, CircleShape)
                } else Modifier.background(if (ready) Color(0xFF21B77E) else Color(0xFFF59D33), CircleShape)
                Spacer(Modifier.size(9.dp).then(dot))
                Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!connected && warning.isEmpty()) Label(getString(R.string.preview_only),15,bold = true)
                    Label(if (warning.isEmpty()) status else getString(R.string.protection_diagnostics),14,
                        if (connected || warning.isNotEmpty()) colors.ink else colors.sub)
                }
                Symbol(Art.Next,colors.sub,16.dp)
            }
        }
    }

    private fun supported(key: String) = features[key]?.let { available and it != 0 } ?: true

    @Composable
    private fun Toggle(key: String, title: String, detail: String, enabled: Boolean = true) {
        Setting(title, if (supported(key)) detail else getString(R.string.unsupported_interface), flags.getValue(key),
            supported(key) && enabled) { on ->
            if (connected) {
                if (!save { putBoolean(key,on) }) return@Setting
            } else flags = flags + (key to on)
        }
    }

    private fun weight(font: AppleFont) = AppleFont.resolve(flags.getValue(font.enabled),
        flags.getValue(font.custom), liveWeights[font] ?: weights.getValue(font))

    @Composable
    private fun WeightControl(font: AppleFont, title: String) {
        if (!flags.getValue(font.enabled)) return
        Divider()
        Toggle(font.custom,if (font == AppleFont.RAT) getString(R.string.network_weight_custom) else getString(R.string.battery_weight_custom),getString(R.string.weight_disabled))
        if (!flags.getValue(font.custom)) return
        val number = weight(font)
        DisposableEffect(font) { onDispose { liveWeights.remove(font) } }
        fun commit(value: Int) {
            liveWeights.remove(font)
            if (connected) save { putInt(font.weight,value) }
            else weights = weights + (font to value)
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
            AdjustSlider(title,number.toString(),number,WEIGHT_MIN,WEIGHT_MAX,1,
                { liveWeights[font] = it }, { commit(liveWeights[font] ?: number) })
            Row(verticalAlignment = Alignment.CenterVertically) {
                // A fixed sample remains visible even on Wi-Fi or with percentages hidden.
                val sample = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
                val ink = colors.ink.toArgb()
                Canvas(Modifier.weight(1f).height(42.dp)) {
                    sample.color = ink
                    sample.typeface = fonts.face(window.decorView,font,number)
                    sample.textSize = 19.dp.toPx()
                    val text = if (font == AppleFont.RAT) "4G+  5G" else "85%  100%"
                    drawIntoCanvas { it.nativeCanvas.drawText(text,0f,center.y-(sample.ascent()+sample.descent())/2,sample) }
                }
                Action(getString(R.string.reset_group),Modifier.width(112.dp)) { commit(REGULAR) }
            }
        }
    }

    private fun LazyListScope.connectionItems() {
        item { Connection() }
        if (warning.isNotEmpty()) item {
            GlassCard {
                Column(Modifier.padding(18.dp,15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Label(if (warning == Protection.BOOT) getString(R.string.startup_protection) else getString(R.string.features_paused),16,colors.warn,true)
                    Note(warning)
                    Note(getString(R.string.protection_help))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Action(getString(R.string.diagnostics), Modifier.weight(1f)) { diagnostics() }
                        Action(getString(R.string.restart_retry), Modifier.weight(1f)) { restart() }
                    }
                }
            }
        }
        update?.let { item { Action(getString(R.string.release_available,it.version), Modifier.fillMaxWidth()) { showRelease(it) } } }
    }

    private fun summary(page: IconPage): String = when (page) {
        IconPage.RETURN -> if (flags.getValue(ReturnPolicy.ENABLED)) getString(R.string.option_on) else getString(R.string.option_off)
        IconPage.CLOCK -> when {
            mask != 0 -> getString(R.string.selected_count,mask.countOneBits())
            custom != Protocol.Symbol.NONE -> custom.title
            flags.getValue(AUTO_LOCATION) -> getString(R.string.location_fallback)
            flags.getValue(FOCUS) -> getString(R.string.focus_summary)
            flags.getValue(CAPSULES) -> getString(R.string.capsule_summary)
            else -> getString(R.string.no_clock_icons)
        }
        IconPage.NOTIFICATIONS -> when {
            flags.getValue(HIDE_APPS) -> getString(R.string.hidden_summary)
            flags.getValue(NOTIFICATION_SIZE) -> getString(R.string.clock_scale_summary,percent)
            else -> getString(R.string.system_size)
        }
        IconPage.NETWORK -> when {
            flags.getValue("large") -> getString(R.string.large_network)
            flags.getValue("hide") -> getString(R.string.badges_hidden)
            else -> getString(R.string.system_network)
        }
        IconPage.BATTERY -> when {
            flags.getValue(APPLE_BATTERY) -> "SF Pro ${weight(AppleFont.BATTERY)}"
            flags.getValue("inside") -> getString(R.string.bolt_inside_summary)
            else -> getString(R.string.system_font)
        }
        IconPage.NAVIGATION -> if (flags.getValue(IMMERSIVE_NAV)) getString(R.string.bar_length_summary,handleLengthDp) else getString(R.string.immersive_off)
    }

    private fun LazyListScope.iconItems(open: (IconPage) -> Unit) {
        item {
            GlassCard {
                Toggle("style",getString(R.string.builtin_icons),styleNote.ifBlank { getString(R.string.builtin_icons_help) })
            }
        }
        item {
            // Include the card's glass (without its labels) in the source captured by Expansion.
            val glass = rememberLayerBackdrop()
            GlassCard(exportedBackdrop = glass) {
                IconPage.entries.forEachIndexed { index, page ->
                    if (index > 0) Divider()
                    val top = if (index == 0) glassCardRadius else 0.dp
                    val bottom = if (index == IconPage.entries.lastIndex) glassCardRadius else 0.dp
                    val outline = RoundedCornerShape(top, top, bottom, bottom)
                    Entry(getString(page.title), summary(page), page.art, Color(page.tint),
                        modifier = if (colors.reduced) Modifier else Modifier.navTransitionSource(
                            page, cornerRadius = maxOf(top, bottom), containerColor = colors.background,
                            shape = outline
                        ).drawPlainBackdrop(glass, { outline }, {})) { open(page) }
                }
            }
        }
    }

    private fun LazyListScope.clockItems() {
        item {
            GlassCard {
                Entry(getString(R.string.after_clock),if (mask == 0) getString(R.string.option_off) else getString(R.string.selected_count,mask.countOneBits()), enabled = true) { chooseSlots() }
                Divider()
                Toggle(AUTO_LOCATION,getString(R.string.auto_location),getString(R.string.auto_location_help))
                Divider()
                Entry(getString(R.string.idle_icon),custom.title) { chooseCustom() }
                Divider()
                Toggle(FOCUS,getString(R.string.sync_focus),getString(R.string.sync_focus_help))
            }
        }
        item {
            GlassCard {
                Toggle(GLYPHS,getString(R.string.ios_glyphs),getString(R.string.ios_glyphs_help))
                Divider()
                Toggle(ANIMATE,getString(R.string.animate_icons),getString(R.string.animate_icons_help))
                Divider()
                Toggle(CAPSULES,getString(R.string.clock_capsules),getString(R.string.clock_capsules_help))
            }
        }
    }

    private fun LazyListScope.notificationItems() {
        item {
            GlassCard {
                Toggle(HIDE_APPS,getString(R.string.hide_notifications),getString(R.string.hide_notifications_help))
                Divider()
                val visible = !flags.getValue(HIDE_APPS)
                Toggle(NOTIFICATION_SIZE,getString(R.string.scale_notifications),getString(R.string.scale_notifications_help),visible)
                if (visible && flags.getValue(NOTIFICATION_SIZE)) {
                    val number = livePercent ?: percent
                    DisposableEffect(Unit) { onDispose { livePercent = null } }
                    fun commit(value: Int) {
                        livePercent = null
                        if (connected) save { putInt(NOTIFICATION_PERCENT,value) } else percent = value
                    }
                    Column(Modifier.padding(16.dp)) {
                        AdjustSlider(getString(R.string.notification_scale),"$number%",number,NOTIFICATION_MIN,NOTIFICATION_MAX,1,
                            { livePercent = it }, { commit(livePercent ?: percent) })
                        Action(getString(R.string.reset_group),Modifier.fillMaxWidth()) { commit(NOTIFICATION_DEFAULT) }
                    }
                }
            }
        }
    }

    private fun LazyListScope.batteryItems() {
        item {
            GlassCard {
                Toggle("inside",getString(R.string.bolt_inside),getString(R.string.bolt_inside_help))
                Divider()
                Toggle(APPLE_BATTERY,getString(R.string.battery_font),getString(R.string.battery_font_help))
                WeightControl(AppleFont.BATTERY,getString(R.string.battery_weight))
            }
        }
    }

    private fun LazyListScope.networkItems() {
        item {
            GlassCard {
                Toggle("hide",getString(R.string.hide_badges),getString(R.string.hide_badges_help))
                Divider()
                Toggle("large",getString(R.string.large_network),getString(R.string.large_network_help))
                Divider()
                Toggle(APPLE_RAT,getString(R.string.network_font),getString(R.string.network_font_help),flags.getValue("large"))
                if (flags.getValue("large")) WeightControl(AppleFont.RAT,getString(R.string.network_weight))
            }
        }
        item {
            GlassCard {
                Toggle("arrows",getString(R.string.hide_arrows),getString(R.string.hide_arrows_help))
                Divider()
                Toggle("merge",getString(R.string.merge_vpn),getString(R.string.merge_vpn_help))
            }
        }
    }

    private fun LazyListScope.navigationItems() {
        item {
            GlassCard {
                Toggle(IMMERSIVE_NAV,getString(R.string.immersive_bar),if (connected) getString(R.string.immersive_bar_help)
                    else getString(R.string.bar_unavailable),connected)
                if (connected && flags.getValue(IMMERSIVE_NAV)) HandleControls()
            }
        }
    }

    @Composable
    private fun HandleControls() {
        var length by remember(handleLengthDp) { mutableIntStateOf(handleLengthDp) }
        var bottom by remember(handleBottomTenths) { mutableIntStateOf(handleBottomTenths) }
        Divider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.fillMaxWidth().height(40.dp).background(colors.sub.copy(.09f),RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.BottomCenter) {
                Spacer(Modifier.padding(bottom = (bottom / 10f).dp).width(length.dp).height(4.dp)
                    .background(colors.ink,CircleShape))
            }
            AdjustSlider(getString(R.string.bar_length),"$length dp",length,LENGTH_MIN,LENGTH_MAX,1,{ length = it }, {
                if (!save { putInt(HANDLE_LENGTH,length) }) length = handleLengthDp
            })
            AdjustSlider(getString(R.string.bar_bottom),"${bottom / 10}.${bottom % 10} dp",bottom,BOTTOM_MIN,BOTTOM_MAX,1,{ bottom = it }, {
                if (!save { putInt(HANDLE_BOTTOM,bottom) }) bottom = handleBottomTenths
            })
            Action(getString(R.string.reset_group),Modifier.fillMaxWidth()) {
                if (save { remove(HANDLE_LENGTH); remove(HANDLE_BOTTOM) }) {
                    length = LENGTH_DEFAULT
                    bottom = BOTTOM_DEFAULT
                }
            }
        }
    }

    private fun chooseSlots() = dialogs.show {
        var draft by remember { mutableIntStateOf(mask) }
        dialogs.Sheet(getString(R.string.after_clock),footer = {
            dialogs.Actions(if (connected) getString(R.string.apply_changes) else getString(R.string.preview_changes)) {
                if (!connected) mask = draft else if (!save { putInt(CLOCK_SLOTS,draft) }) return@Actions
                dialogs.close()
            }
        }) {
            Note(getString(R.string.clock_priority))
            ClockSlot.entries.filter { it != ClockSlot.LOCATION }.forEach { slot ->
                Setting(slot.glyph.title,"",draft and slot.bit != 0) {
                    draft = if (it) draft or slot.bit else draft and slot.bit.inv()
                }
            }
        }
    }

    private fun chooseCustom() = dialogs.show {
        dialogs.Sheet(getString(R.string.idle_icon), footer = { Action(getString(R.string.cancel_changes), Modifier.fillMaxWidth()) { dialogs.close() } }) {
            Note(getString(R.string.idle_priority))
            Protocol.Symbol.entries.take(Protocol.Symbol.PLANE.ordinal+1).forEach { item ->
                Row(Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null) {
                    if (!connected) custom = item else if (!save { putString(CUSTOM,item.name) }) return@clickable
                    dialogs.close()
                }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    val glyph = remember(item) { ClockGlyph(item) }
                    val tint = colors.ink.toArgb()
                    Canvas(Modifier.size(24.dp)) {
                        drawIntoCanvas { glyph.render(it.nativeCanvas,0f,0f,size.width,tint) }
                    }
                    Label(item.title,16,modifier = Modifier.weight(1f).padding(start = 12.dp))
                    if (item == custom) Symbol(Art.Check,colors.accent)
                }
            }
        }
    }
}
