package com.repodex.core

import java.io.File

// Keeps a folder that came from GitHub up to date, so sources are not checked on old files.
object AutoPull {
    private const val EveryMillis = 5 * 60_000L
    private val lastTry = HashMap<String, Long>()

    // Says what was pulled, or null when nothing was. Allowed is asked again right before any file changes.
    fun run(folder: File, allowed: () -> Boolean = { true }): String? {
        if (!Git.installed || !Git.isRepo(folder)) return null
        if (Git.remote(folder)?.contains("github.com") != true || !due(folder)) return null
        // A sign in window must not open by itself, and a dead line must not hold up a check.
        if (!Git.run(folder, "-c", "credential.interactive=false", "fetch", "--prune", timeoutSeconds = 20).ok) return null
        val (ahead, behind) = Git.aheadBehind(folder) ?: return null
        // A folder with edits or commits of its own is left to the person.
        if (behind == 0 || ahead > 0 || Git.changes(folder).isNotEmpty() || !allowed()) return null
        if (!Git.run(folder, "merge", "--ff-only", "@{upstream}").ok) return null
        return "Pulled $behind new commit${if (behind == 1) "" else "s"} from GitHub"
    }

    private fun due(folder: File): Boolean = synchronized(lastTry) {
        val now = System.currentTimeMillis()
        val last = lastTry[folder.absolutePath]
        (last == null || now - last >= EveryMillis).also { if (it) lastTry[folder.absolutePath] = now }
    }
}
