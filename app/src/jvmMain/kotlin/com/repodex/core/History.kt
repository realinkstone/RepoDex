package com.repodex.core

import com.repodex.engine.check.Outcome
import com.repodex.engine.check.SourceReport
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

// One run over a repository. A run saves itself while it goes, so a crash keeps what it found.
@Serializable
data class RunRecord(
    val startedAt: Long,
    val finishedAt: Long,
    val repo: String,
    val parallel: Int,
    val full: Boolean,
    val reports: List<SourceReport>,
    val stopped: Boolean = false,
    val partial: Boolean = false,
    // Still going, or cut short when the app closed or crashed before the run ended.
    val unfinished: Boolean = false,
    // Every source the run meant to check, so one cut short can check the rest.
    val planned: List<Planned> = emptyList(),
    // The process that ran it, to tell a run still going elsewhere from one cut short.
    val pid: Long = 0,
) {
    // A whole run that ended, the kind later runs compare against.
    val complete: Boolean get() = !partial && !stopped && !unfinished
}

// A source a run meant to check.
@Serializable
data class Planned(val id: String, val name: String)

// How a source changed since the run before.
enum class Change(val label: String) {
    NewlyBroken("newly broken"),
    StillBroken("still broken"),
    Fixed("fixed"),
    Flaky("flaky"),
    Warn("warning"),
    Working("working"),
    New("first run"),
}

// Saved runs, newest first, and how two runs differ.
object History {
    private val json = Json { ignoreUnknownKeys = true }
    private const val Keep = 60

    fun save(record: RunRecord) {
        // Written beside the old file and moved over it, so a crash mid write never leaves half a file.
        val file = File(AppPaths.runs, "${record.startedAt}.json")
        val temp = File(AppPaths.runs, "${record.startedAt}.json.part")
        temp.writeText(json.encodeToString(RunRecord.serializer(), record))
        try {
            java.nio.file.Files.move(temp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            java.nio.file.Files.move(temp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
        AppPaths.runs.listFiles { f -> f.extension == "json" }?.sortedByDescending { it.name }?.drop(Keep)?.forEach { it.delete() }
    }

    // Each saved run read once, then again only when its file changes, since every screen asks for them.
    private val read = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, RunRecord?>>()

    private fun recordOf(file: java.io.File): RunRecord? {
        val stamp = file.lastModified() xor file.length()
        read[file.name]?.takeIf { it.first == stamp }?.let { return it.second }
        val record = runCatching { json.decodeFromString(RunRecord.serializer(), file.readText()) }.getOrNull()
        read[file.name] = stamp to record
        return record
    }

    fun list(repo: String? = null): List<RunRecord> {
        val files = AppPaths.runs.listFiles { f -> f.extension == "json" }.orEmpty()
        if (read.size > files.size) read.keys.retainAll(files.map { it.name }.toSet())
        return files.sortedByDescending { it.name }.mapNotNull(::recordOf).filter { repo == null || it.repo == repo }
    }

    fun last(repo: String): RunRecord? = list(repo).firstOrNull { it.complete }

    fun change(now: SourceReport, before: SourceReport?): Change {
        val broken = now.outcome == Outcome.Fail
        return when {
            broken && before == null -> Change.New
            broken && before!!.outcome == Outcome.Fail -> Change.StillBroken
            broken -> Change.NewlyBroken
            before?.outcome == Outcome.Fail -> Change.Fixed
            now.attempts > 1 -> Change.Flaky
            now.outcome == Outcome.Warn -> Change.Warn
            else -> Change.Working
        }
    }

    fun changes(now: List<SourceReport>, before: RunRecord?): Map<String, Change> {
        val old = before?.reports?.associateBy { it.sourceId }.orEmpty()
        return now.associate { it.sourceId to change(it, old[it.sourceId]) }
    }
}
