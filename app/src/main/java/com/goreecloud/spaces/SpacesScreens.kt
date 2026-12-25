package com.goreecloud.spaces

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goreecloud.ui.material3.GoreeScreenshotMode
import com.goreecloud.ui.material3.GoreeScreenshots

internal val Edge = 24.dp
internal val Page = Modifier.fillMaxSize()

/** Pictures give way to words when text is large. */
@Composable internal fun roomForArt() = LocalDensity.current.fontScale <= 1.3f

/** On a wide screen the list has room beside it, so pictures are shown whole instead of running off the edge. */
@Composable internal fun wide() = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } > 640.dp

@Composable
internal fun GlyphButton(glyph: ImageVector, label: String, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, onClick: () -> Unit) =
    IconButton(onClick, Modifier.size(48.dp)) { Icon(glyph, label, tint = tint) }

/** The large title and picture that tell the two spaces apart at a glance. */
@Composable
private fun SpaceHeader(title: String, subtitle: String, work: Boolean) = Box(
    Modifier.fillMaxWidth().clipToBounds().windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
) {
    if (roomForArt()) {
        if (work) BriefcaseArt(Modifier.align(Alignment.TopEnd).offset(x = if (wide()) 0.dp else 34.dp).size(204.dp, 176.dp), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.background)
        else PersonArt(Modifier.align(Alignment.TopEnd).offset(x = if (wide()) 0.dp else 30.dp, y = 8.dp).size(180.dp, 162.dp), SpacesColors.softSlate)
    }
    Column(Modifier.padding(start = Edge, end = Edge, top = 44.dp, bottom = 16.dp).heightIn(min = 116.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.displayMedium)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
    }
}

