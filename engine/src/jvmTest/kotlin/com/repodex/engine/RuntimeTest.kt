package com.repodex.engine

import com.repodex.engine.browser.BrowserFetchRequest
import com.repodex.engine.browser.BrowserFetchResult
import com.repodex.engine.browser.ChallengeStillShowing
import com.repodex.engine.browser.PageBrowser
import com.repodex.engine.browser.RenderRequest
import com.repodex.engine.browser.RenderResult
import com.repodex.engine.net.Exchange
import com.repodex.engine.net.ExchangeKind
import com.repodex.engine.runtime.CallResult
import com.repodex.engine.runtime.EngineOptions
import com.repodex.engine.runtime.LogLevel
import com.repodex.engine.runtime.SourceLoadException
import com.repodex.engine.runtime.SourceRuntime
import com.repodex.engine.runtime.SyntaxCheck
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RuntimeTest {
    private suspend fun load(code: String, web: FakeWeb = FakeWeb(GoodWeb), host: MemoryHost = MemoryHost(), hosts: List<String>? = null, timeout: Long = 10_000) =
        SourceRuntime.load("test", code, hosts, options(web, host, timeout))

    private fun js(body: String) = "class Source { $body }\nmodule.exports = { Source };"

    @Test
    fun `lists the methods of the Source class`(): Unit = runBlocking {
        load(GoodSource).use { js ->
            assertTrue("getSearchResults" in js.methods)
            assertTrue("getSourceFeeds" in js.methods)
            assertFalse("constructor" in js.methods)
        }
    }

    @Test
    fun `calls a method that goes over the network`(): Unit = runBlocking {
        val web = FakeWeb(GoodWeb)
        load(GoodSource, web).use { js ->
            val result = js.call("getSearchResults", listOf(buildJsonObject { put("title", "") }, JsonNull))
            assertIs<CallResult.Value>(result)
            val results = result.value.jsonObject["results"]!!.jsonArray
            assertEquals(2, results.size)
            assertEquals("a1", results[0].jsonObject["mangaId"]!!.jsonPrimitive.content)
            assertTrue(result.promised)
            assertEquals("https://example.org/list?page=1&q=", web.sent.single().url)
            // Every request carries the iPhone web view agent unless the source sets its own.
            assertTrue(web.sent.single().headers["User-Agent"]!!.contains("iPhone"))
        }
    }

    @Test
    fun `a sync method is not a promise`(): Unit = runBlocking {
        load(GoodSource).use { js ->
            val result = js.call("getSourceFeeds")
            assertIs<CallResult.Value>(result)
            assertFalse(result.promised)
        }
    }

    @Test
    fun `a missing method and a thrown error are told apart`(): Unit = runBlocking {
        load(js("async getMangaDetails() { throw new Error('gone') }")).use { js ->
            assertIs<CallResult.Missing>(js.call("getVideos"))
            val failed = js.call("getMangaDetails", listOf(JsonPrimitive("x")))
            assertIs<CallResult.Failure>(failed)
            assertEquals("gone", failed.message)
            assertNotNull(failed.stack)
        }
    }

    @Test
    fun `a host outside the hosts list is refused, as in the apps`(): Unit = runBlocking {
        val web = FakeWeb(mapOf("https://cdn.example.org/x" to (200 to "ok"), "https://example.org/x" to (200 to "ok")))
        val kinds = mutableListOf<ExchangeKind>()
        val opts = options(web).copy(listener = { e: Exchange -> kinds += e.kind })
        val code = js("async go(u) { const r = await App.createRequestManager({}).schedule({ url: u }); return r.data }")
        SourceRuntime.load("test", code, listOf("example.org", "*.cdn.net"), opts).use { js ->
            assertEquals(JsonPrimitive("ok"), (js.call("go", listOf(JsonPrimitive("https://example.org/x"))) as CallResult.Value).value)
            // A plain host is that host only. A subdomain needs a star entry, as in the Inkstone apps.
            val sub = js.call("go", listOf(JsonPrimitive("https://cdn.example.org/x")))
            assertIs<CallResult.Failure>(sub)
            assertTrue("cdn.example.org" in sub.message, sub.message)
            assertEquals(listOf("https://example.org/x"), web.sent.map { it.url })
            assertTrue(ExchangeKind.Blocked in kinds)
        }
    }

    @Test
    fun `a GET is kept for a short while`(): Unit = runBlocking {
        val web = FakeWeb(GoodWeb)
        load(GoodSource, web).use { js ->
            repeat(2) { js.call("getSearchResults", listOf(buildJsonObject { put("title", "") }, JsonNull)) }
            assertEquals(1, web.sent.size)
        }
    }

    @Test
    fun `timers, atob, console, settings and saved state work like the apps`(): Unit = runBlocking {
        val host = MemoryHost().apply { settings["lang"] = "en" }
        val code = js(
            """
            async go() {
              const state = App.createSourceStateManager();
              await state.store('k', { a: 1 });
              const back = await state.retrieve('k');
              const late = await new Promise(r => setTimeout(() => r('late'), 50));
              console.warn('careful', { n: 1 });
              return { back, late, b64: atob('aGk='), lang: App.getSourceSetting('lang'), none: App.getSourceSetting('nope') === undefined, enc: App.base64Encode('hi'), dec: App.base64Decode('aGk=') };
            }
            """,
        )
        load(code, host = host).use { js ->
            val v = (js.call("go") as CallResult.Value).value.jsonObject
            assertEquals("1", v["back"]!!.jsonObject["a"]!!.jsonPrimitive.content)
            assertEquals("late", v["late"]!!.jsonPrimitive.content)
            assertEquals("hi", v["b64"]!!.jsonPrimitive.content)
            assertEquals("en", v["lang"]!!.jsonPrimitive.content)
            assertEquals("true", v["none"]!!.jsonPrimitive.content)
            assertEquals("aGk=", v["enc"]!!.jsonPrimitive.content)
            assertEquals("hi", v["dec"]!!.jsonPrimitive.content)
            assertEquals("""{"a":1}""", host.stored["k"])
            val line = host.lines.single()
            assertEquals(LogLevel.Warn, line.level)
            assertEquals("""careful {"n":1}""", line.text)
        }
    }

    @Test
    fun `cheerio and CryptoJS are there`(): Unit = runBlocking {
        load(js("go() { const ${'$'} = cheerio.load('<p class=a>x</p><p class=a>y</p>'); return [${'$'}('p.a').length, CryptoJS.MD5('a').toString()] }")).use { js ->
            val v = (js.call("go") as CallResult.Value).value.jsonArray
            assertEquals("2", v[0].jsonPrimitive.content)
            assertEquals("0cc175b9c0f1b6a831c399e269772661", v[1].jsonPrimitive.content)
        }
    }

    @Test
    fun `a call that runs too long is stopped`(): Unit = runBlocking {
        load(js("async go() { await new Promise(r => setTimeout(r, 60000)); return 1 }"), timeout = 500).use { js ->
            val result = js.call("go")
            assertIs<CallResult.Failure>(result)
            assertTrue(result.timedOut)
        }
    }

    @Test
    fun `the console runs lines, keeps names and waits for promises`(): Unit = runBlocking {
        load(GoodSource).use { js ->
            assertTrue(js.evaluate("const x = 1").ok)
            assertEquals("3", js.evaluate("x + 2").text)
            assertEquals("5", js.evaluate("await Promise.resolve(5)").text)
            val bad = js.evaluate("nope()")
            assertFalse(bad.ok)
            assertTrue("nope" in bad.text)
        }
    }

    @Test
    fun `executeInWebView without a browser says so`(): Unit = runBlocking {
        load(js("go() { return App.executeInWebView({ url: 'https://example.org/', script: '1' }) }")).use { js ->
            val v = (js.call("go") as CallResult.Value).value.jsonObject
            assertNotNull(v["error"])
        }
    }

    @Test
    fun `a bot check that stays answers in the words of the apps`(): Unit = runBlocking {
        val stuck = object : PageBrowser {
            override suspend fun render(request: RenderRequest): RenderResult = throw ChallengeStillShowing(request.url)
            override suspend fun fetch(request: BrowserFetchRequest): BrowserFetchResult = throw ChallengeStillShowing(request.url)
        }
        val opts: EngineOptions = options(FakeWeb(GoodWeb)).copy(browser = stuck)
        SourceRuntime.load("test", js("go() { return App.executeInWebView({ url: 'https://example.org/', script: '1' }) }"), null, opts).use { js ->
            val v = (js.call("go") as CallResult.Value).value.jsonObject
            assertEquals(SourceRuntime.NotCleared, v["error"]!!.jsonPrimitive.content)
        }
    }

    @Test
    fun `a file that does not load says why`(): Unit = runBlocking {
        assertFailsWith<SourceLoadException> { load("class Source {\n  go() { return 1\n}\nmodule.exports = { Source };") }
        val noClass = assertFailsWith<SourceLoadException> { load("var a = 1;") }
        assertTrue("Source" in noClass.message!!)
        val throws = assertFailsWith<SourceLoadException> { load(js("constructor() { throw new Error('boom') }")) }
        assertTrue("boom" in throws.message!!)
    }

    @Test
    fun `the syntax check finds the line`(): Unit = runBlocking {
        assertNull(SyntaxCheck.javascript(GoodSource))
        val problem = SyntaxCheck.javascript("const a = 1;\nconst b = ;\n")
        assertNotNull(problem)
        assertEquals(2, problem.line)
    }

    @Test
    fun `values come back as JSON`(): Unit = runBlocking {
        load(js("go() { return { list: [1, 'a'], none: null } }")).use { js ->
            val v = (js.call("go") as CallResult.Value).value.jsonObject
            assertIs<JsonArray>(v["list"])
        }
    }
}
