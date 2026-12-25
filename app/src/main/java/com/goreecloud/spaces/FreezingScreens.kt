package com.goreecloud.spaces

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A page whose picture stands above its title. */
@Composable
internal fun TallPage(title: String, back: () -> Unit, artHeight: Dp, art: @Composable (Modifier) -> Unit, notice: @Composable () -> Unit,
                      bottom: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = Box(Page.background(MaterialTheme.colorScheme.background)) {
    Column(Page.statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            Box(Modifier.fillMaxWidth()) {
                BackRow(back)
                if (roomForArt()) art(Modifier.align(Alignment.TopEnd).padding(top = 8.dp))
                Text(title, Modifier.padding(horizontal = Edge).padding(top = if (roomForArt()) artHeight + 20.dp else 72.dp, bottom = 20.dp).semantics { heading() }, style = MaterialTheme.typography.displayMedium)
            }
            content()
            Spacer(Modifier.height(if (bottom != null) 120.dp else 40.dp))
        }
    }
    // A solid strip, so words never show behind the button.
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.widthIn(max = 640.dp).padding(bottom = 12.dp).then(if (bottom == null) Modifier.navigationBarsPadding() else Modifier)) { notice() }
        if (bottom != null) Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(top = 8.dp, bottom = 16.dp), Alignment.Center) {
            Box(Modifier.widthIn(max = 640.dp)) { bottom() }
        }
    }
}

/** One thing that is on or off, with what that means. The whole row can be tapped. */
@Composable
internal fun Toggle(title: String, text: String, on: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, enabled, Role.Switch, onValueChange = change).padding(horizontal = Edge, vertical = 12.dp),
    Arrangement.spacedBy(20.dp), Alignment.CenterVertically
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, Modifier.padding(top = 2.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
    Switch(on, null, enabled = enabled)
}

