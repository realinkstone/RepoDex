package com.repodex.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.repodex.core.CheckAll
import com.repodex.core.Facet
import com.repodex.core.Git
import com.repodex.core.Opened
import com.repodex.core.RepoTools
import com.repodex.core.SourceFilter
import com.repodex.core.Workspaces
import com.repodex.core.blocks.Fix
import com.repodex.engine.check.SourceReport
import com.repodex.engine.repo.LocalSource
import com.repodex.ui.AppState
import com.repodex.ui.DropChip
import com.repodex.ui.DropLine
import com.repodex.ui.EmptyState
import com.repodex.ui.Field
import com.repodex.ui.Figure
import com.repodex.ui.Figures
import com.repodex.ui.HLine
import com.repodex.ui.Ink
import com.repodex.ui.InkIcons
import com.repodex.ui.KitButton
import com.repodex.ui.Mono
import com.repodex.ui.Screen
import com.repodex.ui.ScreenBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Every source of the open repository as cards, with search, filters and sorting over them. A card opens on a sheet at the side.
@Composable
fun SourcesScreen(app: AppState) {
    val opened by app.opened.collectAsState()
    val run by app.checks.run.collectAsState()
    val repo = opened?.takeIf { it.isRepo }
    val path = repo?.path?.absolutePath
    // The saved reports are read off the window thread, and the list is only filtered again when what it hangs on changes.
    val reports by produceState(emptyMap(), path, run.finishedAt) {
        value = withContext(Dispatchers.IO) { path?.let { SourceFilter.latestReports(it) }.orEmpty() }
    }
    val sources = repo?.sources.orEmpty()
    val f = app.sourceFilters
    val shown = remember(sources, reports, f) { SourceFilter.sort(SourceFilter.apply(sources, reports, f.find, f.picked), f.sort, reports) }
    if (repo == null) {
        Column(Modifier.fillMaxSize()) {
            ScreenBar("Sources", "open a repository first")
            EmptyState(InkIcons.Shelf, "No repository open", "Open a repository folder, or get one from GitHub or a link. Its sources show here with filters, checks and actions.") {
                KitButton("Go to Start", primary = true) { app.screen = Screen.Start }
            }
        }
        return
    }
    val picked = sources.firstOrNull { it.entry.id == app.openSource }
    Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            ScreenBar("Sources", if (shown.size == sources.size) "${repo.title}, ${sources.size} in all" else "${repo.title}, ${shown.size} of ${sources.size} shown") {
                repo.repo?.let { folder ->
                    val stale by produceState(emptyList(), folder, sources) { value = withContext(Dispatchers.IO) { RepoTools.staleHashes(folder) } }
                    if (stale.isNotEmpty()) {
                        KitButton("Fix ${stale.size} sha256", InkIcons.Hash) {
                            app.notice = "Updated the sha256 of ${RepoTools.fixHashes(folder, stale)} sources"
                            app.refresh()
                        }
                    }
                    KitButton("New source", InkIcons.Plus) { app.newSource = !app.newSource }
                }
                KitButton(if (shown.size == sources.size) "Check all" else "Check ${shown.size}", InkIcons.Play, primary = true, enabled = shown.isNotEmpty() && !run.running) {
                    if (shown.size == sources.size) app.checkEverything() else app.checks.start(repo.path.absolutePath, shown, partial = true)
                    app.screen = Screen.CheckAll
                }
            }
            Results(app, sources, reports, Modifier.padding(start = 26.dp, end = 22.dp))
            Toolbar(app, sources, reports, Modifier.padding(start = 26.dp, end = 22.dp, top = 14.dp, bottom = 12.dp))
            if (app.newSource) repo.repo?.let { folder -> Box(Modifier.padding(horizontal = 26.dp)) { NewSourcePanel(app, folder, null) { app.newSource = false } } }
            LazyVerticalGrid(
                GridCells.Adaptive(272.dp),
                Modifier.weight(1f),
                contentPadding = PaddingValues(start = 26.dp, end = 22.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shown, key = { it.entry.id }) { s ->
                    SourceCard(app, repo, s, reports[s.entry.id], picked = s.entry.id == picked?.entry?.id) {
                        app.openSource = if (app.openSource == s.entry.id) null else s.entry.id
                    }
                }
                if (shown.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(InkIcons.Search, "No source matches", "Try other words, or take a filter off.", Modifier.height(320.dp)) {
                            KitButton("Clear the filters") { app.sourceFilters = f.copy(find = "", picked = emptyMap()) }
                        }
                    }
                }
            }
            OriginLine(app, repo)
        }
        AnimatedVisibility(picked != null, enter = expandHorizontally(tween(260)) + fadeIn(tween(200)), exit = shrinkHorizontally(tween(200)) + fadeOut(tween(120))) {
            // The last source stays on the sheet while it slides away.
            var last by remember { mutableStateOf(picked) }
            if (picked != null) last = picked
            last?.let { s -> SourceSheet(app, repo, s, reports[s.entry.id]) { app.openSource = null } }
        }
    }
}

