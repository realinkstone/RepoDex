package com.repodex.core

import com.repodex.engine.net.ExchangeListener
import com.repodex.engine.net.HttpRules
import com.repodex.engine.net.KtorTransport
import com.repodex.engine.net.Transport
import com.repodex.engine.repo.LocalSource
import com.repodex.engine.repo.RepoFolder
import com.repodex.engine.repo.SourceEntry
import com.repodex.engine.runtime.EngineOptions
import java.io.File

// Builds engine options from the preferences, so every screen, the command line and MCP run sources the same way.
object Engine {
    fun options(transport: Transport, console: ConsoleLog? = null, listener: ExchangeListener? = null): EngineOptions {
        val prefs = PrefsStore.now
        return EngineOptions(
            transport = transport,
            host = RepoDexHost(console),
            rules = HttpRules(userAgent = prefs.userAgent.ifBlank { HttpRules.IphoneWebViewAgent }),
            listener = listener,
            callTimeoutMillis = prefs.callTimeoutSeconds.coerceIn(5, 600) * 1000L,
            browser = if (prefs.useBrowser) Browser.broker else null,
        )
    }

    fun transport(): KtorTransport = KtorTransport()

    // Opens a repository folder, a source folder or one file as a list of sources.
    fun open(path: File): Opened {
        val target = path.absoluteFile
        if (target.isDirectory && RepoFolder.isRepo(target)) {
            val repo = RepoFolder(target)
            return Opened(target, repo.index.repositoryName.ifBlank { target.name }, repo.sources, repo)
        }
        val file = if (target.isDirectory) File(target, "index.js") else target
        require(file.isFile) { "No versioning.json or index.js in ${target.path}" }
        val repoRoot = generateSequence(file.parentFile) { it.parentFile }.take(4).firstOrNull { RepoFolder.isRepo(it) }
        val listed = repoRoot?.let { root -> RepoFolder(root).sources.firstOrNull { it.file?.absoluteFile == file.absoluteFile } }
        val source = listed ?: LocalSource(SourceEntry(id = file.parentFile.name, name = file.parentFile.name), file)
        return Opened(file, source.entry.name, listOf(source), null)
    }
}

// What was opened: a whole repository or a single source.
class Opened(val path: File, val title: String, val sources: List<LocalSource>, val repo: RepoFolder?) {
    val isRepo: Boolean get() = repo != null
}
