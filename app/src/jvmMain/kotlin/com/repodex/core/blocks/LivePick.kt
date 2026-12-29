package com.repodex.core.blocks

import com.repodex.engine.browser.WebHelper
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

// A visible window of the site. It works as usual until the person turns picking on.
// From then on a click on any part asks RepoDex what it could become, and the answer shows on the page.
class LivePick(private val helper: WebHelper) : PickWindow {
    private var page: Long? = null

    override val open: Boolean get() = page != null

    // Every page the window opens starts anew, so the mode and the question are kept here and told to each of them.
    @Volatile private var browsing = true

    @Volatile private var question: JsonObject = PickUpdate.ask(null)

    // The page of the step the window was last sent to.
    @Volatile private var sent = ""

    private val script = PickScript.make(null, 0, 0)

    override suspend fun open(url: String, html: String) {
        close()
        helper.pageOpened()
        val made = try {
            (helper.ask("show", mapOf("url" to JsonPrimitive(url)))["page"] as? JsonPrimitive)?.longOrNull
        } catch (error: Throwable) {
            helper.pageClosed()
            throw error
        }
        if (made == null) {
            helper.pageClosed()
            return
        }
        page = made
        sent = url
        browsing = true
        helper.ask("first", mapOf("page" to JsonPrimitive(made), "script" to JsonPrimitive(script)))
        quiet("eval", mapOf("page" to JsonPrimitive(made), "script" to JsonPrimitive("$script; true")))
    }

    // Waits until the person closes the window.
    override suspend fun closed() {
        val id = page ?: return
        helper.awaitClosed(id)
        if (page == id) {
            page = null
            helper.pageClosed()
        }
    }

    override suspend fun poll(): List<PickEvent> {
        val id = page ?: return emptyList()
        val text = value(id, "JSON.stringify({ fresh: !!window.__tsUpdate && !window.__tsTold, picks: (window.__tsPicks || []).splice(0) })") ?: return emptyList()
        val got = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return emptyList()
        val list = (got["picks"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        list.forEach { item -> (item["browse"] as? JsonPrimitive)?.booleanOrNull?.let { browsing = it } }
        if ((got["fresh"] as? JsonPrimitive)?.booleanOrNull == true) {
            val all = JsonObject(PickUpdate.theme(PickScript.dark) + question + PickUpdate.browse(browsing))
            run(id, "(window.__tsUpdate($all), window.__tsTold = true)")
        }
        return list.filterNot { "browse" in it }.map(PickEvent::parse)
    }

    // Goes to the page of the step when the step moved on to another one. Where the person went by themselves is left alone.
    // It does not move either when the step reads the page the window is on, as loading that again would close what was opened there.
    suspend fun follow(url: String, move: Boolean) {
        val id = page ?: return
        if (PageAddress.same(url, sent)) return
        sent = url
        if (!move || PageAddress.same(url, value(id, "location.href").orEmpty())) return
        run(id, "location.href = ${JsonPrimitive(url)}")
    }

    override suspend fun update(message: JsonObject) {
        if ("ask" in message) question = message
        val id = page ?: return
        run(id, "window.__tsUpdate && window.__tsUpdate($message)")
    }

    override suspend fun close() {
        val id = page ?: return
        page = null
        withContext(NonCancellable) {
            quiet("close", mapOf("page" to JsonPrimitive(id)))
            helper.pageClosed()
        }
    }

    private suspend fun value(id: Long, script: String): String? =
        runCatching { helper.ask("eval", mapOf("page" to JsonPrimitive(id), "script" to JsonPrimitive(script)))["value"] as? JsonPrimitive }.getOrNull()?.contentOrNull

    // The helper gives back the first statement, so the script has to be a single one.
    private suspend fun run(id: Long, script: String) = quiet("eval", mapOf("page" to JsonPrimitive(id), "script" to JsonPrimitive(script)))

    private suspend fun quiet(op: String, fields: Map<String, JsonPrimitive>) {
        try {
            helper.ask(op, fields)
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException) throw error
        }
    }
}
