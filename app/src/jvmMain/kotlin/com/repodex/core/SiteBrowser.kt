package com.repodex.core

import com.repodex.engine.browser.ChallengeCheck
import com.repodex.engine.browser.WebHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

// The browser window an AI app works in. It is the browser sources, bot checks and Blocks use, with the same cookies,
// so a check the person passed counts here too. It opens once and stays until the AI app or the person closes it.
object SiteBrowser {
    // Where the window is, and whether a bot check stands in the way.
    data class Where(val url: String, val title: String, val check: Boolean)

    class NotOpen : IllegalArgumentException("No page is open. Start with browser_open")

    private val turn = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var page: Long? = null

    @Volatile private var hidden = false

    private var marks = 0

    val isHidden: Boolean get() = hidden

    private val helper: WebHelper
        get() = Browser.helper?.takeIf { it.usable } ?: throw IllegalArgumentException(Browser.missing ?: "The browser helper cannot run here")

    // One thing at a time, as every answer is about the page the window is on.
    suspend fun <T> use(work: suspend SiteBrowser.() -> T): T = turn.withLock { work(this) }

    // Goes to the address in the open window, or opens one. A window a person can see and a hidden one take each other's place.
    suspend fun open(url: String, hide: Boolean): Where {
        if (page != null && hidden != hide) close()
        val open = page
        if (open != null) {
            withTimeoutOrNull(LoadLimit) { helper.ask("load", mapOf("page" to JsonPrimitive(open), "url" to JsonPrimitive(url))) }
            return settle()
        }
        val web = helper
        web.pageOpened()
        val made = try {
            val asked = if (hide) web.ask("open") else web.ask("show", mapOf("url" to JsonPrimitive(url)))
            (asked["page"] as? JsonPrimitive)?.longOrNull ?: throw IllegalStateException("The browser gave no page")
        } catch (error: Throwable) {
            web.pageClosed()
            throw error
        }
        page = made
        hidden = hide
        // Only a window tells that it closed, whoever closed it.
        if (!hide) scope.launch {
            web.awaitClosed(made)
            if (page == made) page = null
            web.pageClosed()
        }
        try {
            web.ask("first", mapOf("page" to JsonPrimitive(made), "script" to JsonPrimitive(SiteScripts.ROOM)))
            if (hide) withTimeoutOrNull(LoadLimit) { web.ask("load", mapOf("page" to JsonPrimitive(made), "url" to JsonPrimitive(url))) }
            return settle()
        } catch (error: IllegalArgumentException) {
            // A window that never showed a page is of no use to anyone.
            close()
            throw error
        }
    }

    // Runs a script an AI app wrote. Null when it has a mistake in how it is written, or moved the page on.
    suspend fun run(script: String, limit: Duration = 25.seconds): String? = coroutineScope {
        val mark = ++marks
        val answer = async { eval(SiteScripts.own(script, mark), limit) }
        // A page reads a script at once, however long that then takes. One it has not begun by now it could not read.
        repeat(4) {
            withTimeoutOrNull(400.milliseconds) { answer.join() }
            if (answer.isCompleted || eval(SiteScripts.ran(mark), 3.seconds) == "true") return@coroutineScope answer.await()
        }
        answer.cancel()
        null
    }

    // Runs one expression in the page. Null when the page gave no answer, as one that is moving on does.
    suspend fun eval(script: String, limit: Duration = 10.seconds): String? {
        val id = page ?: throw NotOpen()
        val answer = withTimeoutOrNull(limit) { helper.ask("eval", mapOf("page" to JsonPrimitive(id), "script" to JsonPrimitive(script))) }
        return (answer?.get("value") as? JsonPrimitive)?.contentOrNull
    }

    suspend fun json(script: String, limit: Duration = 10.seconds): JsonObject? =
        eval(script, limit)?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }

    // Waits until the page stands still, but no longer than a slow site needs. After that what it asks for is recorded.
    suspend fun settle(limit: Duration = 20.seconds): Where {
        val clock = TimeSource.Monotonic.markNow()
        var last = Where("", "", false)
        var size = -1
        var quiet = 0
        while (clock.elapsedNow() < limit) {
            val state = json(SiteScripts.state(ChallengeCheck.pageScript), 3.seconds)
            val url = (state?.get("url") as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (state != null && url.startsWith("http")) {
                last = Where(url, (state["title"] as? JsonPrimitive)?.contentOrNull.orEmpty(), (state["check"] as? JsonPrimitive)?.booleanOrNull == true)
                val now = (state["size"] as? JsonPrimitive)?.intOrNull ?: 0
                val ready = (state["ready"] as? JsonPrimitive)?.contentOrNull
                // A page can wait on one slow picture for long, so standing still counts for more than being done.
                quiet = if (now == size && now > 12) quiet + 1 else 0
                size = now
                if (!last.check && quiet >= (if (ready == "complete") 2 else 8)) break
                if (last.check && clock.elapsedNow() > CheckLimit) break
            }
            if (page == null) throw IllegalArgumentException("The window was closed")
            delay(300.milliseconds)
        }
        if (last.url.isEmpty()) throw IllegalArgumentException("The page did not load in ${limit.inWholeSeconds} seconds. fetch_url can tell why.")
        if (!last.check) eval(SiteScripts.RECORD)
        return last
    }

    suspend fun close(): Boolean {
        val id = page ?: return false
        page = null
        try {
            helper.ask("close", mapOf("page" to JsonPrimitive(id)))
        } catch (error: Exception) {
            if (error is CancellationException) throw error
        }
        if (hidden) helper.pageClosed()
        return true
    }

    private val LoadLimit = 25.seconds

    // Some checks pass by themselves within a few seconds. After that one needs the person.
    private val CheckLimit = 8.seconds
}
