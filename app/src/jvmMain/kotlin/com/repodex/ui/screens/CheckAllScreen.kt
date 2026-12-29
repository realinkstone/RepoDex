package com.repodex.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import com.repodex.core.Alerts
import com.repodex.core.Browser
import com.repodex.core.Change
import com.repodex.core.History
import com.repodex.core.PrefsStore
import com.repodex.core.Report
import com.repodex.core.RowStatus
import com.repodex.core.RunRow
import com.repodex.core.SourceFilter
import com.repodex.core.took
import com.repodex.engine.check.Outcome
import com.repodex.ui.AppState
import com.repodex.ui.Body
import com.repodex.ui.Choice
import com.repodex.ui.DropChip
import com.repodex.ui.DropLine
import com.repodex.ui.EmptyState
import com.repodex.ui.Field
import com.repodex.ui.Figure
import com.repodex.ui.Figures
import com.repodex.ui.Files
import com.repodex.ui.HLine
import com.repodex.ui.Ink
import com.repodex.ui.InkIcons
import com.repodex.ui.InkProgress
import com.repodex.ui.KitButton
import com.repodex.ui.Label
import com.repodex.ui.Mono
import com.repodex.ui.Panel
import com.repodex.ui.Pill
import com.repodex.ui.Screen
import com.repodex.ui.ScreenBar
import com.repodex.ui.Stamp
import com.repodex.ui.Tone
import com.repodex.ui.rememberHover
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select

private val filters = listOf("All", "Bot checks", "Broken", "Newly broken", "Fixed", "Flaky", "Warnings", "Working")

