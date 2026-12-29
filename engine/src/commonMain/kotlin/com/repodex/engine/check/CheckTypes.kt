package com.repodex.engine.check

import com.repodex.engine.shape.Issue
import kotlinx.serialization.Serializable

// How a step or a whole source came out, worst first.
@Serializable
public enum class Outcome { Fail, Warn, Pass, Skip }

// One step of a source check, such as browse or chapters.
@Serializable
public data class CheckStep(
    val name: String,
    val outcome: Outcome,
    val detail: String = "",
    val millis: Long = 0,
    val issues: List<IssueLine> = emptyList(),
)

// A shape problem kept in a form that can be saved.
@Serializable
public data class IssueLine(val severity: String, val path: String, val message: String) {
    public companion object {
        public fun of(issue: Issue): IssueLine = IssueLine(issue.severity.name, issue.path, issue.message)
    }
}

// Everything one check of one source found.
@Serializable
public data class SourceReport(
    val sourceId: String,
    val name: String,
    val version: String,
    val steps: List<CheckStep>,
    val millis: Long,
    val startedAt: Long,
    val attempts: Int = 1,
    val requests: Int = 0,
    // Pages where a bot check stayed, for a person to pass by hand.
    val botChecks: List<String> = emptyList(),
) {
    public val outcome: Outcome
        get() = when {
            steps.any { it.outcome == Outcome.Fail } -> Outcome.Fail
            steps.any { it.outcome == Outcome.Warn } -> Outcome.Warn
            else -> Outcome.Pass
        }

    public val firstProblem: CheckStep?
        get() = steps.firstOrNull { it.outcome == Outcome.Fail } ?: steps.firstOrNull { it.outcome == Outcome.Warn }

    // Failed on a bot check a person may pass, and not on a real fault of the source.
    public val needsPass: Boolean
        get() = outcome == Outcome.Fail && (botChecks.isNotEmpty() || steps.any { it.outcome == Outcome.Fail && BotCheck.inText(it.detail) })

    // The page to pass the check on: one the browser saw, else the first address in the failure, else null for the site itself.
    // Older runs name the front page first, which may show no check, so a real page of the same host goes before it.
    public val passAt: String?
        get() = botChecks.firstOrNull { hostOf(it) == hostOf(botChecks.first()) && it.substringAfter("://").trimEnd('/').contains('/') }
            ?: botChecks.firstOrNull() ?: steps.firstOrNull { it.outcome == Outcome.Fail && BotCheck.inText(it.detail) }
            ?.let { Regex("https?://[^\\s\"')]+").find(it.detail)?.value?.trimEnd('.', ',', ':') }

    public val summary: String
        get() = firstProblem?.let { "${it.name}: ${it.detail}" } ?: "All ${steps.count { it.outcome == Outcome.Pass }} steps passed"
}

// How deep a check goes: quick for checking many sources, full for one.
@Serializable
public enum class CheckDepth { Quick, Full }
