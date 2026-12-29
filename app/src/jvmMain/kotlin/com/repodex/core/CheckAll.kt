package com.repodex.core

import com.repodex.engine.check.CheckDepth
import com.repodex.engine.check.CheckJob
import com.repodex.engine.check.CheckRunner
import com.repodex.engine.check.CheckStep
import com.repodex.engine.check.RunListener
import com.repodex.engine.check.RunSettings
import com.repodex.engine.check.SourceCheck
import com.repodex.engine.check.SourceReport
import com.repodex.engine.repo.LocalSource
import com.repodex.engine.repo.SourceEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

// Where one source is in a run.
enum class RowStatus { Waiting, Running, Done }

// One row of the Check all table.
data class RunRow(
    val entry: SourceEntry,
    val status: RowStatus = RowStatus.Waiting,
    val step: String = "",
    val report: SourceReport? = null,
    val change: Change? = null,
)

private const val SaveGapMillis = 1000L

// The live state of a run, or of the last one.
data class RunState(
    val repo: String = "",
    val running: Boolean = false,
    val rows: List<RunRow> = emptyList(),
    val startedAt: Long = 0,
    val finishedAt: Long = 0,
    val stopped: Boolean = false,
    val partial: Boolean = false,
    // A saved run that never ended, because the app closed or crashed while it went.
    val cutShort: Boolean = false,
)

// Runs Check all from the screen, the schedule or the command line, saves it and sends alerts.
class CheckAll(private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)) {
    private val state = MutableStateFlow(RunState())
    val run: StateFlow<RunState> = state.asStateFlow()
    private var job: Job? = null

    // Held while a run or one source checked again is written, so answers that come in together all reach the file.
    private val saving = Any()

    fun showLast(repo: String) {
        if (state.value.running) return
        val last = History.list(repo).firstOrNull() ?: return state.update { RunState(repo = repo) }
        show(last)
    }

    fun show(last: RunRecord) {
        if (state.value.running) return
        val repo = last.repo
        val before = History.list(repo).firstOrNull { it.startedAt < last.startedAt && it.complete }
        val changes = History.changes(last.reports, before)
        val rows = last.reports.map { RunRow(entryOf(it), RowStatus.Done, report = it, change = changes[it.sourceId]) }
        val cutShort = last.unfinished && !aliveElsewhere(last.pid)
        // A run cut short lists the sources it never reached, so they can be checked now.
        val done = rows.map { it.entry.id }.toSet()
        val rest = if (cutShort) last.planned.filter { it.id !in done }.map { RunRow(SourceEntry(id = it.id, name = it.name, version = "")) } else emptyList()
        state.value = RunState(repo, false, rows + rest, last.startedAt, last.finishedAt, last.stopped || cutShort, last.partial, cutShort)
    }

    // parallel and full set this run only. The command line and MCP pass them, so they never change the saved settings.
    fun start(repo: String, sources: List<LocalSource>, alerts: Boolean = true, partial: Boolean = false, parallel: Int? = null, full: Boolean? = null): Job? {
        if (state.value.running) return null
        return launch(repo, emptyList(), sources, System.currentTimeMillis(), alerts, partial, parallel, full)
    }

    // Checks the sources a run cut short never reached, and keeps it as the same run.
    fun finishCutShort(sources: List<LocalSource>): Job? {
        val now = state.value
        if (now.running || !now.cutShort) return null
        val done = now.rows.filter { it.status == RowStatus.Done }
        val left = now.rows.filter { it.status != RowStatus.Done }.map { it.entry.id }.toSet()
        return launch(now.repo, done, sources.filter { it.entry.id in left }, now.startedAt, !now.partial, now.partial, null, null)
    }

    private fun launch(repo: String, kept: List<RunRow>, sources: List<LocalSource>, started: Long, alerts: Boolean, partial: Boolean, parallel: Int?, full: Boolean?): Job {
        val prefs = PrefsStore.now.let { p -> p.copy(parallel = (parallel ?: p.parallel).coerceIn(1, 32), fullCheckAll = full ?: p.fullCheckAll) }
        val before = History.list(repo).firstOrNull { it.startedAt < started && it.complete }
        state.value = RunState(repo, true, kept + sources.map { RunRow(it.entry) }, started, partial = partial)
        // Saves the run while it goes, at most once a second, so a crash loses only the sources still running.
        val dirty = Channel<Unit>(Channel.CONFLATED)
        val saver = scope.launch {
            for (signal in dirty) {
                save(repo, prefs.parallel, prefs.fullCheckAll, partial, unfinished = true)
                delay(SaveGapMillis)
            }
        }
        dirty.trySend(Unit)
        return scope.launch {
            val transport = Engine.transport()
            val settings = RunSettings(
                parallel = prefs.parallel,
                depth = if (prefs.fullCheckAll) CheckDepth.Full else CheckDepth.Quick,
                retryFailed = prefs.retryFailed,
                sourceTimeoutMillis = prefs.sourceTimeoutSeconds.coerceIn(30, 1800) * 1000L,
            )
            val jobs = sources.map { CheckJob(it.entry, it.code, it.hashMatches()) }
            try {
                CheckRunner({ Engine.options(transport) }, settings).run(jobs, listener(before) { dirty.trySend(Unit) })
            } finally {
                transport.close()
                withContext(NonCancellable) {
                    saver.cancelAndJoin()
                    finish(repo, before, prefs.parallel, prefs.fullCheckAll, alerts, partial)
                }
            }
        }.also { job = it }
    }

