package com.repodex.engine.browser

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds

// How long the browser stays with no page open before it ends, which frees all of its memory.
private const val ChromeIdleMs = 60_000L

// The Chrome or Edge of this computer, driven over DevTools, for when the browser helper cannot run here.
// It gives hidden pages and the window a person passes a check in, like the helper does, on one profile of its own.
public class ChromeBrowser(private val program: File, private val profile: File) : RenderPageFactory, ChallengeSolver {
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pages = AtomicInteger()
    private var process: ChromeProcess? = null
    private var idle: Job? = null

    @Volatile
    internal var agent: String = ""
        private set

    init {
        // The browser goes when the app goes, so it never holds the profile after.
        Runtime.getRuntime().addShutdownHook(Thread { runCatching { process?.stop() } })
    }

    override suspend fun open(userAgent: String?): RenderPage {
        pageOpened()
        try {
            val browser = running(hidden = true)
            val cdp = browser.connection
            val params = buildJsonObject {
                put("url", "about:blank")
                // A window a person has open takes hidden work as a tab in the background.
                if (!browser.hidden) put("background", true)
            }
            val target = cdp.call("Target.createTarget", params)["targetId"].cdpText() ?: throw PageLoadException("The browser gave no page")
            val session = cdp.call("Target.attachToTarget", buildJsonObject { put("targetId", target); put("flatten", true) })["sessionId"].cdpText()
                ?: throw PageLoadException("The browser gave no page")
            cdp.call("Page.enable", session = session)
            cdp.call("Runtime.enable", session = session)
            val wanted = userAgent ?: agent
            if (wanted.isNotEmpty()) cdp.call("Network.setUserAgentOverride", buildJsonObject { put("userAgent", wanted) }, session)
            return ChromePage(this, cdp, target, session)
        } catch (error: Throwable) {
            pageClosed()
            if (error is CdpException) throw PageLoadException(error.message ?: "The browser did not open a page")
            throw error
        }
    }

    override suspend fun solve(url: String) {
        pageOpened()
        try {
            val browser = running(hidden = false)
            val cdp = browser.connection
            val target = cdp.call("Target.createTarget", buildJsonObject { put("url", url); put("newWindow", true) })["targetId"].cdpText() ?: return
            val site = url.substringAfter("://").substringBefore('/')
            BrowserLog.say("a window is open for a person to pass the bot check at $site")
            val gone = CompletableDeferred<Unit>()
            val stop = cdp.listen { method, params, _ ->
                if (method == "Target.targetDestroyed" && params["targetId"].cdpText() == target) gone.complete(Unit)
            }
            cdp.closed.invokeOnCompletion { gone.complete(Unit) }
            var open = true
            try {
                val session = cdp.call("Target.attachToTarget", buildJsonObject { put("targetId", target); put("flatten", true) })["sessionId"].cdpText()
                val end = if (session == null) {
                    gone.await()
                    PassEnd.Closed
                } else {
                    ChallengeWaiter.personDone(ChromePage(this, cdp, target, session)) { gone.await() }
                }
                open = end != PassEnd.Closed
                BrowserLog.say(end.words(site))
                if (end == PassEnd.Refused) throw ChallengeStillShowing(url)
            } finally {
                stop()
                if (open) withContext(NonCancellable) { runCatching { cdp.call("Target.closeTarget", buildJsonObject { put("targetId", target) }, seconds = 5) } }
            }
        } finally {
            pageClosed()
        }
        // The window goes, so the next hidden page starts headless on the same profile, with what the person passed.
        lock.withLock { if (pages.get() <= 0) process?.let { withContext(Dispatchers.IO) { it.stop() } }.also { process = null } }
    }

    internal fun pageOpened() {
        pages.incrementAndGet()
        idle?.cancel()
    }

    internal fun pageClosed() {
        if (pages.decrementAndGet() > 0) return
        idle?.cancel()
        idle = scope.launch {
            delay(ChromeIdleMs)
            lock.withLock {
                if (pages.get() <= 0) process?.let { withContext(Dispatchers.IO) { it.stop() } }.also { process = null }
            }
        }
    }

