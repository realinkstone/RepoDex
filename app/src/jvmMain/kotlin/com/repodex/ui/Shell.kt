package com.repodex.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.repodex.core.Alerts
import com.repodex.core.Change
import com.repodex.core.CheckAll
import com.repodex.core.PrefsStore
import com.repodex.core.RowStatus
import com.repodex.engine.check.Outcome
import com.repodex.engine.net.ExchangeKind
import com.repodex.ui.blocks.BlocksScreen
import com.repodex.ui.editor.EditorScreen
import com.repodex.ui.screens.ChangesScreen
import com.repodex.ui.screens.CheckAllScreen
import com.repodex.ui.screens.ConsoleScreen
import com.repodex.ui.screens.NetworkScreen
import com.repodex.ui.screens.PlaygroundScreen
import com.repodex.ui.screens.SelectorScreen
import com.repodex.ui.screens.SourcesScreen
import com.repodex.ui.screens.StartScreen
import com.repodex.ui.settings.SettingsScreen
import kotlinx.coroutines.flow.update

private class RailGroup(val title: String, val screens: List<Screen>)

// The screens of the sidebar, by what they are for.
private val Groups = listOf(
    RailGroup("Make", listOf(Screen.Start, Screen.Sources, Screen.Editor, Screen.Blocks, Screen.Playground)),
    RailGroup("Check", listOf(Screen.CheckAll, Screen.Changes)),
    RailGroup("Look inside", listOf(Screen.Network, Screen.Console, Screen.Selector)),
)
private val Listed = Groups.flatMap { it.screens }

// Under this width the sidebar keeps to its icons, so the screen beside it has room.
private val NarrowWindow = 1080.dp

// The screen a number key opens with Ctrl: 1 to 9, then 0.
fun screenOfDigit(digit: Int): Screen? = Listed.getOrNull((digit + 9) % 10)

private fun keyOf(screen: Screen): String? = Listed.indexOf(screen).takeIf { it >= 0 }?.let { Keys.short("Ctrl+${(it + 1) % 10}") }

// The window: the sidebar on the left and the picked screen beside it.
@Composable
fun Shell(app: AppState) {
    val prefs by PrefsStore.prefs.collectAsState()
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.Surface)) {
        val narrow = maxWidth < NarrowWindow
        Row(Modifier.fillMaxSize()) {
            Sidebar(app, small = narrow || prefs.smallSidebar, canGrow = !narrow)
            VLine()
            Crossfade(app.screen, Modifier.weight(1f).fillMaxHeight(), tween(140), label = "screen") { screen ->
                when (screen) {
                    Screen.Start -> StartScreen(app)
                    Screen.Sources -> SourcesScreen(app)
                    Screen.Editor -> EditorScreen(app)
                    Screen.Blocks -> BlocksScreen(app)
                    Screen.Changes -> ChangesScreen(app)
                    Screen.Playground -> PlaygroundScreen(app)
                    Screen.CheckAll -> CheckAllScreen(app)
                    Screen.Network -> NetworkScreen(app)
                    Screen.Console -> ConsoleScreen(app)
                    Screen.Selector -> SelectorScreen(app)
                    Screen.Alerts -> SettingsScreen(app)
                }
            }
        }
        Toast(app)
    }
}

@Composable
private fun Sidebar(app: AppState, small: Boolean, canGrow: Boolean) {
    val width by animateDpAsState(if (small) 76.dp else 240.dp, tween(240, easing = FastOutSlowInEasing), label = "sidebar")
    val side = if (small) 14.dp else 16.dp
    Column(Modifier.width(width).fillMaxHeight().background(Ink.Side).clipToBounds().padding(top = TopInset + 16.dp, bottom = 12.dp)) {
        Brand(small, canGrow, Modifier.padding(horizontal = side))
        Spacer(Modifier.height(14.dp))
        GoTo(app, small, Modifier.padding(horizontal = side))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = side)) {
            Spacer(Modifier.height(14.dp))
            if (!small) RepoCard(app)
            Groups.forEach { group ->
                if (small) Spacer(Modifier.height(10.dp)) else Label(group.title, Modifier.padding(start = 2.dp, top = 18.dp))
                group.screens.forEach { SideItem(app, it, small) }
            }
        }
        HLine(Modifier.padding(horizontal = side))
        Spacer(Modifier.height(8.dp))
        if (small) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SideItem(app, Screen.Alerts, small = true, Modifier.padding(horizontal = side))
                ThemeSwitch()
            }
        } else {
            Row(Modifier.padding(horizontal = side), verticalAlignment = Alignment.CenterVertically) {
                SideItem(app, Screen.Alerts, small = false, Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                ThemeSwitch()
            }
        }
    }
}

