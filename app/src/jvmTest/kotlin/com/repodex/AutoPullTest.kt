package com.repodex

import com.repodex.core.AutoPull
import com.repodex.core.Git
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// Uses two folders on this computer, one standing in for the project on GitHub.
class AutoPullTest {
    private val root = createTempDirectory("autopull").toFile()
    private val project = File(root, "github.com/project").apply { mkdirs() }
    private val copy = File(root, "copy")

    init {
        git(project, "init", "-q", "-b", "main")
        commit(project, "one")
        git(root, "clone", "-q", project.path, copy.path)
    }

    @AfterTest
    fun clean() {
        root.deleteRecursively()
    }

    private fun git(folder: File, vararg args: String) {
        val result = Git.run(folder, "-c", "user.name=Test", "-c", "user.email=test@example.org", "-c", "commit.gpgsign=false", *args)
        check(result.ok) { result.out }
    }

    private fun commit(folder: File, text: String) {
        File(folder, "index.js").writeText(text)
        git(folder, "add", "-A")
        git(folder, "commit", "-q", "-m", text)
    }

    private val now: String get() = File(copy, "index.js").readText()

    @Test
    fun `a folder that is behind is pulled, once in five minutes`() {
        commit(project, "two")
        commit(project, "three")
        assertEquals("Pulled 2 new commits from GitHub", AutoPull.run(copy))
        assertEquals("three", now)
        commit(project, "four")
        assertNull(AutoPull.run(copy))
        assertEquals("three", now)
    }

    @Test
    fun `a folder with edits is left alone`() {
        commit(project, "two")
        File(copy, "index.js").writeText("mine")
        assertNull(AutoPull.run(copy))
        assertEquals("mine", now)
    }

    @Test
    fun `a folder with commits of its own is left alone`() {
        commit(project, "two")
        commit(copy, "mine")
        assertNull(AutoPull.run(copy))
        assertEquals("mine", now)
    }

    @Test
    fun `nothing changes when a check started meanwhile`() {
        commit(project, "two")
        assertNull(AutoPull.run(copy) { false })
        assertEquals("one", now)
    }

    @Test
    fun `a folder from somewhere else is left alone`() {
        commit(project, "two")
        git(copy, "remote", "set-url", "origin", File(root, "elsewhere").path)
        assertNull(AutoPull.run(copy))
        assertEquals("one", now)
    }
}