@Composable
internal fun ActionLine(glyph: ImageVector, title: String, text: String, enabled: Boolean = true, run: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(enabled, role = Role.Button, onClick = run).padding(horizontal = Edge, vertical = 12.dp).heightIn(min = 48.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically
) {
    Icon(glyph, null)
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

internal data class FreezingState(val group: Set<String>, val minutes: Int, val sparing: Boolean, val icons: Boolean = false)

@Composable
internal fun FreezingScreen(state: FreezingState, apps: List<AppEntry>, busy: Boolean, notice: @Composable () -> Unit, back: () -> Unit, change: () -> Unit,
                            minutes: (Int) -> Unit, sparing: (Boolean) -> Unit, button: () -> Unit, widget: () -> Unit, icons: (Boolean) -> Unit, freeze: () -> Unit) {
    val members = apps.filter { it.pkg in state.group }
    TallPage("Freezing", back, 206.dp, { LockedFlakeArt(it.padding(end = 12.dp), MaterialTheme.colorScheme.background) }, notice, {
        Button(freeze, Modifier.padding(horizontal = Edge).fillMaxWidth().heightIn(min = 56.dp), enabled = !busy && members.any { !it.frozen },
            colors = ButtonDefaults.buttonColors(SpacesColors.ice, SpacesColors.onIce)) {
            Text(if (members.isNotEmpty() && members.all { it.frozen }) "The group is frozen" else "Freeze the group now", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = change).padding(horizontal = Edge, vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            if (members.isNotEmpty() && roomForArt()) Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) { members.take(3).forEach { AppTile(it.pkg, 44.dp, it.frozen) } }
            Column(Modifier.weight(1f)) {
                Text("Freeze group", style = MaterialTheme.typography.titleMedium)
                Text(if (members.isEmpty()) "No apps chosen yet" else count(members.size), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            Text(if (members.isEmpty()) "Choose" else "Change", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(16.dp))
        Choice("When the screen turns off", "Freezes the group for you, unless you turn the screen on again first.", listOf("Off", "At once", "5 min", "30 min"), FreezePlan.CHOICES.indexOf(state.minutes), { minutes(FreezePlan.CHOICES[it]) }, end = 10.dp)
        Toggle("Leave apps in use alone", "Such as music that is playing or the app you had open. Android asks you to let Spaces see which apps are in use.", state.sparing, state.minutes != FreezePlan.OFF, sparing)
        ActionLine(Glyphs.home, "Add a freeze button", "On your home screen, to freeze the group in one tap", members.isNotEmpty(), button)
        ActionLine(Glyphs.widget, "Add the widget", "On your home screen, to see the group and freeze or thaw it", run = widget)
        Toggle("Show app icons in the widget", "Anyone near your phone can see them. App names never show.", state.icons, change = icons)
    }
}

/** What Android lets Spaces change about one app in Work. */
internal data class MoreState(val hasWidgets: Boolean, val widgets: Boolean, val connected: Boolean)

@Composable
internal fun MoreScreen(app: AppEntry, more: MoreState, member: Boolean, notice: @Composable () -> Unit, back: () -> Unit,
                        group: (Boolean) -> Unit, widgets: (Boolean) -> Unit, connect: (Boolean) -> Unit, home: () -> Unit, copy: (() -> Unit)?) = Box(Page.background(MaterialTheme.colorScheme.background)) {
    Column(Page.statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            BackRow(back)
            Box(Modifier.padding(start = Edge, top = 12.dp)) { AppTile(app.pkg, 92.dp, app.frozen) }
            Text(app.label, Modifier.padding(horizontal = Edge).padding(top = 14.dp, bottom = 14.dp).semantics { heading() }, style = MaterialTheme.typography.displayMedium)
            Toggle("In the freeze group", "Freezes with the others, by button or when the screen turns off.", member, change = group)
            Toggle("Widgets on your home screen", if (more.hasWidgets) "Lets Personal show this app’s widgets, with what is in them." else "This app has no widgets.", more.widgets, more.hasWidgets, widgets)
            Toggle("Connect with Personal", "Lets the two copies of ${app.label} talk to each other, if ${app.label} supports it. Android asks you too.", more.connected, change = connect)
            HorizontalDivider(Modifier.padding(horizontal = Edge, vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
            ActionLine(Glyphs.home, "Put on the home screen", "Thaws it if needed, then opens it", run = home)
            if (copy != null) ActionLine(Glyphs.copy, "Copy to Personal", "The app only. Its account and data stay here.", run = copy)
            Spacer(Modifier.height(120.dp))
        }
    }
    Box(Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).navigationBarsPadding().padding(bottom = 20.dp)) { notice() }
}

@Composable
internal fun BetweenScreen(state: CrossingState, notice: @Composable () -> Unit, back: () -> Unit, change: (CrossingState) -> Unit, payments: (Boolean) -> Unit) =
    TallPage("Between the spaces", back, 150.dp, { BridgeArt(it.padding(end = 12.dp)) }, notice) {
        Text("Spaces keeps these off until you turn them on.", Modifier.padding(horizontal = Edge).padding(bottom = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        Toggle("Share and open links", "Offers apps in the other space when you share something or tap a link.", state.share) { change(state.copy(share = it)) }
        Toggle("Browse files", "When you open or save a file, you can pick one in the other space. Each file you pick, no more.", state.files) { change(state.copy(files = it)) }
        Toggle("Show Work contacts in Personal", "For caller names and searches.", state.contacts) { change(state.copy(contacts = it)) }
        Toggle("Contactless payments in Work", "Some phones only offer a payment app in Work if Personal has one too. This adds a stand-in that can’t pay.", state.payments, change = payments)
    }

/** Several apps at once. Also used to choose the freeze group. */
@Composable
internal fun PickScreen(title: String, close: ImageVector, closeLabel: String, apps: List<AppEntry>, chosen: Set<String>, stop: () -> Unit, toggle: (AppEntry) -> Unit,
                        all: () -> Unit, notice: @Composable () -> Unit, bar: @Composable () -> Unit) = Box(Page.background(MaterialTheme.colorScheme.background)) {
    LazyColumn(Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxHeight().statusBarsPadding(), contentPadding = PaddingValues(bottom = 148.dp)) {
        item {
            Box(Modifier.fillMaxWidth()) {
                if (roomForArt()) BriefcaseArt(Modifier.align(Alignment.TopEnd).offset(x = if (wide()) 0.dp else 34.dp).size(204.dp, 176.dp), MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.background)
                Column(Modifier.padding(end = if (roomForArt()) 176.dp else 0.dp)) {
                    Box(Modifier.padding(start = 12.dp, top = 8.dp)) { GlyphButton(close, closeLabel, MaterialTheme.colorScheme.onSurface, stop) }
                    Text(title, Modifier.padding(start = Edge, top = 16.dp).heightIn(min = 100.dp).semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                }
            }
            Box(Modifier.padding(start = Edge)) { WordButton(if (apps.all { it.pkg in chosen }) "Select none" else "Select all", all) }
        }
        items(apps, key = { it.pkg }) { app ->
            val on = app.pkg in chosen
            Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { toggle(app) }.padding(start = Edge, end = 24.dp).heightIn(min = 76.dp).padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                AppTile(app.pkg, 52.dp, app.frozen)
                Column(Modifier.weight(1f)) {
                    Text(app.label, style = MaterialTheme.typography.titleMedium)
                    Text(if (app.frozen) "Frozen" else "Active", color = if (app.frozen) SpacesColors.ice else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                Box(Modifier.size(30.dp).then(if (on) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape) else Modifier.background(SpacesColors.softSlate, CircleShape).padding(2.dp).background(MaterialTheme.colorScheme.background, CircleShape)), Alignment.Center) {
                    if (on) Icon(Glyphs.done, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
    Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).navigationBarsPadding().padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { notice(); bar() }
}

@Composable
internal fun PickBar(busy: Boolean, freeze: () -> Unit, thaw: () -> Unit, group: () -> Unit, remove: () -> Unit) =
    Surface(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), RoundedCornerShape(28.dp), SpacesColors.deepSlate, Color.White) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            for ((glyph, name, color, run) in listOf(PickAction(Glyphs.freeze, "Freeze", SpacesColors.ice, freeze), PickAction(Glyphs.sun, "Thaw", Color.White, thaw),
                PickAction(Glyphs.group, "Freeze group", Color.White, group), PickAction(Glyphs.remove, "Remove", MaterialTheme.colorScheme.error, remove)))
                Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).clickable(!busy, role = Role.Button, onClick = run).heightIn(min = 64.dp).padding(vertical = 8.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                    Icon(glyph, null, tint = color)
                    Text(name, Modifier.padding(top = 4.dp), color = color, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                }
        }
    }
private data class PickAction(val glyph: ImageVector, val name: String, val color: Color, val run: () -> Unit)
