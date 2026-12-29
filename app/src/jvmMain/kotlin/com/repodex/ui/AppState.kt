package com.repodex.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.repodex.core.AutoPull
import com.repodex.core.CheckAll
import com.repodex.core.ConsoleLog
import com.repodex.core.Engine
import com.repodex.core.Git
import com.repodex.core.NetworkLog
import com.repodex.core.Opened
import com.repodex.core.PrefsStore
import com.repodex.core.RepoFetch
import com.repodex.core.Schedule
import com.repodex.core.SourceSession
import com.repodex.core.Workspace
import com.repodex.core.Workspaces
import com.repodex.engine.repo.LocalSource
import com.repodex.ui.editor.OpenFile
import com.repodex.ui.screens.PlayState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The screens on the left bar.
enum class Screen(val title: String, val icon: ImageVector) {
    Start("Start", InkIcons.Home),
    Sources("Sources", InkIcons.Shelf),
    Editor("Editor", InkIcons.Brush),
    Blocks("Blocks", InkIcons.Blocks),
    Playground("Playground", InkIcons.Flask),
    CheckAll("Check all", InkIcons.Seal),
    Changes("Changes", InkIcons.Commit),
    Network("Network", InkIcons.Network),
    Console("Console", InkIcons.Terminal),
    Selector("Selectors", InkIcons.Target),
    Alerts("Settings", InkIcons.Settings),
}

// What the Sources page is showing, kept while other screens are open.
data class SourceFilters(val find: String = "", val picked: Map<String, Set<String>> = emptyMap(), val sort: String = "Name")

// Everything the window shares: what is open, the picked source and the logs.
class AppState(val scope: CoroutineScope) {
    val console = ConsoleLog()
    val network = NetworkLog()
    val checks = CheckAll()
    val schedule = Schedule(checks, ::freshen)

    private val openedState = MutableStateFlow<Opened?>(null)
    val opened: StateFlow<Opened?> = openedState.asStateFlow()
    private val sessionState = MutableStateFlow<SourceSession?>(null)
    val session: StateFlow<SourceSession?> = sessionState.asStateFlow()

    var screen by mutableStateOf(Screen.Start)
    var error by mutableStateOf<String?>(null)
    var play by mutableStateOf(PlayState())
    var selectorUrl by mutableStateOf("")
    var selectorHtml by mutableStateOf<String?>(null)
    var selectorQuery by mutableStateOf("a")
    var sourceFilters by mutableStateOf(SourceFilters())
    var notice by mutableStateOf<String?>(null)
    var solving by mutableStateOf(false)

    // The sources of Check all with a window open for a person to pass their bot check.
    var passing by mutableStateOf(emptySet<String>())
    val openFiles = androidx.compose.runtime.mutableStateListOf<OpenFile>()
    var currentFile by mutableStateOf<OpenFile?>(null)
    var expanded by mutableStateOf(emptySet<String>())
    // The source whose sheet is open on the Sources page.
    var openSource by mutableStateOf<String?>(null)
    var newSource by mutableStateOf(false)
    var makeSource by mutableStateOf(false)
    var palette by mutableStateOf(false)
    val transcript = androidx.compose.runtime.mutableStateListOf<Pair<String, com.repodex.engine.runtime.EvalResult>>()

    fun open(path: File, goTo: Screen? = null): Boolean {
        val result = runCatching { Engine.open(path) }
        val opened = result.getOrElse {
            error = it.message ?: "could not open ${path.path}"
            return false
        }
        error = null
        if (openedState.value?.path != opened.path) sourceFilters = SourceFilters()
        openedState.value = opened
        PrefsStore.remember(opened.path.absolutePath)
        if (opened.isRepo) {
            PrefsStore.update { it.copy(lastRepo = opened.path.absolutePath) }
            checks.showLast(opened.path.absolutePath)
        }
        val keep = PrefsStore.now.lastSource?.let { id -> opened.sources.firstOrNull { it.entry.id == id } }
        select(keep ?: opened.sources.firstOrNull { it.file != null })
        screen = goTo ?: if (opened.isRepo) Screen.Sources else Screen.Playground
        if (opened.isRepo) scope.launch { freshen(opened.path) }
        return true
    }

    // Pulls new commits from GitHub, but never under a running check or unsaved text.
    private suspend fun freshen(folder: File) {
        val quiet = { !checks.run.value.running && openFiles.none { it.dirty } }
        if (PrefsStore.readOnly || !quiet()) return
        val pulled = withContext(Dispatchers.IO) { runCatching { AutoPull.run(folder, quiet) }.getOrNull() } ?: return
        if (openedState.value?.path == folder.absoluteFile) refresh()
        notice = pulled
    }

