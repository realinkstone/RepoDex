package com.repodex.cli

import com.repodex.engine.check.CheckDepth
import com.repodex.engine.check.Outcome
import com.repodex.engine.check.SourceCheck
import com.repodex.engine.check.SourceReport
import com.repodex.engine.repo.SourceEntry
import com.repodex.cli.mcp.Mcp
import com.repodex.core.CheckAll
import com.repodex.core.Engine
import com.repodex.core.History
import com.repodex.core.RepoFetch
import com.repodex.core.RepoTools
import com.repodex.core.Browser
import com.repodex.engine.browser.ChallengeStillShowing
import com.repodex.engine.browser.RenderRequest
import kotlin.time.Duration.Companion.seconds
import com.repodex.core.Workspaces
import com.repodex.core.repoFolder
import com.repodex.core.took
import com.repodex.core.SourceFiles
import com.repodex.core.PrefsStore
import com.repodex.core.RowStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

// The repodex command: the same checks as the window, for terminals, scripts and AI tools.
object Cli {
    private val json = Json { prettyPrint = true; encodeDefaults = true }
    private val valued = setOf("parallel", "only", "attr", "source", "repo", "last", "into", "script", "wait")

    fun run(args: Array<String>): Int {
        when (args.firstOrNull()) {
            "ci" -> return guarded { CiCli.run(args.drop(1)) }
            "ai" -> return guarded { AiCli.run(args.drop(1)) }
            "guide" -> return guarded { AiCli.guide(args.drop(1)) }
        }
        if (args.firstOrNull() == "blocks") return try {
            BlocksCli.run(args.drop(1))
        } catch (error: IllegalArgumentException) {
            fail(error.message ?: "wrong arguments")
        }
        val flags = Flags(args.toList())
        val words = flags.words
        return try {
            when (words.firstOrNull()) {
                "mcp" -> Mcp.serve()
                "list" -> list(words, flags)
                "run" -> runMethod(words, flags)
                "eval" -> eval(words, flags)
                "check" -> check(words, flags)
                "check-all" -> checkAll(words, flags)
                "select" -> select(words, flags)
                "history" -> history(words, flags)
                "get" -> getRepo(words, flags)
                "update" -> updateRepo(words)
                "hashes" -> hashes(words, flags)
                "render" -> render(words, flags)
                "solve" -> solve(words)
                "delete" -> delete(words, flags)
                null, "help" -> help()
                else -> fail("Unknown command ${words.first()}. Run repodex help.")
            }
        } catch (error: IllegalArgumentException) {
            fail(error.message ?: "wrong arguments")
        }
    }

    private fun list(words: List<String>, flags: Flags): Int {
        val opened = Engine.open(File(need(words, 1, "a repo folder")))
        if (flags.json) {
            println(json.encodeToString(ListSerializer(SourceEntry.serializer()), opened.sources.map { it.entry }))
        } else {
            opened.sources.forEach { println("${it.entry.id.padEnd(28)} ${it.entry.medium.padEnd(7)} ${it.entry.version.padEnd(8)} ${it.entry.name}") }
            println("${opened.sources.size} sources in ${opened.title}")
        }
        return 0
    }

    private fun runMethod(words: List<String>, flags: Flags): Int = runBlocking {
        val source = Tools.source(need(words, 1, "a repo folder or file"), need(words, 2, "a source id"))
        val answer = Tools.callMethod(source, need(words, 3, "a method such as browse"), words.drop(4))
        println(if (flags.json) answer.json else answer.text)
        if (answer.ok) 0 else 1
    }

    private fun eval(words: List<String>, flags: Flags): Int = runBlocking {
        val source = Tools.source(need(words, 1, "a repo folder or file"), need(words, 2, "a source id"))
        val answer = Tools.eval(source, words.drop(3).joinToString(" "))
        println(if (flags.json) answer.json else answer.text)
        if (answer.ok) 0 else 1
    }

    private fun check(words: List<String>, flags: Flags): Int = runBlocking {
        val source = Tools.source(need(words, 1, "a repo folder or file"), need(words, 2, "a source id"))
        val depth = if (flags.has("quick")) CheckDepth.Quick else CheckDepth.Full
        val transport = Engine.transport()
        val report = SourceCheck(source.entry, source.code, Engine.options(transport), depth, source.hashMatches()) { step ->
            if (!flags.json) println("${mark(step.outcome)} ${step.name.padEnd(22)} ${step.detail}")
        }.run()
        transport.close()
        if (flags.json) println(json.encodeToString(SourceReport.serializer(), report)) else println("${report.outcome.name.lowercase()} in ${report.millis} ms")
        if (report.outcome == Outcome.Fail) 1 else 0
    }