/** The filters, which turn into a search field when asked. */
@Composable
private fun FilterRow(empty: Boolean, filters: List<String>, chosen: Int, choose: (Int) -> Unit, query: String?, search: (String?) -> Unit, settings: () -> Unit) {
    if (query != null) {
        val focus = remember { FocusRequester() }
        OutlinedTextField(query, search, Modifier.fillMaxWidth().padding(horizontal = Edge).focusRequester(focus), singleLine = true,
            placeholder = { Text("Search apps") }, shape = CircleShape,
            leadingIcon = { Icon(Glyphs.search, null) },
            trailingIcon = { GlyphButton(Glyphs.close, "Close search") { search(null) } })
        LaunchedEffect(Unit) { focus.requestFocus() }
        return
    }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup()) {
            if (!empty) filters.forEachIndexed { i, name ->
                Text(name, Modifier.clip(CircleShape).selectable(i == chosen, role = Role.Tab) { choose(i) }.heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 12.dp),
                    color = if (i == chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (i == chosen) FontWeight.Bold else FontWeight.Medium, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (!empty) GlyphButton(Glyphs.search, "Search apps") { search("") }
        GlyphButton(Glyphs.settings, "Settings", onClick = settings)
    }
}

@Composable
private fun AppRow(pkg: String, label: String, note: String?, noteColor: Color, frozen: Boolean, open: () -> Unit, hold: (() -> Unit)? = null, end: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().combinedClickable(onClickLabel = "Show actions for $label", onLongClickLabel = if (hold != null) "Select $label" else null, onLongClick = hold, onClick = open).padding(start = Edge, end = 16.dp).heightIn(min = 76.dp).padding(vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
) {
    AppTile(pkg, 52.dp, frozen)
    Column(Modifier.weight(1f)) {
        Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (note != null) Text(note, color = noteColor, style = MaterialTheme.typography.bodyMedium)
    }
    end()
}

@Composable
private fun EmptyNote(title: String, text: String, art: @Composable () -> Unit, more: @Composable ColumnScope.() -> Unit = {}) = Column(Modifier.padding(horizontal = Edge, vertical = 20.dp)) {
    if (roomForArt()) { art(); Spacer(Modifier.height(28.dp)) }
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
    Text(text, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
    more()
}

/** A button that is only words, lined up with the text above it. */
@Composable
internal fun WordButton(label: String, onClick: () -> Unit) =
    TextButton(onClick, Modifier.offset(x = (-12).dp).heightIn(min = 48.dp)) { Text(label, style = MaterialTheme.typography.titleMedium) }

@Composable
private fun NothingFound(query: String, other: String?, clear: () -> Unit) = EmptyNote("No app called “${query.trim()}”",
    if (other == null) "Check the spelling." else "Check the spelling, or look in $other.",
    { LensArt(Modifier, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.primary) }) { WordButton("Clear search", clear) }

/** Moves between the two spaces. Each side is that profile's own copy of Spaces. */
@Composable
private fun SpaceSwitch(work: Boolean, other: () -> Unit) = Surface(shape = CircleShape, color = if (work) SpacesColors.deepSlate else SpacesColors.slate, contentColor = SpacesColors.onSlateSoft) {
    Row(Modifier.padding(6.dp).selectableGroup()) {
        for ((name, glyph, isWork) in listOf(Triple("Personal", Glyphs.person, false), Triple("Work", Glyphs.briefcase, true))) {
            val here = isWork == work
            val back = if (!here) Color.Transparent else if (work) SpacesColors.green else Color.White
            val ink = if (!here) SpacesColors.onSlateSoft else if (work) SpacesColors.onGreen else SpacesColors.ink
            Row(Modifier.clip(CircleShape).background(back).selectable(here, role = Role.Tab) { if (!here) other() }.heightIn(min = 48.dp).padding(start = 14.dp, end = 18.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(glyph, null, Modifier.size(22.dp), tint = ink)
                Text(name, color = ink, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** What just happened, said once and then out of the way. */
@Composable
internal fun NoticeBar(text: String, action: String?, act: () -> Unit, dismiss: () -> Unit) = Surface(
    Modifier.padding(horizontal = 16.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface
) {
    Row(Modifier.padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
        if (action != null) TextButton(act) { Text(action, color = MaterialTheme.colorScheme.inversePrimary) }
        GlyphButton(Glyphs.close, "Dismiss message", MaterialTheme.colorScheme.inverseOnSurface, dismiss)
    }
}

@Composable
private fun SpacePage(notice: @Composable () -> Unit, bar: @Composable RowScope.() -> Unit, list: @Composable (PaddingValues) -> Unit) =
    Box(Page.background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp)) { list(PaddingValues(bottom = 132.dp)) }
        Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).navigationBarsPadding().imePadding().padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            notice()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, content = bar)
        }
    }

@Composable
internal fun PersonalScreen(apps: List<PersonalApp>, hasWork: Boolean, busy: Boolean, notice: @Composable () -> Unit,
                            copy: (PersonalApp) -> Unit, show: (PersonalApp) -> Unit, work: () -> Unit, settings: () -> Unit) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = apps.filter { a ->
        (query == null || a.label.contains(query!!.trim(), true)) &&
            (query != null || filter == 0 || (filter == 2) == (a.copy == CopyState.IN_WORK))
    }
    SpacePage(notice, { SpaceSwitch(false, work) }) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item { SpaceHeader("Personal", if (apps.isEmpty()) "No apps to copy" else count(apps.size), false) }
            item { FilterRow(apps.isEmpty(), if (hasWork) listOf("All", "Only here", "Also in Work") else listOf("All"), filter, { filter = it }, query, { query = it }, settings) }
            item { if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Edge, vertical = 6.dp)) else Spacer(Modifier.height(16.dp)) }
            items(shown, key = { it.pkg }) { app ->
                val note = if (app.copy == CopyState.UNAVAILABLE) "Too large or not readable" else null
                AppRow(app.pkg, app.label, note, MaterialTheme.colorScheme.onSurfaceVariant, false, { show(app) }) {
                    when (app.copy) {
                        CopyState.READY -> FilledTonalButton({ copy(app) }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Copy ${app.label} to Work" }, enabled = !busy,
                            colors = ButtonDefaults.filledTonalButtonColors(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer),
                            contentPadding = PaddingValues(start = 14.dp, end = 16.dp)) { Icon(Glyphs.copy, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Copy") }
                        CopyState.IN_WORK -> Row(Modifier.padding(end = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Icon(Glyphs.briefcase, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("In Work", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                        }
                        else -> Unit
                    }
                }
            }
            if (shown.isEmpty()) item {
                val bring = @Composable { BringArt(Modifier, MaterialTheme.colorScheme.primary) }
                when {
                    apps.isEmpty() -> EmptyNote("Your apps will show up here", "Install one on your phone, and you can copy it to Work. Apps that came with your phone aren’t shown.",
                        { ShelfArt(Modifier.offset(x = (-5).dp), MaterialTheme.colorScheme.tertiary) })
                    query != null -> NothingFound(query!!, if (hasWork) "Work" else null) { query = null }
                    filter == 2 -> EmptyNote("Nothing copied yet", "Tap Copy next to an app to bring it to Work.", bring)
                    else -> EmptyNote("Everything is in Work too", "Each copy has its own account and data.", bring)
                }
            }
        }
    }
}

@Composable
internal fun WorkScreen(apps: List<AppEntry>, windowOpen: Boolean, busy: Boolean, notice: @Composable () -> Unit, closeWindow: () -> Unit,
                        freeze: (AppEntry) -> Unit, show: (AppEntry) -> Unit, pick: (AppEntry) -> Unit, personal: () -> Unit, add: () -> Unit, file: () -> Unit, settings: () -> Unit) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val frozen = apps.count { it.frozen }
    val iceInk = SpacesColors.ice
    val shown = apps.filter { a ->
        (query == null || a.label.contains(query!!.trim(), true)) && (query != null || filter == 0 || (filter == 2) == a.frozen)
    }
    SpacePage(notice, {
        SpaceSwitch(true, personal)
        FilledIconButton(add, Modifier.size(60.dp), colors = IconButtonDefaults.filledIconButtonColors(Color.White, SpacesColors.ink)) {
            Icon(Glyphs.add, "Add an app to Work", Modifier.size(26.dp))
        }
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item { SpaceHeader("Work", if (apps.isEmpty()) "No apps yet" else count(apps.size) + if (frozen > 0) ", $frozen frozen" else "", true) }
            item { FilterRow(apps.isEmpty(), listOf("All", "Active", "Frozen"), filter, { filter = it }, query, { query = it }, settings) }
            item { if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Edge, vertical = 6.dp)) else Spacer(Modifier.height(16.dp)) }
            if (windowOpen) item {
                Row(Modifier.padding(start = Edge, end = 12.dp, bottom = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Icon(Glyphs.lock, null, tint = MaterialTheme.colorScheme.primary)
                    Text("New apps are allowed for a few minutes.", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    TextButton(closeWindow) { Text("Block now") }
                }
            }
            items(shown, key = { it.pkg }) { app ->
                AppRow(app.pkg, app.label, if (app.frozen) "Frozen" else "Active", if (app.frozen) iceInk else MaterialTheme.colorScheme.onSurfaceVariant, app.frozen, { show(app) }, { pick(app) }) {
                    IconButton({ freeze(app) }, Modifier.size(48.dp), enabled = !busy, colors = IconButtonDefaults.iconButtonColors(
                        if (app.frozen) iceInk else Color.Transparent, if (app.frozen) SpacesColors.onIce else MaterialTheme.colorScheme.onSurfaceVariant)) {
                        Icon(Glyphs.freeze, (if (app.frozen) "Thaw " else "Freeze ") + app.label)
                    }
                }
            }
            if (shown.isEmpty()) item {
                when {
                    apps.isEmpty() -> EmptyNote("Bring in your first app", "Copy one you already have. It gets its own account and data here.", { BringArt(Modifier, MaterialTheme.colorScheme.primary) }) {
                        Button(personal, Modifier.padding(top = 22.dp, bottom = 8.dp).heightIn(min = 56.dp), contentPadding = PaddingValues(horizontal = 26.dp)) {
                            Text("Copy from Personal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        WordButton("Install from a file", file)
                    }
                    query != null -> NothingFound(query!!, "Personal") { query = null }
                    filter == 2 -> EmptyNote("Nothing is frozen", "Tap the snowflake next to an app to stop it running and notifying. Its data stays.", { FlakeArt(Modifier) })
                    else -> EmptyNote("Everything is frozen", "Tap a snowflake to let that app run again.", { FlakeArt(Modifier) })
                }
            }
        }
    }
}

/** The phone's own apps. Android keeps most of them out of a new Work until someone asks. */
@Composable
internal fun BuiltInScreen(apps: List<BuiltInApp>, busy: Boolean, notice: @Composable () -> Unit, add: (BuiltInApp) -> Unit, open: (BuiltInApp) -> Unit, back: () -> Unit) =
    Box(Page.background(MaterialTheme.colorScheme.background)) {
        LazyColumn(Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxHeight().statusBarsPadding(), contentPadding = PaddingValues(bottom = 120.dp)) {
            item {
                Box(Modifier.fillMaxWidth()) {
                    if (roomForArt()) PhoneArt(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 8.dp))
                    Column(Modifier.padding(end = if (roomForArt()) 150.dp else 0.dp)) {
                        BackRow(back)
                        Text("Built-in apps", Modifier.padding(horizontal = Edge).padding(top = 20.dp).semantics { heading() }, style = MaterialTheme.typography.displayMedium)
                        Text("They came with your phone, so nothing is downloaded.", Modifier.padding(horizontal = Edge).padding(top = 8.dp, bottom = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            item { if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Edge, vertical = 6.dp)) else Spacer(Modifier.height(16.dp)) }
            items(apps, key = { it.pkg }) { app ->
                Row(Modifier.fillMaxWidth().then(if (app.inWork) Modifier.clickable(onClickLabel = "Open ${app.label}") { open(app) } else Modifier).padding(start = Edge, end = 16.dp).heightIn(min = 76.dp).padding(vertical = 10.dp),
                    Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    AppTile(app.pkg, 52.dp)
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (app.pkg == PLAY_STORE) Text("To get and update apps in Work", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (app.inWork) Row(Modifier.padding(end = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Icon(Glyphs.done, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("In Work", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    } else FilledTonalButton({ add(app) }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Add ${app.label} to Work" }, enabled = !busy,
                        colors = ButtonDefaults.filledTonalButtonColors(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)) { Text("Add") }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).navigationBarsPadding().padding(bottom = 20.dp)) { notice() }
    }

private const val PLAY_STORE = "com.android.vending"
internal fun count(n: Int) = if (n == 1) "1 app" else "$n apps"

@Composable
private fun Fact(glyph: ImageVector, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
    Icon(glyph, null, tint = MaterialTheme.colorScheme.primary)
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
}

/** First use. Android's own consent screens follow the button. */
@Composable
internal fun SetupScreen(available: Boolean, busy: Boolean, notice: @Composable () -> Unit, start: () -> Unit, later: () -> Unit) = Box(Page.background(MaterialTheme.colorScheme.background)) {
    Column(Page.verticalScroll(rememberScrollState())) {
        if (!available && !busy) Column(Modifier.widthIn(max = 640.dp).padding(horizontal = Edge).statusBarsPadding().padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (roomForArt()) ShutArt(Modifier.padding(bottom = 24.dp))
            Text("Work isn’t available right now", Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
            Text("Android isn’t allowing a new work profile. This phone may already have one, from a job or a school. If so, leave it as it is.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        } else if (roomForArt()) Box(Modifier.fillMaxWidth().clipToBounds().statusBarsPadding()) {
            BriefcaseArt(Modifier.offset(x = (-46).dp, y = 4.dp).size(330.dp, 285.dp), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.background)
        } else Spacer(Modifier.statusBarsPadding().height(32.dp))
        if (available || busy) Column(Modifier.widthIn(max = 640.dp).padding(horizontal = Edge).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Text("Give work its own space", Modifier.semantics { heading() }.padding(bottom = 4.dp), style = MaterialTheme.typography.displaySmall)
            Fact(Glyphs.lock, "Its own apps, accounts and files, kept apart from yours.")
            Fact(Glyphs.done, "Android asks you first. Its screens mention an IT admin: here, that’s only Spaces on this phone.")
            Fact(Glyphs.info, "Some phones download Google’s setup app first. That can take a minute, and its screens may restart.")
            Fact(Glyphs.remove, "Removing it later erases what’s inside it.")
        }
        Spacer(Modifier.height(190.dp).navigationBarsPadding())
    }
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        notice()
        Spacer(Modifier.height(8.dp))
        if (available || busy) {
            if (busy) LinearProgressIndicator(Modifier.widthIn(max = 592.dp).fillMaxWidth().padding(horizontal = Edge))
            BigButton(if (busy) "Android is finishing the setup" else "Set up Work", !busy, start)
            TextButton(later, Modifier.heightIn(min = 48.dp)) { Text("Not now") }
        } else BigButton("See my apps", true, later)
    }
}

@Composable
private fun BigButton(label: String, enabled: Boolean, onClick: () -> Unit) =
    Button(onClick, Modifier.padding(horizontal = Edge).widthIn(max = 592.dp).fillMaxWidth().heightIn(min = 56.dp), enabled) { Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }

/** Where an app is going, and from where. */
internal enum class Way { TO_WORK, TO_PERSONAL, FILE }
internal enum class StepState { DONE, NOW, LATER }

@Composable
private fun Step(state: StepState, title: String, text: String? = null) = Row(Modifier.padding(horizontal = Edge), Arrangement.spacedBy(16.dp)) {
    val green = MaterialTheme.colorScheme.primary
    val mark = Modifier.size(28.dp)
    when (state) {
        StepState.DONE -> Box(mark.background(green, CircleShape), Alignment.Center) { Icon(Glyphs.done, "Done", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary) }
        StepState.NOW -> Box(mark.background(green, CircleShape).padding(3.dp).background(MaterialTheme.colorScheme.background, CircleShape))
        StepState.LATER -> Box(mark.background(MaterialTheme.colorScheme.outline, CircleShape).padding(2.dp).background(MaterialTheme.colorScheme.background, CircleShape))
    }
    Column(Modifier.weight(1f)) {
        Text(title, color = if (state == StepState.LATER) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
        if (text != null) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

/** One app on its way into Work. The top belongs to where it came from, the rest to Work. */
@Composable
internal fun CopyScreen(review: ImportReview?, face: ReviewFace?, way: Way, access: InstallAccess, busy: Boolean, top: ColorScheme, notice: @Composable () -> Unit,
                        cancel: () -> Unit, allow: (String) -> Unit, permission: () -> Unit, install: (String) -> Unit) {
    val name = face?.label ?: "this app"
    var details by rememberSaveable { mutableStateOf(false) }
    var expected by rememberSaveable(review?.receipt?.sha256) { mutableStateOf("") }
    val digestFits = review != null && ImportIntegrity.acceptsDigest(expected, review.receipt.sha256)
    Column(Page.background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SpacesTheme(top) {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
                    Box(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 12.dp)) { GlyphButton(Glyphs.close, "Cancel", MaterialTheme.colorScheme.onSurface, cancel) }
                    Row(Modifier.padding(horizontal = Edge), Arrangement.spacedBy(24.dp)) {
                        TileFrame(face?.picture, 92.dp)
                        Column(Modifier.weight(1f)) {
                            Text(when (way) { Way.TO_WORK -> "Copy $name to Work"; Way.TO_PERSONAL -> "Copy $name to Personal"; Way.FILE -> "Install $name in Work" }, Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineMedium)
                            Text(when (way) { Way.TO_WORK -> "Your account and data stay in Personal."; Way.TO_PERSONAL -> "Its account and data stay in Work."; Way.FILE -> "From the file you chose." }, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Box(Modifier.padding(start = 54.dp, top = 10.dp)) { CopyTrail(62.dp, MaterialTheme.colorScheme.primary, false) }
                }
            }
            Box(Modifier.padding(start = 54.dp)) { CopyTrail(48.dp, MaterialTheme.colorScheme.primary, true) }
            Row(Modifier.padding(horizontal = Edge).padding(top = 6.dp, bottom = 28.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
                Box(Modifier.size(92.dp).dashedTile(MaterialTheme.colorScheme.primary), Alignment.Center) { Icon(if (way == Way.TO_PERSONAL) Glyphs.person else Glyphs.briefcase, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                Column(Modifier.weight(1f)) {
                    Text(if (way == Way.TO_PERSONAL) "Personal" else "Work", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                    Text(if (way != Way.FILE) "The copy starts fresh, so you sign in again." else "Its data stays apart from Personal.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Step(if (review == null) StepState.NOW else StepState.DONE, if (review == null) "Checking the app" else if (review.parts.isEmpty()) "App file checked" else "${review.files.size} app files checked")
                when (access) {
                    InstallAccess.OWN_PROTECTION -> Step(if (review == null) StepState.LATER else StepState.NOW, "Allow this install", "Work blocks new apps until you say so. The block comes back afterward, or after about 10 minutes.")
                    InstallAccess.PERMISSION_REQUIRED -> Step(StepState.NOW, "Let Spaces install apps", "Android asks for this once. Turn on “Allow from this source”, then come back.")
                    InstallAccess.ALLOWED -> Step(StepState.DONE, "Install allowed")
                    else -> Step(StepState.NOW, "Installing is blocked", "Your phone’s rules don’t allow new apps here. Spaces can’t change that.")
                }
                Step(if (access == InstallAccess.ALLOWED && review != null) StepState.NOW else StepState.LATER, "Confirm in Android")
            }
            if (review != null) Column(Modifier.padding(horizontal = Edge)) {
                TextButton({ details = !details }, Modifier.offset(x = (-12).dp).padding(top = 12.dp).heightIn(min = 48.dp)) { Text(if (details) "Hide details" else "Show details") }
                if (details) Column(Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Detail("Package", review.pkg); Detail("Version", "${review.version} · ${review.bytes} bytes"); Detail(if (review.parts.isEmpty()) "SHA-256" else "SHA-256 of the main file", review.receipt.sha256)
                    if (review.parts.isNotEmpty()) Detail("SHA-256 of the other files", review.parts.joinToString("\n") { it.receipt.sha256 })
                    Detail(if (review.signers.size == 1) "Signer" else "Signers", review.signers.joinToString("\n"))
                    Text("The file states its own signer. Compare the SHA-256 with one you trust.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(expected, { expected = it }, Modifier.fillMaxWidth(), label = { Text("Expected SHA-256 (optional)") }, isError = !digestFits,
                        supportingText = if (digestFits) null else ({ Text("This doesn’t match the file.") }))
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(top = 8.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            notice()
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = Edge))
            val ready = review != null && !busy && digestFits
            when (access) {
                InstallAccess.OWN_PROTECTION -> BigButton("Allow and continue", ready) { allow(expected) }
                InstallAccess.PERMISSION_REQUIRED -> BigButton("Open Android settings", ready, permission)
                InstallAccess.ALLOWED -> BigButton("Continue in Android", ready) { install(expected) }
                else -> BigButton("Close", true, cancel)
            }
        }
    }
}

@Composable
private fun Detail(name: String, value: String) = Column {
    Text(name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
    Text(value, style = MaterialTheme.typography.bodyMedium)
}

internal class SheetAction(val glyph: ImageVector, val title: String, val text: String?, val color: Color, val run: () -> Unit)

/** What can be done with one app, or how to add one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActionSheet(title: String, text: String, picture: (@Composable () -> Unit)?, actions: List<SheetAction>, dismiss: () -> Unit) = ModalBottomSheet(
    dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.Transparent, dragHandle = null, contentWindowInsets = { WindowInsets(0) }
) {
    Box {
        Surface(Modifier.fillMaxWidth().padding(top = if (picture != null) 48.dp else 0.dp), RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.colorScheme.onSurface) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(top = if (picture != null) 60.dp else 28.dp, bottom = 16.dp).navigationBarsPadding()) {
                Text(title, Modifier.padding(horizontal = Edge).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                Text(text, Modifier.padding(horizontal = Edge).padding(top = 2.dp, bottom = 14.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                actions.forEach { a ->
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { dismiss(); a.run() }.heightIn(min = 58.dp).padding(horizontal = Edge, vertical = 9.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                        Icon(a.glyph, null, tint = a.color)
                        Column {
                            Text(a.title, color = a.color, style = MaterialTheme.typography.titleMedium)
                            if (a.text != null) Text(a.text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        if (picture != null) Box(Modifier.padding(start = Edge).background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(33)).padding(5.dp)) { picture() }
    }
}

@Composable
internal fun BackRow(back: () -> Unit) = Box(Modifier.padding(start = 12.dp, top = 8.dp)) { GlyphButton(Glyphs.back, "Back", MaterialTheme.colorScheme.onSurface, back) }

/** A page with words and, beside its title, a picture of what it is for. */
@Composable
private fun PlainPage(title: String, back: () -> Unit, art: @Composable (Modifier) -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(
    Page.background(MaterialTheme.colorScheme.background).statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally
) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        Box(Modifier.fillMaxWidth()) {
            if (roomForArt()) art(Modifier.align(Alignment.TopEnd))
            Column {
                BackRow(back)
                Text(title, Modifier.padding(horizontal = Edge).padding(top = 20.dp, bottom = 28.dp).semantics { heading() }, style = MaterialTheme.typography.displayMedium)
            }
        }
        content()
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun SettingLine(glyph: ImageVector, name: String, end: String = "", open: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = open).heightIn(min = 64.dp).padding(horizontal = Edge), Arrangement.spacedBy(18.dp), Alignment.CenterVertically
) {
    Icon(glyph, null, tint = MaterialTheme.colorScheme.primary)
    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
    if (end.isNotEmpty()) Text(end, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

/** One choice out of a few, shown as a row of pills that wraps when text is large. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Choice(title: String, text: String, options: List<String>, chosen: Int, choose: (Int) -> Unit, end: Dp = 30.dp, more: @Composable ColumnScope.() -> Unit = {}) =
    Column(Modifier.padding(horizontal = Edge).padding(bottom = end)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        FlowRow(Modifier.padding(top = 14.dp).selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { i, name ->
                val on = i == chosen
                Text(name, Modifier.clip(CircleShape).background(if (on) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .selectable(on, role = Role.RadioButton) { choose(i) }.heightIn(min = 48.dp).wrapContentHeight().padding(horizontal = 18.dp),
                    color = if (on) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
            }
        }
        more()
    }

/** GoreeCloud UI's shared setting decides what happens. Only its look is Spaces' own. */
@Composable
private fun ScreenshotChoice(screenshots: GoreeScreenshots) {
    val now = screenshots.choices.app
    Choice("Screenshots", "Also covers screen recording and sharing. Personal and Work each have their own choice.",
        listOf("Block", "Until I leave", "Always"), GoreeScreenshotMode.entries.indexOf(now), { screenshots.choose(GoreeScreenshotMode.entries[it]) }) {
        Text(when (now) {
            GoreeScreenshotMode.Block -> "Nothing in Spaces can be captured."
            GoreeScreenshotMode.UntilLeaving -> "Blocks again when you leave Spaces or the screen turns off."
            GoreeScreenshotMode.Always -> "Anything in Spaces can be captured until you change this."
        }, Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
        if (now != GoreeScreenshotMode.Block && !screenshots.canHideFromRecents)
            Text("On this version of Android, recent apps can show the last screen while screenshots are allowed.", Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        else if (now == GoreeScreenshotMode.Always) Row(
            Modifier.fillMaxWidth().padding(top = 8.dp).toggleable(screenshots.choices.hideFromRecents, role = Role.Switch, onValueChange = screenshots::hideFromRecents).heightIn(min = 56.dp),
            Arrangement.spacedBy(16.dp), Alignment.CenterVertically
        ) {
            Text("Hide the picture in recent apps", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(screenshots.choices.hideFromRecents, null)
        }
    }
}

@Composable
internal fun SettingsScreen(screenshots: GoreeScreenshots, appearance: Int?, choose: (Int) -> Unit, freezing: (() -> Unit)?, between: (() -> Unit)?, version: String, help: () -> Unit, report: () -> Unit, about: () -> Unit, back: () -> Unit) = PlainPage("Settings", back,
    { SlidersArt(it.offset(x = 78.dp), MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.background) }) {
    // Work always looks the same, and Android 11 has no per-app choice.
    if (appearance != null) Choice("Appearance", "Spaces only, not the rest of your phone.", listOf("Match phone", "Light", "Dark"), appearance, choose)
    ScreenshotChoice(screenshots)
    if (freezing != null) SettingLine(Glyphs.freeze, "Freezing", open = freezing)
    if (between != null) SettingLine(Glyphs.swap, "Between the spaces", open = between)
    SettingLine(Glyphs.help, "Help", open = help)
    SettingLine(Glyphs.open, "Report a problem", open = report)
    SettingLine(Glyphs.info, "About Spaces", version, about)
}

@Composable
private fun Answer(question: String, answer: String) = Column(Modifier.padding(horizontal = Edge).padding(bottom = 24.dp)) {
    Text(question, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    Text(answer, Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
}

@Composable
internal fun HelpScreen(back: () -> Unit) = PlainPage("Help", back, { BubbleArt(it.offset(x = 36.dp, y = 4.dp)) }) {
    // Keeps the words clear of the bubble's tail.
    if (roomForArt()) Spacer(Modifier.height(24.dp))
    Answer("What is Work?", "A second space that Android keeps apart from yours. Apps there have their own accounts and files.")
    Answer("What does copying an app do?", "It installs the same app in Work. Nothing you did in it comes along, so you sign in again.")
    Answer("Why can’t some apps be copied?", "Apps over 512 MB are too large for now, and a few apps refuse to run as a copy. For apps that came with your phone, open Work, tap +, then Add a built-in app.")
    Answer("What does freezing do?", "The app stops running and stops notifying you, and its icon leaves your app drawer. Its data stays, and thawing brings it all back.")
    Answer("Can apps freeze by themselves?", "Yes. In Work, open Settings, then Freezing. Choose a group of apps, and Spaces freezes them after the screen turns off. To choose several apps at once, hold one in the list.")
    Answer("Can the two spaces share things?", "Yes. In Work, open Settings, then Between the spaces. You can allow sharing, links, files and contacts. Spaces keeps them off until you do.")
    Answer("How do I use a job or school account?", "Open Work, tap +, then Add an account. Some employers and schools insist on managing the work profile themselves. Their accounts may not work here.")
    Answer("How do I remove Work?", "In Android’s settings, look for the work profile and remove it. That erases every app and file in it.")
}

@Composable
internal fun AboutScreen(version: String, source: () -> Unit, back: () -> Unit) = Column(
    Page.background(MaterialTheme.colorScheme.background).statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally
) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
        BackRow(back)
        if (roomForArt()) SpacesIcon(148.dp, Modifier.padding(start = Edge, top = 12.dp).size(148.dp))
        Text("Spaces", Modifier.padding(horizontal = Edge).padding(top = 24.dp).semantics { heading() }, style = MaterialTheme.typography.displayMedium)
        Text("One device. Many spaces.", Modifier.padding(horizontal = Edge).padding(top = 4.dp, bottom = 30.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        Answer("Private by design", "No account, ads, tracking or cloud. Nothing leaves your phone.")
        Answer("Development preview", "Work profiles behave differently from phone to phone. Keep a copy of anything important.")
        Answer("Open source", "Apache License 2.0, with GoreeCloud UI (MIT) and the Figtree typeface (SIL Open Font License 1.1).")
        SettingLine(Glyphs.open, "See the source code", open = source)
        Text(version, Modifier.padding(horizontal = Edge, vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

/** A profile that someone else manages. Spaces can look, but has nothing to offer. */
@Composable
internal fun OtherWorkScreen() = Column(Page.background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState())) {
    SpaceHeader("Work", "Managed by another app", true)
    EmptyNote("Nothing to do here", "Another app looks after this work profile, so Spaces can’t change it.", { ShutArt(Modifier) })
}