    // The browser in the mode asked for. A window a person uses is never closed for hidden work.
    private suspend fun running(hidden: Boolean): ChromeProcess = lock.withLock {
        val now = process
        if (now != null && now.alive) {
            if (now.hidden == hidden || hidden) return@withLock now
            BrowserLog.say("the browser opens a window, hidden pages start again")
            withContext(Dispatchers.IO) { now.stop() }
        }
        val started = withContext(Dispatchers.IO) { ChromeProcess.launch(program, profile, hidden) }
        // Headless Chrome names itself in its user agent, which sites refuse, so pages send the plain name.
        agent = started.connection.call("Browser.getVersion")["userAgent"].cdpText().orEmpty().replace("HeadlessChrome", "Chrome")
        BrowserLog.say("the browser started: ${program.name}")
        process = started
        started
    }
}

// One hidden page of Chrome or Edge. Its eval waits for a promise, as the helper's does.
internal class ChromePage(
    private val browser: ChromeBrowser,
    private val cdp: CdpConnection,
    private val target: String,
    private val session: String,
) : RenderPage {
    override val waits: Boolean get() = true

    override suspend fun load(url: String) = navigate(url)

    // The markup answers the request for the address, so it runs there with the cookies of the site.
    override suspend fun loadMarkup(html: String, baseUrl: String) {
        val wanted = baseUrl.substringBefore('#')
        cdp.call(
            "Fetch.enable",
            buildJsonObject { put("patterns", buildJsonArray { add(buildJsonObject { put("urlPattern", "*"); put("resourceType", "Document") }) }) },
            session,
        )
        val stop = cdp.listen { method, params, from ->
            if (from != session || method != "Fetch.requestPaused") return@listen
            val id = params["requestId"].cdpText() ?: return@listen
            val asked = ((params["request"] as? JsonObject)?.get("url")).cdpText().orEmpty().substringBefore('#')
            scope.launch {
                runCatching {
                    if (asked == wanted) {
                        val body = Base64.getEncoder().encodeToString(html.encodeToByteArray())
                        val headers = buildJsonArray { add(buildJsonObject { put("name", "Content-Type"); put("value", "text/html; charset=utf-8") }) }
                        cdp.call("Fetch.fulfillRequest", buildJsonObject { put("requestId", id); put("responseCode", 200); put("responseHeaders", headers); put("body", body) }, session)
                    } else {
                        cdp.call("Fetch.continueRequest", buildJsonObject { put("requestId", id) }, session)
                    }
                }
            }
        }
        try {
            navigate(baseUrl)
        } finally {
            stop()
            runCatching { cdp.call("Fetch.disable", session = session) }
        }
    }

    // A page that answered at all loaded, a bot check included, which is waited out after. Only a page the browser could not reach failed.
    private suspend fun navigate(url: String) {
        val loaded = CompletableDeferred<Unit>()
        val stop = cdp.listen { method, _, from -> if (from == session && method == "Page.loadEventFired") loaded.complete(Unit) }
        try {
            val answer = try {
                cdp.call("Page.navigate", buildJsonObject { put("url", url) }, session)
            } catch (error: CdpException) {
                throw PageLoadException("The page could not be loaded: ${error.message}")
            }
            answer["errorText"].cdpText()?.takeIf { it.isNotEmpty() }?.let { why ->
                throw PageLoadException("The page could not be loaded ($why) at ${url.substringAfter("://").substringBefore('/')}")
            }
            withTimeoutOrNull(60.seconds) { loaded.await() }
        } finally {
            stop()
        }
    }

    // Runs a script and answers with what it gives, as text. A promise is waited for, and a script that throws answers null.
    override suspend fun eval(script: String): String {
        val answer = try {
            cdp.call(
                "Runtime.evaluate",
                buildJsonObject {
                    put("expression", script.trim())
                    put("awaitPromise", true)
                    put("returnByValue", true)
                },
                session,
                seconds = 130,
            )
        } catch (error: CdpException) {
            // A page in the middle of moving has no place to run the script.
            return "null"
        }
        if (answer["exceptionDetails"] != null) return "null"
        val value = (answer["result"] as? JsonObject)?.get("value") ?: return "null"
        return when (value) {
            is JsonPrimitive -> if (value.isString) value.content else value.toString()
            is JsonArray, is JsonObject -> value.toString()
        }
    }

    override suspend fun runFirst(script: String) {
        cdp.call("Page.addScriptToEvaluateOnNewDocument", buildJsonObject { put("source", script) }, session)
    }

    override suspend fun close() {
        try {
            withContext(NonCancellable) { runCatching { cdp.call("Target.closeTarget", buildJsonObject { put("targetId", target) }, seconds = 5) } }
        } finally {
            browser.pageClosed()
        }
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