    private fun checkAll(words: List<String>, flags: Flags): Int = runBlocking {
        val repo = File(need(words, 1, "a repo folder")).absoluteFile
        val opened = Engine.open(repo)
        val only = flags.value("only")?.split(',')?.map { it.trim() }?.toSet()
        val sources = opened.sources.filter { only == null || it.entry.id in only }
        val full = if (flags.has("full") || flags.has("quick")) !flags.has("quick") else null
        val checks = CheckAll()
        val job = checks.start(repo.path, sources, alerts = flags.has("alert"), partial = only != null, parallel = flags.value("parallel")?.toIntOrNull(), full = full) ?: return@runBlocking fail("a run is already going")
        val printed = HashSet<String>()
        while (true) {
            val active = job.isActive
            checks.run.value.rows.filter { it.status == RowStatus.Done && it.entry.id !in printed }.forEach { row ->
                printed += row.entry.id
                val report = row.report ?: return@forEach
                if (!flags.json) println("${mark(report.outcome)} ${row.entry.id.padEnd(28)} ${row.change?.label.orEmpty().padEnd(13)} ${report.summary}")
            }
            if (!active) break
            delay(300)
        }
        val state = checks.run.value
        val reports = state.rows.mapNotNull { it.report }
        if (flags.json) {
            println(json.encodeToString(ListSerializer(SourceReport.serializer()), reports))
        } else {
            val broken = reports.count { it.outcome == Outcome.Fail }
            println("${reports.size - broken} working, $broken broken, ${took(state.finishedAt - state.startedAt)}")
        }
        if (reports.any { it.outcome == Outcome.Fail }) 1 else 0
    }

    private fun select(words: List<String>, flags: Flags): Int = runBlocking {
        val answer = Tools.select(need(words, 1, "an address"), need(words, 2, "a CSS selector"), flags.value("attr"), flags.value("repo"), flags.value("source"))
        println(if (flags.json) answer.json else answer.text)
        if (answer.ok) 0 else 1
    }

    private fun getRepo(words: List<String>, flags: Flags): Int = runBlocking {
        val url = need(words, 1, "a GitHub project or a link")
        val parent = flags.value("into")?.let { File(it) } ?: PrefsStore.now.repoFolder
        val folder = Engine.transport().use { transport -> RepoFetch.get(transport, url, parent) { System.err.println(it) } }
        PrefsStore.remember(folder.absolutePath)
        println("Saved to ${folder.path}")
        0
    }

    private fun updateRepo(words: List<String>): Int = runBlocking {
        val folder = File(need(words, 1, "a repository folder")).absoluteFile
        val workspace = Workspaces.of(folder) ?: return@runBlocking fail("RepoDex did not download ${folder.path}. Use git pull for a clone you made yourself.")
        val result = Engine.transport().use { transport -> RepoFetch.update(transport, workspace) { System.err.println(it) } }
        println(if (workspace.isGit) result.note else "${result.replaced} updated, ${result.added} added, ${result.kept.size} kept because you edited them")
        result.kept.forEach { println("kept $it") }
        0
    }

    private fun render(words: List<String>, flags: Flags): Int = runBlocking {
        val broker = Browser.broker ?: return@runBlocking fail(Browser.missing ?: "No browser")
        val url = need(words, 1, "an address")
        val started = System.currentTimeMillis()
        val result = try {
            broker.render(RenderRequest(url, waitFor = flags.value("wait"), script = flags.value("script"), timeout = 40.seconds))
        } catch (error: Exception) {
            Browser.lines().takeLast(8).forEach { System.err.println(it) }
            return@runBlocking fail("The page did not render: ${error.message}")
        } finally {
            broker.close()
        }
        val title = Regex("<title[^>]*>([^<]*)</title>", RegexOption.IGNORE_CASE).find(result.html)?.groupValues?.get(1)?.trim()
        println("${result.url}  ${result.html.length} chars  ${System.currentTimeMillis() - started} ms${if (result.timedOut) "  timed out" else ""}")
        println("title: ${title ?: "(none)"}")
        result.result?.let { println("script: $it") }
        if (System.getenv("REPODEX_DEBUG") != null) Browser.lines().forEach { System.err.println("log: $it") }
        if (flags.has("html")) println(result.html)
        0
    }

    private fun solve(words: List<String>): Int = runBlocking {
        val broker = Browser.broker ?: return@runBlocking fail(Browser.missing ?: "No browser")
        val url = need(words, 1, "an address")
        println("A window is open on $url. Pass the check and it closes by itself, as it does when the site shows no check.")
        try {
            broker.solve(url)
        } catch (_: ChallengeStillShowing) {
            return@runBlocking fail("The check at $url runs by itself and did not let this browser in")
        } finally {
            broker.close()
        }
        println("Closed. The hidden browser keeps what you passed.")
        0
    }

