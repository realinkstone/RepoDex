package com.repodex.engine

import com.repodex.engine.net.HttpRequest
import com.repodex.engine.net.RawResponse
import com.repodex.engine.net.Transport
import com.repodex.engine.runtime.EngineHost
import com.repodex.engine.runtime.EngineOptions
import com.repodex.engine.runtime.LogLine

// A web of fixed pages, so engine tests never touch the network.
class FakeWeb(private val pages: Map<String, Pair<Int, String>>, private val headers: Map<String, String> = emptyMap()) : Transport {
    val sent = mutableListOf<HttpRequest>()

    override suspend fun send(request: HttpRequest): RawResponse {
        synchronized(sent) { sent += request }
        val (status, body) = pages[request.url] ?: (404 to "not found")
        val type = if (body.trimStart().startsWith("{") || body.trimStart().startsWith("[")) "application/json" else "text/html"
        return RawResponse(status, mapOf("content-type" to type) + headers, body.encodeToByteArray())
    }
}

// Settings, saved state and console lines kept in memory.
class MemoryHost : EngineHost {
    val settings = HashMap<String, String>()
    val stored = HashMap<String, String>()
    val lines = ArrayList<LogLine>()

    override fun setting(sourceId: String, key: String): String? = settings[key]

    override suspend fun store(sourceId: String, key: String, json: String) {
        stored[key] = json
    }

    override suspend fun retrieve(sourceId: String, key: String): String? = stored[key]

    override fun log(line: LogLine) {
        synchronized(lines) { lines += line }
    }
}

fun options(web: Transport, host: EngineHost = MemoryHost(), timeout: Long = 10_000) =
    EngineOptions(transport = web, host = host, callTimeoutMillis = timeout)

// A small source in the Inkstone format that reads a JSON site.
const val GoodSource = """
const requests = App.createRequestManager({ rateLimit: { requestsPerSecond: 50 } });
const base = 'https://example.org';
async function get(path) {
  const r = await requests.schedule(App.createRequest({ url: base + path, method: 'GET' }));
  if (r.status >= 400) throw new Error('HTTP ' + r.status);
  return JSON.parse(r.data);
}
class Source {
  getSourceFeeds() { return [{ id: 'latest', name: 'Latest' }]; }
  async getSearchResults(request, metadata) {
    const page = (metadata && metadata.page) || 1;
    const list = await get('/list?page=' + page + '&q=' + encodeURIComponent(request.title || ''));
    return { results: list.map(t => ({ mangaId: t.id, title: t.name, image: base + '/c/' + t.id + '.jpg' })), metadata: page < 2 ? { page: page + 1 } : undefined };
  }
  async getMangaDetails(mangaId) {
    return { mangaInfo: { title: 'Title ' + mangaId, image: base + '/c/' + mangaId + '.jpg', desc: 'About it', status: 'ONGOING', tags: ['Action'] } };
  }
  async getChapters(mangaId) {
    return [2, 1].map(n => ({ id: mangaId + '-' + n, name: 'Chapter ' + n, number: n, time: 1700000000000 + n * 1000 }));
  }
  async getChapterDetails(mangaId, chapterId) {
    return { id: chapterId, mangaId, pages: [base + '/p/' + chapterId + '/1.jpg'] };
  }
}
module.exports = { Source };
"""

// The first bytes of a GIF, enough to count as a picture.
const val Picture = "GIF89a"

val GoodWeb: Map<String, Pair<Int, String>> = buildMap {
    for (id in listOf("a1", "b2", "c3")) put("https://example.org/c/$id.jpg", 200 to Picture)
    for (id in listOf("a1", "b2", "c3")) for (n in 1..2) put("https://example.org/p/$id-$n/1.jpg", 200 to Picture)
    for (page in 1..2) {
        for (q in listOf("", "Alpha", "Bravo", "zzqxkvjwpl")) {
            val body = if (q == "zzqxkvjwpl") "[]" else if (page == 1) """[{"id":"a1","name":"Alpha Story"},{"id":"b2","name":"Bravo Story"}]""" else """[{"id":"c3","name":"Charlie Story"}]"""
            put("https://example.org/list?page=$page&q=$q", 200 to body)
        }
    }
}
