package com.repodex.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.repodex.core.Alerts
import com.repodex.core.Change
import com.repodex.core.CheckAll
import com.repodex.core.Git
import com.repodex.core.History
import com.repodex.core.PrefsStore
import com.repodex.core.RepoFetch
import com.repodex.core.Template
import com.repodex.core.Workspaces
import com.repodex.core.repoFolder
import com.repodex.engine.check.Outcome
import com.repodex.ui.AppState
import com.repodex.ui.Body
import com.repodex.ui.CardShape
import com.repodex.ui.Door
import com.repodex.ui.Field
import com.repodex.ui.Figure
import com.repodex.ui.Figures
import com.repodex.ui.Files
import com.repodex.ui.HLine
import com.repodex.ui.Heading
import com.repodex.ui.IconAction
import com.repodex.ui.Ink
import com.repodex.ui.InkIcons
import com.repodex.ui.KitButton
import com.repodex.ui.Mono
import com.repodex.ui.Panel
import com.repodex.ui.Pill
import com.repodex.ui.Screen
import com.repodex.ui.Stamp
import com.repodex.ui.Tone
import com.repodex.ui.TopInset
import com.repodex.ui.fadeTo
import com.repodex.ui.rememberHover
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Composable
fun StartScreen(app: AppState) {
    val prefs by PrefsStore.prefs.collectAsState()
    val next by app.schedule.nextRun.collectAsState()
    var making by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 34.dp, end = 34.dp, top = TopInset + 34.dp, bottom = 34.dp)) {
        val seal = Ink.Accent
        Text(
            buildAnnotatedString {
                append("Make a source, ")
                withStyle(SpanStyle(color = seal, fontStyle = FontStyle.Italic)) { append("check them all.") }
            },
            style = Ink.serif(46),
        )
        Body("Write, run and check Inkstone sources, with the engine the app reads them with.", Modifier.padding(top = 6.dp, bottom = 24.dp), color = Ink.Text2)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Door("Open a folder", "A repository on this computer", InkIcons.FolderOpen, false, Modifier.weight(1f)) { Files.pickFolder("Open a repository folder")?.let { app.open(it) } }
            Door("Get from a link", "GitHub, or any repository address", InkIcons.Link, linking, Modifier.weight(1f)) { linking = !linking; making = false }
            Door("Open one source", "A single index.js", InkIcons.FileText, false, Modifier.weight(1f)) { Files.pickSourceFile()?.let { app.open(it) } }
            Door("New source", "From a starting file", InkIcons.Brush, making, Modifier.weight(1f)) { making = !making; linking = false }
        }
        app.error?.let { Body(it, Modifier.padding(top = 10.dp), color = Ink.Bad) }
        if (making) NewSource(app) { making = false }
        if (linking) GetRepo(app) { linking = false }
        Row(Modifier.padding(top = 30.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1.15f)) {
                Heading("Recent", Modifier.padding(bottom = 10.dp))
                Panel(Modifier.fillMaxWidth(), padding = 0.dp) {
                    if (prefs.recent.isEmpty()) Body("Nothing opened yet. What you open stays on this list.", Modifier.padding(16.dp), color = Ink.Text3)
                    prefs.recent.forEachIndexed { at, path ->
                        if (at > 0) HLine()
                        Recent(app, path)
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                val repo = prefs.lastRepo
                val finished = app.checks.run.collectAsState().value.finishedAt
                val last = remember(repo, finished) { repo?.let { History.list(it).firstOrNull() } }
                Heading("Last check", Modifier.padding(bottom = 10.dp))
                if (last == null) {
                    Panel(Modifier.fillMaxWidth()) { Body("No run yet. Open a repository, then check all of its sources at once.", color = Ink.Text3) }
                } else {
                    val broken = last.reports.count { it.outcome == Outcome.Fail }
                    Figures(
                        listOf(
                            Figure("Working", "${last.reports.size - broken}") { app.screen = Screen.CheckAll },
                            Figure("Broken", "$broken", if (broken == 0) Ink.Text3 else Ink.Bad) { app.screen = Screen.CheckAll },
                        ),
                        size = 40,
                    )
                    Body("${File(last.repo).name}, ${ago(last.startedAt)}", Modifier.padding(top = 7.dp, start = 2.dp), color = Ink.Text3)
                }
                Panel(Modifier.fillMaxWidth().padding(top = 14.dp).clip(CardShape).clickable { app.screen = Screen.Alerts }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(InkIcons.Clock, null, Modifier.size(18.dp), tint = Ink.Accent)
                        Column {
                            Text("Next check on the timer", style = Ink.small.copy(color = Ink.Text3))
                            Body(
                                when {
                                    !prefs.scheduleOn -> "Off. Turn it on in Settings"
                                    next == null -> "Waiting for a repository"
                                    else -> "${clock(next!!)}, every ${prefs.scheduleHours} hours"
                                },
                            )
                        }
                    }
                }
                Heading("From a terminal", Modifier.padding(top = 24.dp, bottom = 10.dp))
                Panel(Modifier.fillMaxWidth()) {
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Mono("repodex check-all <repo> --json", color = Ink.Text2)
                            Mono("repodex run <repo> <source> browse", color = Ink.Text2)
                            Mono("repodex mcp", color = Ink.Text2)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Recent(app: AppState, path: String) {
    val file = File(path)
    val last = remember(path) { History.list(path).firstOrNull() }
    val origin = remember(path) { Workspaces.of(file)?.origin }
    val hover = rememberHover()
    Column {
        Row(
            Modifier.fillMaxWidth().background(hover.fill(Color.Transparent, Ink.Neutral)).hoverable(hover.source).clickable { app.open(file) }
                .pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val icon = when {
                origin != null -> InkIcons.Link
                file.isDirectory -> InkIcons.Folder
                else -> InkIcons.FileText
            }
            Icon(icon, null, Modifier.size(18.dp), tint = fadeTo(if (hover.isOn()) Ink.Accent else Ink.Text3, 160))
            Column(Modifier.weight(1f)) {
                val name = when {
                    file.name == "index.js" -> "${file.parentFile?.name}/index.js"
                    else -> file.name
                }
                Text(name, style = Ink.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Mono(path, color = Ink.Text3, maxLines = 1)
                origin?.let { Mono("from $it", color = Ink.Text3, maxLines = 1) }
            }
            if (!file.exists()) Stamp("missing", Tone.Bad)
            if (last != null) {
                Pill("${last.reports.count { it.outcome != Outcome.Fail }} work", Tone.Ok)
                val broken = last.reports.count { it.outcome == Outcome.Fail }
                if (broken > 0) Pill("$broken broke", Tone.Bad)
            }
            IconAction(InkIcons.Close, "Take off this list, the folder stays", Ink.Text3, size = 24) {
                PrefsStore.update { p -> p.copy(recent = p.recent - path, lastRepo = p.lastRepo.takeIf { it != path }) }
            }
        }
    }
}

@Composable
private fun GetRepo(app: AppState, done: () -> Unit) {
    val scope = rememberCoroutineScope()
    val prefs by PrefsStore.prefs.collectAsState()
    var url by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val origin = RepoFetch.originOf(url)
    Panel(Modifier.fillMaxWidth().padding(top = 12.dp), padding = 18.dp) {
        Heading("Get a repository", Modifier.padding(bottom = 4.dp), size = 22)
        Body(
            "A GitHub page or owner/name is cloned with git, so you can commit and push. Any other link to a folder with versioning.json is downloaded file by file. Either way it becomes a normal folder you can edit.",
            color = Ink.Text3,
        )
        Field(url, { url = it }, Modifier.fillMaxWidth().padding(top = 8.dp), placeholder = "https://github.com/owner/repo", mono = true)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(InkIcons.Folder, null, Modifier.size(15.dp), tint = Ink.Text2)
            Mono(origin?.let { java.io.File(prefs.repoFolder, it.name).path } ?: prefs.repoFolder.path, Modifier.weight(1f), color = Ink.Text2, maxLines = 1)
            KitButton("Change folder") { Files.pickFolder("Where should repositories go?")?.let { f -> PrefsStore.update { it.copy(workspaceRoot = f.absolutePath) } } }
            KitButton(if (busy) "Getting" else "Get", InkIcons.Link, primary = true, enabled = !busy && origin != null) {
                busy = true
                scope.launch {
                    val result = app.getRepo(url, prefs.repoFolder) { status = it }
                    busy = false
                    status = result
                    if (app.screen == Screen.Sources) done()
                }
            }
        }
        val how = when {
            origin is com.repodex.core.Origin.GitHub && Git.installed -> "git clone of ${origin.owner}/${origin.repo}"
            origin is com.repodex.core.Origin.GitHub -> "zip of ${origin.owner}/${origin.repo}, git is not installed"
            origin != null -> "download of every source listed in versioning.json"
            else -> null
        }
        (status ?: how)?.let { Body(it, Modifier.padding(top = 6.dp), color = Ink.Text2) }
    }
}

@Composable
private fun NewSource(app: AppState, done: () -> Unit) {
    var id by remember { mutableStateOf("") }
    var site by remember { mutableStateOf("https://") }
    var problem by remember { mutableStateOf<String?>(null) }
    Panel(Modifier.fillMaxWidth().padding(top = 12.dp), padding = 18.dp) {
        Heading("New source", Modifier.padding(bottom = 10.dp), size = 22)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(id, { id = it }, Modifier.weight(1f), placeholder = "id, such as mysite")
            Field(site, { site = it }, Modifier.weight(2f), placeholder = "https://the-site.com")
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            KitButton("Pick a folder and create", primary = true, enabled = id.isNotBlank()) {
                val parent = Files.pickFolder("Where should the source folder go?") ?: return@KitButton
                runCatching { Template.create(parent, id, site) }
                    .onSuccess { app.open(it, Screen.Playground); done() }
                    .onFailure { problem = it.message }
            }
            problem?.let { Body(it, color = Ink.Bad) }
        }
    }
}

fun ago(at: Long): String {
    val minutes = (System.currentTimeMillis() - at) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 48 * 60 -> "${minutes / 60} h ago"
        else -> "${minutes / 1440} days ago"
    }
}

fun clock(at: Long): String = java.time.format.DateTimeFormatter.ofPattern("EEE HH:mm")
    .format(java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()))