    // Checks every source of the open repository, on its newest files.
    fun checkEverything() {
        val folder = openedState.value?.takeIf { it.isRepo }?.path ?: return
        scope.launch {
            freshen(folder)
            openedState.value?.takeIf { it.path == folder }?.let { checks.start(folder.absolutePath, it.sources) }
        }
    }

    // Downloads a repository into a new folder of its own, then opens it. Returns what happened.
    suspend fun getRepo(url: String, parent: File, progress: (String) -> Unit = {}): String {
        val folder = runCatching { withContext(Dispatchers.IO) { Engine.transport().use { RepoFetch.get(it, url, parent, progress) } } }
            .getOrElse { return it.message ?: "Could not get $url" }
        open(folder, Screen.Sources)
        return "Saved to ${folder.path}. It is your folder now, edit anything."
    }

    // Brings the open repository up to date from where it came from, keeping every local edit.
    suspend fun updateRepo(progress: (String) -> Unit = {}): String {
        val folder = openedState.value?.path ?: return "Nothing is open"
        val workspace = Workspaces.of(folder)
            ?: if (Git.isRepo(folder)) Workspace(folder.absolutePath, Git.remote(folder).orEmpty(), "git", 0) else return "This folder was not downloaded by RepoDex"
        val result = runCatching { withContext(Dispatchers.IO) { Engine.transport().use { RepoFetch.update(it, workspace, progress) } } }
            .getOrElse { return it.message ?: "Could not update" }
        refresh()
        return when {
            workspace.isGit -> "Pulled. ${result.note}"
            result.kept.isEmpty() -> "Updated ${result.replaced} files, added ${result.added}"
            else -> "Updated ${result.replaced}, added ${result.added}, kept your edits in ${result.kept.size}: ${result.kept.take(3).joinToString()}"
        }
    }

    // Opens a file in the editor, at a line when one is given.
    fun edit(file: File, line: Int? = null) {
        val target = file.absoluteFile
        val open = openFiles.firstOrNull { it.file == target } ?: runCatching { OpenFile(target) }.getOrElse {
            notice = "Could not open ${target.name}: ${it.message}"
            return
        }.also { openFiles += it }
        line?.let { open.goTo = it }
        currentFile = open
        val root = openedState.value?.path
        if (root != null) expanded = expanded + generateSequence(target.parentFile) { it.parentFile }.takeWhile { it.startsWith(root) && it != root }.map { it.path }
        screen = Screen.Editor
    }

    fun closeFile(file: OpenFile) {
        val at = openFiles.indexOf(file)
        openFiles.remove(file)
        if (currentFile == file) currentFile = openFiles.getOrNull(at.coerceAtMost(openFiles.lastIndex))
    }

    // Picks the source whose file this is and shows it in the Playground.
    fun runFile(file: File) {
        val source = openedState.value?.sources?.firstOrNull { it.file?.absoluteFile == file.absoluteFile }
        if (source != null) select(source) else open(file, Screen.Playground)
        screen = Screen.Playground
    }

    fun refreshIfIndex(file: File) {
        if (file.name == "versioning.json" && file.parentFile?.absoluteFile == openedState.value?.path?.absoluteFile) refresh()
    }

    private var blocks: com.repodex.ui.blocks.BlocksState? = null

    // The Blocks screen of a source, kept while other screens are open.
    fun blocksFor(source: LocalSource): com.repodex.ui.blocks.BlocksState =
        blocks?.takeIf { it.source.entry.id == source.entry.id && it.index == (source.file ?: it.index) }
            ?: com.repodex.ui.blocks.BlocksState(source, this).also {
                blocks?.closeLive()
                blocks = it
            }

    fun select(source: LocalSource?) {
        if (source?.entry?.id == sessionState.value?.source?.entry?.id) return
        sessionState.value?.close()
        sessionState.value = source?.let { SourceSession(it, console, network) }
        play = PlayState()
        source?.let { s -> PrefsStore.update { it.copy(lastSource = s.entry.id) } }
    }

    fun refresh() {
        val current = openedState.value ?: return
        val id = sessionState.value?.source?.entry?.id
        runCatching { Engine.open(current.path) }.onSuccess { opened ->
            openedState.value = opened
            sessionState.value?.close()
            sessionState.value = null
            select(opened.sources.firstOrNull { it.entry.id == id })
        }
    }
}