    private fun hashes(words: List<String>, flags: Flags): Int {
        val repo = Engine.open(File(need(words, 1, "a repository folder"))).repo ?: return fail("Needs a repository folder with versioning.json")
        val stale = RepoTools.staleHashes(repo)
        if (stale.isEmpty()) return 0.also { println("Every sha256 matches its file") }
        stale.forEach { println("${it.entry.id}  ${if (it.entry.sha256 == null) "no sha256" else "differs"}") }
        if (!flags.has("fix")) return fail("${stale.size} sources need a new sha256. Add --fix to write them.")
        println("Updated ${RepoTools.fixHashes(repo, stale)} entries in versioning.json")
        return 0
    }

    private fun delete(words: List<String>, flags: Flags): Int {
        val opened = Engine.open(File(need(words, 1, "a repository folder")))
        val repo = opened.repo ?: return fail("Delete needs a repository folder with versioning.json")
        val source = repo.source(need(words, 2, "a source id")) ?: return fail("No source ${words[2]} in ${repo.root.path}")
        if (!flags.has("yes")) return fail("This moves ${source.folder?.path ?: source.entry.id} to the ${com.repodex.core.Trash.name} and edits versioning.json. Add --yes to do it.")
        println(SourceFiles.delete(repo, source))
        return 0
    }

    private fun history(words: List<String>, flags: Flags): Int {
        val runs = History.list(words.getOrNull(1)?.let { File(it).absolutePath })
        runs.take(flags.value("last")?.toIntOrNull() ?: 10).forEach { run ->
            val broken = run.reports.count { it.outcome == Outcome.Fail }
            println("${java.time.Instant.ofEpochMilli(run.startedAt)}  ${run.reports.size - broken} working  $broken broken  ${run.repo}")
        }
        return 0
    }

    private fun help(): Int {
        println(
            """
            |RepoDex, a maker and tester for sources.
            |
            |  repodex                                   open the window
            |  repodex list <repo>                       list the sources of a repository
            |  repodex run <repo|file> <id> browse [feed]
            |  repodex run <repo|file> <id> search <words>
            |  repodex run <repo|file> <id> details <mangaId>
            |  repodex run <repo|file> <id> chapters <mangaId>
            |  repodex run <repo|file> <id> pages <mangaId> <chapterId>
            |  repodex run <repo|file> <id> videos <mangaId> <chapterId>
            |  repodex run <repo|file> <id> genres | feeds
            |  repodex run <repo|file> <id> call <method> '<json list of arguments>'
            |  repodex eval <repo|file> <id> <javascript>
            |  repodex check <repo|file> <id> [--quick]
            |  repodex check-all <repo> [--parallel 8] [--quick] [--only a,b] [--alert]
            |  repodex select <url> <css selector> [--attr href] [--repo <repo> --source <id>]
            |  repodex history [repo] [--last 10]
            |  repodex get <github page | owner/name | link> [--into <folder>]   download a repository as your own folder
            |  repodex update <repo>                     update a downloaded repository, keeping your edits
            |  repodex render <url> [--wait css] [--script js] [--html]   load a page in the hidden browser
            |  repodex solve <url>                        open a window to pass a bot check by hand
            |  repodex hashes <repo> [--fix]              list sources whose sha256 is out of date, or write new ones
            |  repodex delete <repo> <id> --yes          move a source to the trash and out of versioning.json
            |  repodex mcp                               local MCP server on stdin and stdout
            |${AiCli.help}
            |${CiCli.help}
            |${BlocksCli.help}
            |
            |Add --json to any command for output that scripts and AI tools can read.
            """.trimMargin(),
        )
        return 0
    }

    private fun guarded(work: () -> Int): Int = try {
        work()
    } catch (error: IllegalArgumentException) {
        fail(error.message ?: "wrong arguments")
    }

    private fun need(words: List<String>, index: Int, what: String): String =
        words.getOrNull(index) ?: throw IllegalArgumentException("Missing $what. Run repodex help.")

    private fun fail(message: String): Int {
        System.err.println(message)
        return 2
    }

    fun mark(outcome: Outcome) = when (outcome) {
        Outcome.Pass -> "pass"
        Outcome.Warn -> "warn"
        Outcome.Fail -> "FAIL"
        Outcome.Skip -> "skip"
    }

    private class Flags(private val args: List<String>) {
        val json: Boolean get() = has("json")

        val words: List<String> = buildList {
            var skip = false
            for (arg in args) {
                when {
                    skip -> skip = false
                    arg.startsWith("--") -> skip = arg.removePrefix("--") in valued
                    else -> add(arg)
                }
            }
        }

        fun has(name: String) = "--$name" in args

        fun value(name: String): String? = args.indexOf("--$name").takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }
    }
}