@Composable
fun CheckAllScreen(app: AppState) {
    val opened by app.opened.collectAsState()
    val run by app.checks.run.collectAsState()
    val prefs by PrefsStore.prefs.collectAsState()
    var filter by remember { mutableStateOf("All") }
    var find by remember { mutableStateOf("") }
    var place by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    var showRuns by remember { mutableStateOf(false) }
    val repo = opened?.takeIf { it.isRepo }
    Column(Modifier.fillMaxSize()) {
        ScreenBar("Check all", repo?.let { "${it.title}, ${it.sources.size} sources" } ?: "open a repository first") {
            DropChip("${prefs.parallel} at once", active = false, width = 170.dp) { close ->
                listOf(2, 4, 8, 16, 24).forEach { n -> DropLine("$n at once", prefs.parallel == n) { PrefsStore.update { it.copy(parallel = n) }; close() } }
            }
            DropChip(if (prefs.fullCheckAll) "Full check" else "Quick check", active = false, width = 230.dp) { close ->
                DropLine("Full, every method", prefs.fullCheckAll) { PrefsStore.update { it.copy(fullCheckAll = true) }; close() }
                DropLine("Quick, search only", !prefs.fullCheckAll) { PrefsStore.update { it.copy(fullCheckAll = false) }; close() }
            }
            KitButton("Runs", InkIcons.History) { showRuns = !showRuns }
            if (run.running) {
                KitButton("Stop", InkIcons.Stop) { app.checks.stop() }
            } else {
                KitButton("Check all", InkIcons.Play, primary = true, enabled = repo != null) {
                    repo?.let { app.checks.start(it.path.absolutePath, it.sources) }
                }
            }
        }
        if (showRuns && repo != null) Runs(app, repo.path.absolutePath) { showRuns = false }
        Column(Modifier.fillMaxSize().padding(start = 26.dp, end = 22.dp, bottom = 14.dp)) {
            val rows = run.rows
            val done = rows.filter { it.status == RowStatus.Done }
            if (rows.isEmpty()) {
                EmptyState(InkIcons.Seal, "No run yet", if (repo == null) "Open a repository on Start, then check every source in it at once." else "Every source runs in an engine of its own. The run is saved as it goes.") {
                    if (repo == null) KitButton("Go to Start", primary = true) { app.screen = Screen.Start }
                }
                return@Column
            }
            fun figure(label: String, count: Int, color: Color?, name: String) =
                Figure(label, "$count", if (count == 0) Ink.Text3 else color) { filter = if (filter == name) "All" else name }
            Figures(
                listOf(
                    figure("Working", done.count { it.report?.outcome != Outcome.Fail }, null, "Working"),
                    figure("Newly broken", rows.count { it.change == Change.NewlyBroken }, Ink.Bad, "Newly broken"),
                    figure("Broken", rows.count { it.report?.outcome == Outcome.Fail }, Ink.Bad, "Broken"),
                    figure("Fixed", rows.count { it.change == Change.Fixed }, Ink.Ok, "Fixed"),
                    Figure("Waiting", rows.count { it.status == RowStatus.Waiting }.toString(), Ink.Text3.takeIf { !run.running }),
                    if (run.running) Figure("Running now", rows.count { it.status == RowStatus.Running }.toString(), Ink.Accent) else Figure("Took", time(run)),
                ),
            )
            if (run.running) InkProgress(done.size.toFloat() / rows.size, Modifier.padding(top = 12.dp))
            Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    filters.forEach { f -> Choice(f, filter == f) { filter = f } }
                }
                val placeNames = remember(repo) { repo?.sources.orEmpty().map { SourceFilter.categoryOf(it) }.distinct().sorted() }
                if (placeNames.size > 1) {
                    DropChip(place ?: "Every category", active = place != null, width = 200.dp) { close ->
                        DropLine("Every category", place == null) { place = null; close() }
                        placeNames.forEach { p -> DropLine(p, place == p) { place = p; close() } }
                    }
                }
                Field(find, { find = it }, Modifier.width(200.dp), placeholder = "Find a source", search = true)
            }
            val places = remember(repo) { repo?.sources.orEmpty().associate { it.entry.id to SourceFilter.categoryOf(it) } }
            val shown = rows.filter { matches(it, filter) && (place == null || places[it.entry.id] == place) && (find.isBlank() || find.lowercase() in "${it.entry.id} ${it.entry.name}".lowercase()) }
                .sortedWith(compareBy({ order(it) }, { it.entry.id }))
            Panel(Modifier.weight(1f).fillMaxWidth(), padding = 0.dp) {
                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 11.dp, bottom = 4.dp)) {
                    Label("Source", Modifier.width(230.dp))
                    Label("Result", Modifier.width(130.dp))
                    Label("First problem", Modifier.weight(1f))
                    Label("Time")
                }
                LazyColumn(Modifier.weight(1f)) {
                    items(shown, key = { it.entry.id }) { row ->
                        HLine()
                        RowLine(app, row, open == row.entry.id) { open = if (open == row.entry.id) null else row.entry.id }
                        if (open == row.entry.id) Steps(app, row)
                    }
                    if (shown.isEmpty()) item { HLine(); Body("Nothing here with this filter.", Modifier.padding(16.dp), color = Ink.Text3) }
                }
            }
            Footer(app, run, rows)
        }
    }
}

@Composable
private fun RowLine(app: AppState, row: RunRow, open: Boolean, onClick: () -> Unit) {
    val hover = rememberHover()
    Row(
        Modifier.fillMaxWidth().background(if (open) Ink.Picked else hover.fill(Color.Transparent, Ink.Neutral)).hoverable(hover.source).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(230.dp).padding(end = 12.dp)) {
            Text(row.entry.name, style = Ink.body.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Mono(row.entry.id, color = Ink.Text3, maxLines = 1)
        }
        Box(Modifier.width(130.dp)) { StatusStamp(row) }
        val report = row.report
        Body(
            when {
                row.status == RowStatus.Running -> "${row.step}..."
                report == null -> ""
                else -> report.summary
            },
            Modifier.weight(1f),
            color = if (report?.outcome == Outcome.Fail) Ink.Text1 else Ink.Text2,
            maxLines = 1,
        )
        if (row.status == RowStatus.Done && report?.needsPass == true) {
            val waiting = row.entry.id in app.passing
            KitButton(if (waiting) "Window open" else "Pass check", InkIcons.Shield, Modifier.padding(horizontal = 8.dp), primary = true, enabled = !waiting) { passCheck(app, row) }
        }
        Text(
            report?.let { if (it.millis < 60_000) "%.1fs".format(it.millis / 1000.0) else took(it.millis) } ?: "",
            Modifier.width(66.dp),
            style = Ink.code.copy(color = Ink.Text3, textAlign = TextAlign.End),
            maxLines = 1,
        )
    }
}

