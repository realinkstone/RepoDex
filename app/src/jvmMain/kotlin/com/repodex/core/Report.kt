package com.repodex.core

import com.repodex.engine.check.Outcome
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.time.Duration.Companion.seconds

// How long something took, such as 41s, 38m 41s or 1h 5m 5s.
fun took(millis: Long): String = (millis / 1000).seconds.toString()

// Writes a run as Markdown, ready to paste into an issue or a chat.
object Report {
    private val time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun markdown(state: RunState): String = buildString {
        val reports = state.rows.mapNotNull { it.report }
        val broken = reports.count { it.outcome == Outcome.Fail }
        appendLine("# Source check, ${time.format(Instant.ofEpochMilli(state.startedAt).atZone(ZoneId.systemDefault()))}")
        appendLine()
        appendLine("${reports.size - broken} working, $broken broken, ${took(state.finishedAt - state.startedAt)}")
        val groups = state.rows.filter { it.report != null && it.report.outcome != Outcome.Pass }.groupBy { it.change ?: Change.Working }
        for (change in Change.entries) {
            val rows = groups[change] ?: continue
            appendLine()
            appendLine("## ${change.label.replaceFirstChar { it.uppercase() }} (${rows.size})")
            appendLine()
            rows.sortedBy { it.entry.id }.forEach { row -> appendLine("- **${row.entry.id}** ${row.entry.version}: ${row.report!!.summary}") }
        }
    }
}