// How the sources did in their last check. A figure is also the filter for its sources.
@Composable
private fun Results(app: AppState, sources: List<LocalSource>, reports: Map<String, SourceReport>, modifier: Modifier) {
    val f = app.sourceFilters
    val counts = remember(sources, reports) { sources.groupingBy { SourceFilter.resultOf(reports[it.entry.id]) }.eachCount() }
    val picked = f.picked["result"].orEmpty()
    fun only(result: String?) {
        val next = if (result == null || picked == setOf(result)) emptySet() else setOf(result)
        app.sourceFilters = f.copy(picked = f.picked + ("result" to next))
    }
    val figures = listOf("Working" to Ink.Ok, "Warning" to Ink.Warn, "Broken" to Ink.Bad, "Not checked" to Ink.Text3).map { (result, color) ->
        val count = counts[result] ?: 0
        Figure(if (setOf(result) == picked) "$result, shown" else result, "$count", if (count == 0) Ink.Text3 else color) { only(result) }
    }
    Figures(listOf(Figure("Sources", "${sources.size}") { only(null) }) + figures, modifier)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Toolbar(app: AppState, sources: List<LocalSource>, reports: Map<String, SourceReport>, modifier: Modifier) {
    val f = app.sourceFilters
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Field(f.find, { text -> app.sourceFilters = app.sourceFilters.copy(find = text) }, Modifier.width(230.dp), placeholder = "Name, id or site", search = true)
        SourceFilter.facets.forEach { facet -> FacetChip(app, facet, sources, reports) }
        DropChip("Sort by ${f.sort.lowercase()}", active = false, width = 180.dp) { close ->
            SourceFilter.sorts.forEach { s -> DropLine(s, f.sort == s) { app.sourceFilters = f.copy(sort = s); close() } }
        }
        if (f.picked.values.any { it.isNotEmpty() } || f.find.isNotBlank()) {
            KitButton("Clear", InkIcons.Close) { app.sourceFilters = f.copy(find = "", picked = emptyMap()) }
        }
    }
}

@Composable
private fun FacetChip(app: AppState, facet: Facet, sources: List<LocalSource>, reports: Map<String, SourceReport>) {
    val f = app.sourceFilters
    val picked = f.picked[facet.key].orEmpty()
    val counts = remember(facet, sources, reports, f) {
        SourceFilter.counts(facet, sources, reports, f.find, f.picked).filter { (value, _) ->
            value in picked || sources.count { s -> value in facet.valuesOf(s, reports[s.entry.id]) } < sources.size
        }
    }
    if (counts.size < 2 && picked.isEmpty()) return
    DropChip(if (picked.isEmpty()) facet.title else picked.joinToString(), active = picked.isNotEmpty()) {
        counts.forEach { (value, count) ->
            DropLine(value, value in picked, count, many = true) {
                val next = if (value in picked) picked - value else picked + value
                app.sourceFilters = f.copy(picked = f.picked + (facet.key to next))
            }
        }
    }
}

// Where the repository came from, with a button that brings it up to date and keeps local edits.
@Composable
private fun OriginLine(app: AppState, repo: Opened) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    val info by produceState<Pair<String, String>?>(null, repo.path, busy) {
        value = withContext(Dispatchers.IO) {
            val workspace = Workspaces.of(repo.path)
            val git = Git.installed && Git.isRepo(repo.path)
            when {
                git -> {
                    val changed = Git.changes(repo.path).size
                    val ahead = Git.aheadBehind(repo.path)?.let { (a, b) -> ", $a to push, $b to pull" }.orEmpty()
                    val first = if (Git.hasCommits(repo.path)) "" else ", no commit yet"
                    (Git.remote(repo.path) ?: "Local git folder, no remote") to "git, branch ${Git.branch(repo.path)}$first, $changed changed files$ahead"
                }
                workspace != null -> workspace.origin to "Downloaded ${ago(workspace.updatedAt)}. Updating keeps every file you edited."
                else -> null
            }
        }
    }
    val (origin, status) = info ?: return
    val git = status.startsWith("git")
    HLine()
    Row(
        Modifier.fillMaxWidth().padding(start = 26.dp, end = 22.dp, top = 8.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(if (git) InkIcons.Commit else InkIcons.Link, null, Modifier.size(15.dp), tint = Ink.Text3)
        Mono(origin.removePrefix("https://"), color = Ink.Text2, maxLines = 1)
        Text(busy ?: status.removePrefix("git, "), Modifier.weight(1f), style = Ink.small.copy(color = Ink.Text3), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (git) KitButton("Changes") { app.screen = Screen.Changes }
        KitButton(if (git) "Pull" else "Update", InkIcons.CloudDown, enabled = busy == null) {
            scope.launch {
                busy = "Starting"
                val result = app.updateRepo { busy = it }
                busy = null
                app.notice = result
            }
        }
    }
}