// Shows the page with the bot check in a window, which closes once the check is passed, then checks the source again in its row.
// The list stays on screen and each source has a window of its own, so the next check can be passed at the same time.
private fun passCheck(app: AppState, row: RunRow) {
    val source = app.opened.value?.sources?.firstOrNull { it.entry.id == row.entry.id } ?: return
    val url = row.report?.passAt ?: source.entry.website ?: return
    val broker = Browser.broker ?: return
    val id = source.entry.id
    if (id in app.passing) return
    app.passing += id
    app.scope.launch {
        try {
            broker.solve(url)
        } catch (_: Exception) {
        } finally {
            app.passing -= id
        }
        app.checks.recheck(source)
        app.session.value?.takeIf { it.source.entry.id == id }?.reload()
    }
}

@Composable
private fun StatusStamp(row: RunRow) {
    when {
        row.status == RowStatus.Waiting -> Stamp("waiting", Tone.Off)
        row.status == RowStatus.Running -> Stamp("running", Tone.Accent)
        else -> when (row.change) {
            Change.NewlyBroken -> Stamp("newly broken", Tone.Bad)
            Change.StillBroken -> Stamp("still broken", Tone.Bad)
            Change.New -> Stamp("broken", Tone.Bad)
            Change.Fixed -> Stamp("fixed", Tone.Ok)
            Change.Flaky -> Stamp("flaky", Tone.Warn)
            Change.Warn -> Stamp("warning", Tone.Warn)
            else -> Stamp("working", Tone.Ok)
        }
    }
}

@Composable
private fun Steps(app: AppState, row: RunRow) {
    val report = row.report ?: return
    Column(Modifier.fillMaxWidth().background(Ink.Bg).padding(horizontal = 16.dp, vertical = 10.dp)) {
        report.steps.forEach { step ->
            Row(Modifier.padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Stamp(step.outcome.name.lowercase(), when (step.outcome) {
                    Outcome.Fail -> Tone.Bad
                    Outcome.Warn -> Tone.Warn
                    Outcome.Pass -> Tone.Ok
                    Outcome.Skip -> Tone.Off
                })
                Mono(step.name, Modifier.width(150.dp), color = Ink.Text2, maxLines = 1)
                Body(step.detail, Modifier.weight(1f), maxLines = 2)
                if (step.millis > 0) Mono("${step.millis} ms", color = Ink.Text3)
            }
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Body("${report.requests} requests, try ${report.attempts}", color = Ink.Text3)
            Body("Open in Playground", Modifier.clickable {
                app.opened.value?.sources?.firstOrNull { it.entry.id == row.entry.id }?.let { app.select(it) }
                app.screen = Screen.Playground
            }, color = Ink.Accent)
        }
    }
}