// The mark and the name in serif, with the button that folds the sidebar.
@Composable
private fun Brand(small: Boolean, canGrow: Boolean, modifier: Modifier) {
    val fold = { PrefsStore.update { it.copy(smallSidebar = !it.smallSidebar) } }
    if (small) {
        Box(modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.Center) {
            val mark: @Composable () -> Unit = { MarkIcon(Modifier.size(30.dp).clip(Corner).clickable(enabled = canGrow, onClick = fold)) }
            if (canGrow) Tip("Unfold the sidebar") { mark() } else mark()
        }
        return
    }
    Row(modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
        MarkIcon(Modifier.size(30.dp))
        Text("RepoDex", Modifier.padding(start = 9.dp).weight(1f), style = Ink.serif(26), maxLines = 1)
        IconAction(InkIcons.Sidebar, "Fold the sidebar", Ink.Text3, onClick = fold)
    }
}

// The search of everything, drawn as a field.
@Composable
private fun GoTo(app: AppState, small: Boolean, modifier: Modifier) {
    val hover = rememberHover()
    val edge = if (hover.isOn()) Ink.Accent else Ink.Line2
    val base = modifier.fillMaxWidth().height(34.dp).clip(PillShape).background(Ink.Raised).border(1.dp, edge, PillShape)
        .hoverable(hover.source).clickable { app.palette = true }.pointerHoverIcon(PointerIcon.Hand)
    if (small) {
        Tip("Go to anything   ${Keys.short("Ctrl+K")}") { Box(base, contentAlignment = Alignment.Center) { Icon(InkIcons.Search, "Go to anything", Modifier.size(16.dp), tint = Ink.Text2) } }
        return
    }
    Row(base.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(InkIcons.Search, null, Modifier.size(15.dp), tint = Ink.Text3)
        Text("Go to anything", Modifier.padding(start = 9.dp).weight(1f), style = Ink.small.copy(color = Ink.Text3), maxLines = 1)
        Text(Keys.short("Ctrl+K"), style = Ink.label)
    }
}

