package com.repodex.engine.browser

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.util.concurrent.CompletionStage
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.seconds

public class CdpException(message: String) : IOException(message)

// One DevTools socket to a browser. Calls answer by id, and events go to every listener.
public class CdpConnection private constructor(private val socket: WebSocket) {
    private val ids = AtomicLong(1)
    private val waiting = ConcurrentHashMap<Long, CompletableDeferred<JsonObject>>()
    private val listeners = CopyOnWriteArrayList<(method: String, params: JsonObject, session: String?) -> Unit>()
    public val closed: CompletableDeferred<Unit> = CompletableDeferred()

    public fun listen(listener: (method: String, params: JsonObject, session: String?) -> Unit): () -> Unit {
        listeners += listener
        return { listeners -= listener }
    }

    public suspend fun call(method: String, params: JsonObject = JsonObject(emptyMap()), session: String? = null, seconds: Int = 30): JsonObject {
        if (closed.isCompleted) throw CdpException("The browser is closed")
        val id = ids.getAndIncrement()
        val answer = CompletableDeferred<JsonObject>()
        waiting[id] = answer
        val message = buildJsonObject {
            put("id", id)
            put("method", method)
            put("params", params)
            session?.let { put("sessionId", it) }
        }
        synchronized(socket) { socket.sendText(message.toString(), true).get(10, TimeUnit.SECONDS) }
        return try {
            withTimeout(seconds.seconds) { answer.await() }
        } finally {
            waiting.remove(id)
        }
    }

    public fun close() {
        runCatching { socket.sendClose(WebSocket.NORMAL_CLOSURE, "").get(2, TimeUnit.SECONDS) }
        runCatching { socket.abort() }
        finish()
    }

    private fun finish() {
        closed.complete(Unit)
        waiting.values.forEach { it.completeExceptionally(CdpException("The browser closed")) }
    }

    private fun receive(text: String) {
        val o = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        val id = (o["id"] as? JsonPrimitive)?.longOrNull
        if (id != null) {
            val answer = waiting[id] ?: return
            val error = o["error"] as? JsonObject
            if (error != null) answer.completeExceptionally(CdpException(error["message"]?.jsonPrimitive?.contentOrNull ?: "DevTools error"))
            else answer.complete(o["result"] as? JsonObject ?: JsonObject(emptyMap()))
            return
        }
        val method = o["method"]?.jsonPrimitive?.contentOrNull ?: return
        val params = o["params"] as? JsonObject ?: JsonObject(emptyMap())
        val session = o["sessionId"]?.jsonPrimitive?.contentOrNull
        listeners.forEach { runCatching { it(method, params, session) } }
    }

    public companion object {
        public fun connect(endpoint: String): CdpConnection {
            val parts = StringBuilder()
            var made: CdpConnection? = null
            val ready = java.util.concurrent.CompletableFuture<CdpConnection>()
            val socket = HttpClient.newHttpClient().newWebSocketBuilder().connectTimeout(java.time.Duration.ofSeconds(10))
                .buildAsync(URI(endpoint), object : WebSocket.Listener {
                    override fun onText(ws: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                        parts.append(data)
                        if (last) {
                            val text = parts.toString()
                            parts.setLength(0)
                            (made ?: ready.get()).receive(text)
                        }
                        ws.request(1)
                        return null
                    }

                    override fun onClose(ws: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
                        (made ?: ready.getNow(null))?.finish()
                        return null
                    }

                    override fun onError(ws: WebSocket, error: Throwable) {
                        (made ?: ready.getNow(null))?.finish()
                    }
                }).get(15, TimeUnit.SECONDS)
            return CdpConnection(socket).also {
                made = it
                ready.complete(it)
            }
        }
    }
}

// The Chrome or Edge of this computer, found where it usually installs.
public object SystemBrowser {
    public const val name: String = "Chrome or Edge"

    public fun find(): File? = candidates().firstOrNull { it.isFile && it.canExecute() }

    private fun candidates(): List<File> {
        val os = System.getProperty("os.name").lowercase()
        val home = System.getProperty("user.home")
        return when {
            "mac" in os -> listOf("Google Chrome", "Microsoft Edge", "Chromium", "Brave Browser").flatMap { app ->
                listOf(File("/Applications/$app.app/Contents/MacOS/$app"), File("$home/Applications/$app.app/Contents/MacOS/$app"))
            }
            "win" in os -> {
                val roots = listOfNotNull(System.getenv("ProgramFiles"), System.getenv("ProgramFiles(x86)"), System.getenv("LOCALAPPDATA"))
                roots.flatMap { root ->
                    listOf(File(root, "Google/Chrome/Application/chrome.exe"), File(root, "Microsoft/Edge/Application/msedge.exe"), File(root, "BraveSoftware/Brave-Browser/Application/brave.exe"))
                }
            }
            else -> {
                val names = listOf("google-chrome", "google-chrome-stable", "chromium", "chromium-browser", "microsoft-edge", "microsoft-edge-stable", "brave-browser")
                val path = System.getenv("PATH").orEmpty().split(File.pathSeparator)
                names.flatMap { n -> path.map { File(it, n) } } + listOf(File("/snap/bin/chromium"))
            }
        }
    }
}