@Composable
private fun Footer(app: AppState, run: com.repodex.core.RunState, rows: List<RunRow>) {
    val running = run.running
    val left = rows.count { it.status != RowStatus.Done }
    val broke = rows.filter { it.change == Change.NewlyBroken }
    val failed = rows.filter { it.report?.outcome == Outcome.Fail }
    if (rows.isEmpty()) return
    Panel(Modifier.fillMaxWidth().padding(top = 10.dp), border = if (broke.isNotEmpty()) Ink.Bad.copy(alpha = 0.45f) else Ink.Line) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(InkIcons.Bell, null, Modifier.width(16.dp), tint = if (broke.isNotEmpty()) Ink.Bad else Ink.Text3)
            Body(
                when {
                    running -> "Checking. Each source runs in its own engine, so one stuck source cannot stop the rest. The run is saved as it goes."
                    run.cutShort -> "This run was cut short, when RepoDex closed or crashed. What it found is kept, and $left sources were not checked."
                    broke.isNotEmpty() -> "${broke.size} sources broke since the last run. Alerts go out as set in Settings."
                    else -> "Nothing newly broken since the last run."
                },
                Modifier.weight(1f),
            )
            if (run.cutShort && left > 0) {
                KitButton("Check the rest", InkIcons.Play, primary = true) {
                    app.opened.value?.takeIf { it.path.absolutePath == run.repo }?.let { app.checks.finishCutShort(it.sources) }
                }
            }
            KitButton("Retry failed", InkIcons.Replay, enabled = !running && failed.isNotEmpty()) {
                val opened = app.opened.value ?: return@KitButton
                val ids = failed.map { it.entry.id }.toSet()
                app.checks.start(opened.path.absolutePath, opened.sources.filter { it.entry.id in ids }, alerts = false, partial = true)
            }
            KitButton("Export", InkIcons.Download, enabled = !running) {
                Files.saveAs("Save the report", "source-check.md")?.writeText(Report.markdown(app.checks.run.value))
            }
        }
    }
}

@Composable
private fun Runs(app: AppState, repo: String, close: () -> Unit) {
    // Read again as the run saves itself and when it ends, so the list is never older than the run on screen.
    val run by app.checks.run.collectAsState()
    val done = run.rows.count { it.status == RowStatus.Done } / 25
    val runs = remember(repo, run.running, run.finishedAt, done) { History.list(repo).take(20) }
    Panel(Modifier.fillMaxWidth().padding(start = 26.dp, end = 22.dp, bottom = 12.dp)) {
        Label("Saved runs of this repository")
        if (runs.isEmpty()) Body("None yet", color = Ink.Text3)
        runs.forEach { r ->
            val broken = r.reports.count { it.outcome == Outcome.Fail }
            Row(Modifier.fillMaxWidth().clickable { app.checks.show(r); close() }.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Body(clock(r.startedAt), Modifier.width(110.dp))
                Pill("${r.reports.size - broken} working", Tone.Ok)
                if (broken > 0) Pill("$broken broken", Tone.Bad)
                if (r.partial) Pill("only some", Tone.Off)
                if (r.stopped) Pill("stopped", Tone.Off)
                if (r.unfinished) Pill(if (app.checks.run.value.let { it.running && it.startedAt == r.startedAt }) "running" else "cut short", Tone.Warn)
                Body(ago(r.startedAt), color = Ink.Text3)
            }
        }
    }
}

private fun matches(row: RunRow, filter: String): Boolean {
    val fail = row.report?.outcome == Outcome.Fail
    return when (filter) {
        "Bot checks" -> row.status == RowStatus.Done && row.report?.needsPass == true
        "Broken" -> fail
        "Newly broken" -> row.change == Change.NewlyBroken
        "Fixed" -> row.change == Change.Fixed
        "Flaky" -> row.change == Change.Flaky
        "Warnings" -> row.report?.outcome == Outcome.Warn
        "Working" -> row.report != null && !fail
        else -> true
    }
}

// Bot checks a person can pass come first, above the sources still running, so they are easy to reach.
private fun order(row: RunRow): Int = when {
    row.status == RowStatus.Done && row.report?.needsPass == true -> -1
    row.status == RowStatus.Running -> 0
    row.change == Change.NewlyBroken -> 1
    row.report?.outcome == Outcome.Fail -> 2
    row.change == Change.Fixed -> 3
    row.change == Change.Flaky -> 4
    row.report?.outcome == Outcome.Warn -> 5
    row.status == RowStatus.Waiting -> 7
    else -> 6
}

private fun time(run: com.repodex.core.RunState): String =
    if (run.finishedAt > run.startedAt) took(run.finishedAt - run.startedAt) else "-"