// What is open and how it does: the last check in figures, or the running one with its progress.
@Composable
private fun RepoCard(app: AppState) {
    val opened by app.opened.collectAsState()
    val run by app.checks.run.collectAsState()
    val hover = rememberHover()
    val glow = Ink.Accent
    val done = run.rows.count { it.status == RowStatus.Done }
    val broken = run.rows.count { it.report?.outcome == Outcome.Fail }
    val repo = opened
    Column(
        Modifier.fillMaxWidth().clip(CardShape).background(Ink.Raised)
            .drawBehind {
                val corner = Offset(size.width, 0f)
                drawRect(Brush.radialGradient(listOf(glow.copy(alpha = 0.20f), Color.Transparent), corner, size.width * 0.8f))
            }
            .border(1.dp, if (hover.isOn()) Ink.Line2 else Ink.Line, CardShape).hoverable(hover.source).pointerHoverIcon(PointerIcon.Hand)
            .clickable {
                app.screen = when {
                    run.running -> Screen.CheckAll
                    repo == null -> Screen.Start
                    repo.isRepo -> Screen.Sources
                    else -> Screen.Playground
                }
            }
            .padding(14.dp),
    ) {
        Text((if (run.running) "Checking" else if (repo == null) "Nothing open" else "Open now").uppercase(), style = Ink.label)
        Text(
            repo?.title ?: "Open a repository",
            Modifier.padding(top = 5.dp),
            style = Ink.body.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val line = when {
            run.running -> "$done of ${run.rows.size} sources"
            repo == null -> "A folder, a link or one file"
            !repo.isRepo -> "One source"
            done >= repo.sources.size && broken > 0 -> "${repo.sources.size} sources, $broken broken"
            done >= repo.sources.size -> "${repo.sources.size} sources, none broken"
            else -> "${repo.sources.size} sources"
        }
        Text(line, Modifier.padding(top = 2.dp), style = Ink.small, maxLines = 1)
        if (run.running && run.rows.isNotEmpty()) InkProgress(done.toFloat() / run.rows.size, Modifier.padding(top = 10.dp))
    }
}

// The small mark a screen shows in the sidebar while something there wants a look.
@Composable
private fun badgeOf(app: AppState, screen: Screen): Color? = when (screen) {
    Screen.CheckAll -> {
        val run by app.checks.run.collectAsState()
        when {
            run.running -> Ink.Accent
            run.rows.any { it.change == Change.NewlyBroken } -> Ink.Bad
            else -> null
        }
    }
    Screen.Network -> {
        val requests by app.network.exchanges.collectAsState()
        val trouble = requests.takeLast(50).any { it.kind == ExchangeKind.Failed || it.kind == ExchangeKind.Blocked || (it.status ?: 0) >= 400 }
        if (trouble) Ink.Warn else null
    }
    else -> null
}

// One screen on the rail: its icon on a tile that tilts under the mouse, its name, and its key while the mouse is on it.
@Composable
private fun SideItem(app: AppState, screen: Screen, small: Boolean, modifier: Modifier = Modifier) {
    val picked = app.screen == screen
    val hover = rememberHover()
    val on = hover.isOn()
    val tilt by animateFloatAsState(if (on && !picked) -6f else 0f, tween(200), label = "tilt")
    val badge = badgeOf(app, screen)
    val key = if (screen == Screen.Alerts) Keys.short("Ctrl+,") else keyOf(screen)
    val tint by animateColorAsState(if (picked) Ink.Accent else if (on) Ink.Text1 else Ink.Text3, tween(120), label = "tint")
    val tile: @Composable () -> Unit = {
        Box {
            Box(
                Modifier.size(if (small) 34.dp else 28.dp).graphicsLayer { rotationZ = tilt }.clip(TileShape)
                    .background(if (picked) Ink.Picked else Ink.Raised)
                    .border(1.dp, if (picked) Ink.Accent.copy(alpha = 0.45f) else Ink.Line, TileShape),
                contentAlignment = Alignment.Center,
            ) { Icon(screen.icon, if (small) screen.title else null, Modifier.size(if (small) 18.dp else 16.dp), tint = tint) }
            if (badge != null) Box(Modifier.align(Alignment.TopEnd).offset(2.dp, (-2).dp).size(8.dp).clip(CircleShape).background(badge))
        }
    }
    if (small) {
        Tip(listOfNotNull(screen.title, key).joinToString("   ")) {
            Box(
                modifier.fillMaxWidth().padding(vertical = 3.dp).hoverable(hover.source).clickable(hover.source, null) { app.screen = screen }.pointerHoverIcon(PointerIcon.Hand),
                contentAlignment = Alignment.Center,
            ) { tile() }
        }
        return
    }
    Row(modifier.fillMaxWidth().height(38.dp).railMark(picked), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.fillMaxWidth().fillMaxHeight().padding(start = 1.dp).clip(RailShape)
                .background(Brush.horizontalGradient(listOf(if (picked) Ink.Picked else hover.fill(Color.Transparent, Ink.Neutral), Color.Transparent)))
                .hoverable(hover.source).clickable { app.screen = screen }.pointerHoverIcon(PointerIcon.Hand).padding(start = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tile()
            Text(
                screen.title,
                Modifier.padding(start = 11.dp).weight(1f),
                style = Ink.body.copy(color = if (picked || on) Ink.Text1 else Ink.Text2, fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (on && key != null) Text(key, style = Ink.label)
        }
    }
}

private val TileShape = RoundedCornerShape(8.dp)