// A running browser with its DevTools socket. hidden runs without a window.
internal class ChromeProcess private constructor(private val process: ProcessHandle?, val connection: CdpConnection, val hidden: Boolean) {
    val alive: Boolean get() = (process?.isAlive ?: true) && !connection.closed.isCompleted

    fun stop() {
        runCatching { kotlinx.coroutines.runBlocking { withTimeout(2.seconds) { connection.call("Browser.close") } } }
        process?.let { p ->
            runCatching { p.onExit().get(3, TimeUnit.SECONDS) }
            if (p.isAlive) {
                p.descendants().forEach { runCatching { it.destroyForcibly() } }
                p.destroyForcibly()
            }
        }
        connection.close()
    }

    companion object {
        private const val PortFile = "DevToolsActivePort"
        private const val ModeFile = "repodex-mode"

        private fun leftOver(profile: File): Pair<CdpConnection, Boolean>? {
            val lines = runCatching { File(profile, PortFile).readLines() }.getOrNull() ?: return null
            val port = lines.firstOrNull()?.trim()?.toIntOrNull() ?: return null
            val path = lines.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val connection = runCatching { CdpConnection.connect("ws://127.0.0.1:$port$path") }.getOrNull() ?: return null
            val hidden = runCatching { File(profile, ModeFile).readText().trim() }.getOrDefault("hidden") == "hidden"
            runCatching { kotlinx.coroutines.runBlocking { connection.call("Target.setDiscoverTargets", buildJsonObject { put("discover", true) }) } }
            return connection to hidden
        }

        fun launch(program: File, profile: File, hidden: Boolean): ChromeProcess {
            profile.mkdirs()
            // A browser of ours left running holds the profile. Take it over when it is in the mode asked for, close it when not.
            leftOver(profile)?.let { (connection, wasHidden) ->
                if (wasHidden == hidden) {
                    BrowserLog.say("reuse the browser already running on the profile")
                    return ChromeProcess(null, connection, hidden)
                }
                BrowserLog.say("close the browser left running on the profile")
                ChromeProcess(null, connection, wasHidden).stop()
                Thread.sleep(500)
            }
            File(profile, PortFile).delete()
            val flags = mutableListOf(
                program.absolutePath,
                "--user-data-dir=${profile.absolutePath}",
                "--remote-debugging-port=0",
                "--remote-debugging-address=127.0.0.1",
                "--no-first-run",
                "--no-default-browser-check",
                "--disable-extensions",
                "--disable-sync",
                "--disable-background-networking",
                "--disable-component-update",
                "--mute-audio",
                "--disable-background-timer-throttling",
                "--disable-renderer-backgrounding",
                "--disable-backgrounding-occluded-windows",
                // Sites see a person's browser, not one that says it is automated.
                "--disable-blink-features=AutomationControlled",
            )
            flags += if (hidden) listOf("--headless=new", "--window-size=1280,800", "about:blank") else listOf("--window-size=1180,860", "about:blank")
            BrowserLog.say("start ${if (hidden) "hidden" else "window"}: ${program.name}")
            val process = ProcessBuilder(flags).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
            val deadline = System.currentTimeMillis() + 30_000
            while (System.currentTimeMillis() < deadline) {
                if (!process.isAlive) throw CdpException("The browser exited as it started. Another copy may be using its profile.")
                val lines = runCatching { File(profile, PortFile).readLines() }.getOrDefault(emptyList())
                val port = lines.firstOrNull()?.trim()?.toIntOrNull()
                val path = lines.getOrNull(1)?.trim()
                if (port != null && !path.isNullOrEmpty()) {
                    val connection = CdpConnection.connect("ws://127.0.0.1:$port$path")
                    kotlinx.coroutines.runBlocking { connection.call("Target.setDiscoverTargets", buildJsonObject { put("discover", true) }) }
                    File(profile, ModeFile).writeText(if (hidden) "hidden" else "window")
                    return ChromeProcess(process.toHandle(), connection, hidden)
                }
                Thread.sleep(100)
            }
            process.destroyForcibly()
            throw CdpException("The browser did not open its DevTools port in time")
        }
    }
}

internal fun JsonElement?.cdpText(): String? = (this as? JsonPrimitive)?.contentOrNull
