package com.repodex.engine.check

import com.repodex.engine.net.Exchange
import com.repodex.engine.net.ExchangeKind
import com.repodex.engine.net.HostRules
import com.repodex.engine.net.HttpRequest
import com.repodex.engine.net.RawResponse
import com.repodex.engine.net.resolveUrl
import com.repodex.engine.nowMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

// The headers a picture is asked for with: what the title returns, with its referer unless headers already name one.
public object PictureHeaders {
    public fun of(item: JsonObject?): Map<String, String> {
        val given = (item?.get("headers") as? JsonObject).orEmpty()
            .mapNotNull { (name, value) -> (value as? JsonPrimitive)?.takeIf { it.isString }?.let { name to it.content } }.toMap()
        val referer = (item?.get("referer") as? JsonPrimitive)?.takeIf { it.isString && it.content.isNotEmpty() }?.content
        return if (referer == null || given.names("referer")) given else given + ("Referer" to referer)
    }

    // The apps send their web view's agent with a picture whose title names none.
    public fun withAgent(headers: Map<String, String>, agent: String?): Map<String, String> =
        if (agent == null || headers.names("user-agent")) headers else headers + ("User-Agent" to agent)
}

internal fun Map<String, String>.names(header: String): Boolean = keys.any { it.equals(header, true) }

// Tells a picture from a web page or an error by its first bytes, since a site can label either one wrongly.
internal object PictureBytes {
    fun isPicture(body: ByteArray): Boolean {
        fun at(offset: Int, vararg bytes: Int) = body.size >= offset + bytes.size && bytes.indices.all { body[offset + it] == bytes[it].toByte() }
        fun text(offset: Int, word: String) = at(offset, *IntArray(word.length) { word[it].code })
        return at(0, 0xFF, 0xD8, 0xFF) || at(0, 0x89, 0x50, 0x4E, 0x47) || text(0, "GIF8") || text(0, "BM") ||
            (text(0, "RIFF") && text(8, "WEBP")) || text(4, "ftyp") || at(0, 0xFF, 0x0A) || text(4, "JXL ") || isSvg(body)
    }

    private fun isSvg(body: ByteArray): Boolean {
        val head = body.decodeToString(0, minOf(body.size, 1024)).lowercase()
        return "<svg" in head && "<html" !in head && "<!doctype html" !in head
    }
}

private const val CoverTries = 3
private const val LazyPage = "boundless-lazy-page"
private const val PictureTimeoutMillis = 20_000L
private val SourceCheck.pictureWait: Long get() = minOf(PictureTimeoutMillis, options.rules.timeoutMillis)

// How one picture answered. Unsure is a problem that says nothing about the source, such as a bot check or a slow line.
// Referer is the address that made a refused picture load.
private class Shot(val url: String, val path: String, val problem: String?, val unsure: Boolean = false, val referer: String? = null)

// One request with redirects followed, null when no answer came in time.
internal suspend fun SourceCheck.download(url: String, headers: Map<String, String> = emptyMap()): RawResponse? = withTimeoutOrNull(pictureWait) {
    var at = url
    var response = options.transport.send(HttpRequest(at, headers = headers))
    var hops = 0
    while (response.status in 300..399 && hops++ < 5) {
        at = resolveUrl(at, response.headers["location"] ?: break)
        response = options.transport.send(HttpRequest(at, headers = headers))
    }
    response
}

// One picture to try: its address, what the app would send with it, and where in the result it was.
private class Wanted(val url: String, val headers: Map<String, String>, val path: String)

// Covers must load and not only look like addresses. A few spread over the page stand for all of them.
// Gives false when they failed, so the caller does not wait on the same broken host again.
internal suspend fun SourceCheck.covers(name: String, titles: List<JsonObject>, at: String = "results"): Boolean {
    val listed = titles.withIndex().filter { (_, item) -> text(item, "image").orEmpty().startsWith("http") }
    if (listed.isEmpty()) return true
    val picked = (0 until CoverTries).map { it * listed.size / CoverTries }.distinct().map { listed[it] }
    return load(name, picked.map { (index, item) ->
        Wanted(text(item, "image").orEmpty(), PictureHeaders.of(item), if (titles.size == 1) "$at.image" else "$at[$index].image")
    }, "on every title")
}