    // The run as it stands, written to its file. Saving never stops a run.
    private fun save(repo: String, parallel: Int, full: Boolean, partial: Boolean, unfinished: Boolean): RunRecord {
        val now = state.value
        val reports = now.rows.mapNotNull { it.report }
        val record = RunRecord(
            now.startedAt, System.currentTimeMillis(), repo, parallel, full, reports,
            stopped = !unfinished && reports.size < now.rows.size,
            partial = partial,
            unfinished = unfinished,
            planned = now.rows.map { Planned(it.entry.id, it.entry.name) },
            pid = ProcessHandle.current().pid(),
        )
        if (reports.isNotEmpty() || unfinished) runCatching { History.save(record) }
        return record
    }

    // Whether the run is still going in another RepoDex, such as the command line, and not cut short.
    private fun aliveElsewhere(pid: Long): Boolean =
        pid != 0L && pid != ProcessHandle.current().pid() && ProcessHandle.of(pid).map { it.isAlive }.orElse(false)

    fun stop() {
        job?.cancel()
    }

    // Checks one source again in its row, during a run or after it, such as once a person passed its bot check.
    fun recheck(source: LocalSource): Job = scope.launch {
        val id = source.entry.id
        val run = state.value
        // A new run that has yet to reach this source, or is at it now, checks it anyway.
        if (run.rows.firstOrNull { it.entry.id == id }?.status != RowStatus.Done) return@launch
        row(id, run.startedAt) { it.copy(status = RowStatus.Running, step = "load") }
        val prefs = PrefsStore.now
        val transport = Engine.transport()
        val report = try {
            SourceCheck(source.entry, source.code, Engine.options(transport), if (prefs.fullCheckAll) CheckDepth.Full else CheckDepth.Quick, source.hashMatches()) { step ->
                row(id, run.startedAt) { it.copy(step = step.name) }
            }.run()
        } finally {
            transport.close()
        }
        val before = History.list(run.repo).firstOrNull { it.startedAt < run.startedAt && it.complete }
        synchronized(saving) {
            row(id, run.startedAt) { it.copy(status = RowStatus.Done, report = report, change = History.change(report, before?.reports?.firstOrNull { r -> r.sourceId == id })) }
            // A finished run is saved already, so its file takes the new answer too. A running one saves it when it ends.
            if (state.value.let { it.running && it.startedAt == run.startedAt }) return@launch
            History.list(run.repo).firstOrNull { it.startedAt == run.startedAt }?.let { saved ->
                runCatching { History.save(saved.copy(reports = saved.reports.map { if (it.sourceId == id) report else it })) }
            }
        }
    }

    private fun listener(before: RunRecord?, saved: () -> Unit) = object : RunListener {
        val old = before?.reports?.associateBy { it.sourceId }.orEmpty()

        override fun started(entry: SourceEntry) = row(entry.id) { it.copy(status = RowStatus.Running, step = "load") }

        override fun step(entry: SourceEntry, step: CheckStep) = row(entry.id) { it.copy(step = step.name) }

        override fun finished(report: SourceReport) {
            row(report.sourceId) { it.copy(status = RowStatus.Done, report = report, change = History.change(report, old[report.sourceId])) }
            saved()
        }
    }

    // Changes one row. With the start of a run given, only while that run is the one shown.
    private fun row(id: String, started: Long? = null, change: (RunRow) -> RunRow) = state.update { s ->
        if (started != null && s.startedAt != started) s else s.copy(rows = s.rows.map { if (it.entry.id == id) change(it) else it })
    }

    private fun finish(repo: String, before: RunRecord?, parallel: Int, full: Boolean, alerts: Boolean, partial: Boolean) {
        val record = synchronized(saving) {
            save(repo, parallel, full, partial, unfinished = false).also { saved ->
                state.update { it.copy(running = false, finishedAt = saved.finishedAt, stopped = saved.stopped, cutShort = false) }
            }
        }
        if (alerts && !record.stopped && !partial) {
            val changes = History.changes(record.reports, before)
            Alerts.afterRun(changes, state.value.rows.associate { it.entry.id to it.entry.name })
        }
    }

    private fun entryOf(report: SourceReport) = SourceEntry(id = report.sourceId, name = report.name, version = report.version)
}
