package com.repodex.core

import com.repodex.engine.browser.BrowserBroker
import com.repodex.engine.browser.BrowserLog
import com.repodex.engine.browser.ChromeBrowser
import com.repodex.engine.browser.HelperChallengeSolver
import com.repodex.engine.browser.HelperRenderPageFactory
import com.repodex.engine.browser.SystemBrowser
import com.repodex.engine.browser.WebHelper
import com.repodex.engine.browser.webHelperFor
import com.repodex.engine.browser.webHelperName
import java.io.File

// The one hidden browser every screen, the command line and MCP share: the browser helper on the web view of the system,
// and the Chrome or Edge of this computer when the helper cannot run.
object Browser {
    private const val Keep = 300

    private val kept = ArrayDeque<String>()

    // The helper program: the one picked in Settings, the dev build's, the packaged one, or one built in the project.
    val program: File? by lazy {
        val name = webHelperName ?: return@lazy null
        val near = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }.take(4).map { dir ->
            File(dir, "webhelper/target/release/$name")
        }
        (
            sequenceOf(PrefsStore.now.webHelper.takeIf { it.isNotBlank() }?.let(::File), System.getProperty("repodex.webhelper")?.let(::File)) +
                sequenceOf(System.getProperty("compose.application.resources.dir")?.let { File(it, name) }) + near
            ).filterNotNull().firstOrNull { it.isFile }
    }

    // Chrome or Edge, for when there is no helper or it cannot run on this computer.
    val chrome: ChromeBrowser? by lazy {
        BrowserLog.sink = ::note
        val exe = SystemBrowser.find() ?: return@lazy null
        ChromeBrowser(exe, File(AppPaths.root, "browser-chrome"))
    }

    // The helper itself, for windows a person uses, such as picking parts of a site.
    val helper: WebHelper? by lazy {
        BrowserLog.sink = ::note
        val exe = program ?: return@lazy null
        // Windows keeps the folder name of its first version, so passed bot checks are kept.
        webHelperFor(exe, File(AppPaths.root, if (exe.name.endsWith(".exe")) "browser-edge" else "browser"))
    }

    val broker: BrowserBroker? by lazy {
        val web = helper
        val fallback = chrome
        when {
            web != null -> BrowserBroker(HelperRenderPageFactory(web, fallback), HelperChallengeSolver(web, fallback))
            fallback != null -> BrowserBroker(fallback, fallback)
            else -> null
        }
    }

    // Why there is no browser, or null when there is one.
    val missing: String?
        get() = when {
            program != null || chrome != null -> null
            webHelperName == null -> "The hidden browser does not run on this system. Install Chrome or Edge."
            else -> "No browser helper found. Build $webHelperName with cargo (Rust) in webhelper, pick a helper file in Settings, or install Chrome or Edge."
        }

    // What runs the hidden pages, for Settings.
    val shown: String
        get() = when {
            program != null && chrome != null -> "${program?.path}, and ${chrome?.let { SystemBrowser.find()?.path }} when it cannot run"
            program != null -> program!!.path
            chrome != null -> SystemBrowser.find()?.path ?: "Chrome or Edge"
            else -> "none found"
        }

    // The latest lines the browser wrote, oldest first.
    fun lines(): List<String> = synchronized(kept) { kept.toList() }

    private fun note(text: String) {
        synchronized(kept) {
            kept.addLast(text)
            while (kept.size > Keep) kept.removeFirst()
        }
    }
}