// The first and the last page of an opened chapter must load, with the referer the chapter returns.
internal suspend fun SourceCheck.pagePictures(name: String, chapter: JsonElement) {
    val root = chapter as? JsonObject ?: return
    val shared = PictureHeaders.of(root)
    val pages = (root["pages"] as? JsonArray).orEmpty().mapIndexedNotNull { i, page ->
        val own = page as? JsonObject
        val url = (page as? JsonPrimitive)?.contentOrNull ?: text(own, "url")
        // A lazy page has no address until the reader asks for it.
        if (url == null || !url.startsWith("http") || LazyPage in url) return@mapIndexedNotNull null
        val headers = PictureHeaders.of(own)
        Wanted(url, if (headers.names("referer")) headers else shared + headers, "pages[$i]")
    }
    if (pages.isNotEmpty()) load(name, listOf(pages.first(), pages.last()).distinctBy { it.url }, "next to pages")
}

private suspend fun SourceCheck.load(name: String, picked: List<Wanted>, where: String): Boolean {
    val started = nowMillis()
    val shots = coroutineScope { picked.map { async { shoot(it, where) } }.awaitAll() }
    val millis = nowMillis() - started
    val bad = shots.filter { it.problem != null }
    if (bad.isEmpty()) {
        add(name, Outcome.Pass, if (shots.size == 1) "loads" else "${shots.size} of ${shots.size} load", millis)
        return true
    }
    val worst = bad.firstOrNull { it.referer != null } ?: bad.firstOrNull { !it.unsure } ?: bad.first()
    val none = bad.size == shots.size
    // One picture can be missing on the site itself, several at once with none that loads cannot.
    val broken = worst.referer != null || (none && bad.count { !it.unsure } > 1)
    val outcome = if (broken) Outcome.Fail else Outcome.Warn
    val count = if (shots.size == 1) "does not load" else if (none) "none of ${shots.size} load" else "${bad.size} of ${shots.size} do not load"
    add(name, outcome, "$count: ${worst.problem}", millis, bad.map { IssueLine(outcome.name, it.path, "${it.problem} (${it.url})") })
    return !none
}

private suspend fun SourceCheck.shoot(wanted: Wanted, where: String): Shot {
    val url = wanted.url
    val path = wanted.path
    val host = HostRules.hostOf(url) ?: url
    val headers = PictureHeaders.withAgent(wanted.headers, options.rules.userAgent)
    val response = try {
        download(url, headers)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        // The network adds the whole address to its message, and a stall in the middle is slow, not broken.
        val said = (error.message ?: error.toString()).substringBefore(" [url=")
        return Shot(url, path, "$host: $said", unsure = said.startsWith("Socket timeout"))
    } ?: return Shot(url, path, "$host did not finish in ${pictureWait / 1000} s, so it is slow or busy", unsure = true)
    if (loaded(response)) return Shot(url, path, null)
    val site = entryOf.website?.let { Regex("^https?://[^/?#]+").find(it)?.value }?.plus("/")
    if (site != null && !headers.names("referer")) {
        val again = try {
            download(url, headers + ("Referer" to site))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            null
        }
        if (again != null && loaded(again)) {
            return Shot(url, path, "$host answers ${response.status} without the site's address. Return referer: '$site' $where", referer = site)
        }
    }
    val check = BotCheck.kindOf(asExchange(url, headers, response))
    if (check != null) return Shot(url, path, "$host shows a bot check ($check) in place of the picture", unsure = true)
    val said = if (response.status in 200..299) "answers something that is not a picture" else "answers ${response.status}"
    return Shot(url, path, "$host $said")
}

private fun loaded(response: RawResponse): Boolean = response.status in 200..299 && PictureBytes.isPicture(response.body)

private fun SourceCheck.asExchange(url: String, headers: Map<String, String>, response: RawResponse) = Exchange(
    id = 0,
    sourceId = entryOf.id,
    request = HttpRequest(url, headers = headers),
    kind = ExchangeKind.Network,
    status = response.status,
    responseHeaders = response.headers,
    responseBody = response.body.decodeToString(0, minOf(response.body.size, 4096)),
    startedAt = nowMillis(),
    millis = 0,
)
