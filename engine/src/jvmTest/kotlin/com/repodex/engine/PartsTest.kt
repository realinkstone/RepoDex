package com.repodex.engine

import com.repodex.engine.browser.ChallengeCheck
import com.repodex.engine.check.BotCheck
import com.repodex.engine.check.CheckDepth
import com.repodex.engine.check.Outcome
import com.repodex.engine.check.SourceCheck
import com.repodex.engine.net.Exchange
import com.repodex.engine.net.ExchangeKind
import com.repodex.engine.net.HostRules
import com.repodex.engine.net.HttpRequest
import com.repodex.engine.net.resolveUrl
import com.repodex.engine.repo.IndexEdit
import com.repodex.engine.repo.SourceEntry
import com.repodex.engine.shape.Severity
import com.repodex.engine.shape.ShapeCheck
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IndexEditTest {
    private val index = "{\n  \"repositoryName\": \"Test\",\n  \"sources\": [\n    {\n      \"id\": \"one\",\n      \"name\": \"One // not a comment\",\n      \"version\": \"1.0.0\"\n    },\n    {\n      \"id\": \"two\",\n      \"name\": \"Two \\\"quoted\\\" ]\",\n      \"version\": \"1.0.0\"\n    }\n  ]\n}\n"

    @Test
    fun `reads an entry and finds its line`() {
        assertEquals("Two \"quoted\" ]", IndexEdit.read(index, "two")!!["name"]!!.jsonPrimitive.content)
        assertEquals(9, IndexEdit.lineOf(index, "two"))
        assertNull(IndexEdit.read(index, "three"))
    }

    @Test
    fun `replace keeps the rest of the file as it was`() {
        val entry = buildJsonObject { put("id", "one"); put("name", "One"); put("version", "1.1.0") }
        val out = IndexEdit.replace(index, "one", entry)!!
        assertEquals("1.1.0", IndexEdit.read(out, "one")!!["version"]!!.jsonPrimitive.content)
        assertTrue(out.endsWith(index.substring(index.indexOf("    {\n      \"id\": \"two\""))))
        Json.parseToJsonElement(out)
    }

    @Test
    fun `append and remove give valid JSON`() {
        val added = IndexEdit.append(index, buildJsonObject { put("id", "three"); put("name", "Three") })!!
        assertEquals("Three", IndexEdit.read(added, "three")!!["name"]!!.jsonPrimitive.content)
        val removed = IndexEdit.remove(added, "two")!!
        assertNull(IndexEdit.read(removed, "two"))
        assertNotNull(IndexEdit.read(removed, "one"))
        assertNotNull(IndexEdit.read(removed, "three"))
        Json.parseToJsonElement(removed)
    }
}

class ShapeCheckTest {
    private fun json(text: String) = Json.parseToJsonElement(text)

    @Test
    fun `good search results pass`() {
        assertEquals(emptyList(), ShapeCheck.searchResults(json("""{"results":[{"mangaId":"a","title":"A","image":"https://x.org/a.jpg"}]}""")))
    }

    @Test
    fun `search results the apps cannot use fail`() {
        val issues = ShapeCheck.searchResults(json("""{"results":[{"mangaId":5,"title":"A","image":"/a.jpg"}],"metadata":2}"""))
        assertTrue(issues.any { it.severity == Severity.Fail && "mangaId" in it.path }, issues.toString())
        assertTrue(issues.any { it.severity == Severity.Fail && "image" in it.path }, issues.toString())
        assertTrue(issues.any { it.path == "metadata" }, issues.toString())
    }

    @Test
    fun `details want desc, not description`() {
        val issues = ShapeCheck.details(json("""{"mangaInfo":{"title":"A","image":"https://x.org/a.jpg","description":"x","status":"ONGOING"}}"""))
        assertTrue(issues.any { it.path == "mangaInfo.description" }, issues.toString())
    }

    @Test
    fun `repeated chapter ids and seconds are caught`() {
        val issues = ShapeCheck.chapters(json("""[{"id":"1","number":2,"time":1700000000},{"id":"1","number":1}]"""))
        assertTrue(issues.any { it.severity == Severity.Fail && "twice" in it.message }, issues.toString())
        assertTrue(issues.any { "seconds" in it.message }, issues.toString())
    }

    @Test
    fun `a prose chapter needs text, a comic chapter needs pages`() {
        assertTrue(ShapeCheck.chapterDetails(json("""{"id":"1","mangaId":"a","pages":[]}"""), prose = false).any { it.severity == Severity.Fail })
        assertTrue(ShapeCheck.chapterDetails(json("""{"id":"1","mangaId":"a","pages":[],"text":"Once"}"""), prose = true).none { it.severity == Severity.Fail })
        assertTrue(ShapeCheck.chapterDetails(json("""{"id":"1","mangaId":"a","pages":["https://x.org/1.jpg"]}"""), prose = false).isEmpty())
    }

    @Test
    fun `feeds must not be a promise`() {
        assertTrue(ShapeCheck.feeds(json("""[{"id":"a","name":"A"}]"""), promised = true).any { it.severity == Severity.Fail })
    }
}

class BotCheckTest {
    private fun exchange(status: Int, body: String, headers: Map<String, String> = emptyMap()) =
        Exchange(1, "s", HttpRequest("https://x.org/"), ExchangeKind.Network, status, headers, body, body.length, 0, 0)

    @Test
    fun `knows the checks the apps know`() {
        assertEquals("Cloudflare", BotCheck.kindOf(exchange(403, "<title>Just a moment...</title>")))
        assertEquals("Cloudflare", BotCheck.kindOf(exchange(503, "", mapOf("cf-mitigated" to "challenge"))))
        assertEquals("Vercel checkpoint", BotCheck.kindOf(exchange(429, "", mapOf("x-vercel-mitigated" to "challenge"))))
        assertEquals("Anubis", BotCheck.kindOf(exchange(200, "<title>Making sure you&#39;re not a bot!</title><link href=/.within.website/x.css>")))
    }

    @Test
    fun `an ordinary page is not a check`() {
        assertNull(BotCheck.kindOf(exchange(200, "<html><body>Chapter 1</body></html>")))
        assertNull(BotCheck.kindOf(exchange(403, "Forbidden")))
    }

    @Test
    fun `the browser goes after the same checks`() {
        assertNotNull(ChallengeCheck.reason(403, emptyMap(), "<title>Just a moment...</title>"))
        assertNotNull(ChallengeCheck.reason(200, emptyMap(), "Browser verification <script src=/challenge-assets/challenge.js>"))
        assertNotNull(ChallengeCheck.reason(403, mapOf("X-Vercel-Mitigated" to "challenge"), ""))
        assertNull(ChallengeCheck.reason(403, mapOf("x-vercel-mitigated" to "deny"), "Forbidden"))
        assertNull(ChallengeCheck.reason(200, emptyMap(), "a page about bots"))
    }
}

class HostRulesTest {
    @Test
    fun `a plain host is that host, a star host is below it`() {
        val rules = HostRules(listOf("example.org", "*.cdn.net"))
        assertTrue(rules.allows("https://example.org/a"))
        assertFalse(rules.allows("https://img.example.org/a"))
        assertTrue(rules.allows("https://x.cdn.net/a"))
        assertFalse(rules.allows("https://cdn.net/a"))
        assertFalse(rules.allows("https://example.org.evil.com/"))
    }

    @Test
    fun `no list allows every host`() {
        assertTrue(HostRules(null).allows("https://anything.example/"))
    }

    @Test
    fun `redirect addresses resolve against the page`() {
        assertEquals("https://a.org/x", resolveUrl("https://a.org/b/c", "/x"))
        assertEquals("https://a.org/b/x", resolveUrl("https://a.org/b/c", "x"))
        assertEquals("https://c.org/y", resolveUrl("https://a.org/b", "//c.org/y"))
    }
}

class SourceCheckTest {
    @Test
    fun `a good source passes a full check`(): Unit = runBlocking {
        val entry = SourceEntry(id = "test", name = "Test", version = "1.0.0", hosts = listOf("example.org"), iconUrl = null)
        val report = SourceCheck(entry, GoodSource, options(FakeWeb(GoodWeb)), CheckDepth.Full).run()
        val bad = report.steps.filter { it.outcome == Outcome.Fail }
        assertTrue(bad.isEmpty(), bad.toString())
        assertTrue(report.steps.any { it.name == "open newest" && it.outcome == Outcome.Pass }, report.steps.toString())
    }

    @Test
    fun `a broken source fails at the step that broke`(): Unit = runBlocking {
        val entry = SourceEntry(id = "test", name = "Test", hosts = listOf("example.org"))
        val code = GoodSource.replace("return { id: chapterId, mangaId, pages: [base + '/p/' + chapterId + '/1.jpg'] };", "return { id: chapterId, mangaId, pages: [] };")
        val report = SourceCheck(entry, code, options(FakeWeb(GoodWeb)), CheckDepth.Quick).run()
        assertEquals(Outcome.Fail, report.outcome)
        assertTrue(report.firstProblem!!.name.startsWith("open"), report.summary)
    }
}

class PassCheckTest {
    private fun report(detail: String, botChecks: List<String> = emptyList()) = com.repodex.engine.check.SourceReport(
        "s", "S", "1", listOf(com.repodex.engine.check.CheckStep("browse", Outcome.Fail, detail)), 0, 0, botChecks = botChecks,
    )

    @Test
    fun `a check the browser saw is passed on its page`() {
        val r = report("anything", listOf("https://kagane.moe/"))
        assertTrue(r.needsPass)
        assertEquals("https://kagane.moe/", r.passAt)
    }

    @Test
    fun `a source that names a check in its error is passed on the address it gives`() {
        val r = report("17K WAF challenge for https://search.17k.com/search.xhtml?c.q=a.")
        assertTrue(r.needsPass)
        assertEquals("https://search.17k.com/search.xhtml?c.q=a", r.passAt)
        assertNull(report("Kagane: Cloudflare's check was not cleared").passAt)
        val older = report("blocked", botChecks = listOf("https://www.saiyanmanga.com/", "https://www.saiyanmanga.com/manga-list/latest-manga"))
        assertEquals("https://www.saiyanmanga.com/manga-list/latest-manga", older.passAt)
    }

    @Test
    fun `an ordinary failure has no pass button`() {
        assertFalse(report("Ninja Scan HTTP 404").needsPass)
        assertFalse(report("1668Manga HTTP 403: the site refused the request").needsPass)
    }
}

class CheckRunnerTest {
    @Test
    fun `a source that blocks its thread still ends at the time limit`(): Unit = runBlocking {
        val busy = GoodSource.replace("getSourceFeeds() {", "getSourceFeeds() { while (true) {}")
        val jobs = listOf(
            com.repodex.engine.check.CheckJob(SourceEntry(id = "busy", name = "Busy"), busy),
            com.repodex.engine.check.CheckJob(SourceEntry(id = "good", name = "Good", hosts = listOf("example.org")), GoodSource),
        )
        val settings = com.repodex.engine.check.RunSettings(parallel = 2, retryFailed = false, sourceTimeoutMillis = 1_500)
        val started = System.currentTimeMillis()
        val reports = com.repodex.engine.check.CheckRunner({ options(FakeWeb(GoodWeb), timeout = 30_000) }, settings).run(jobs)
        assertTrue(System.currentTimeMillis() - started < 10_000, "the run waited on the busy source")
        assertEquals(2, reports.size)
        assertEquals("time", reports.first { it.sourceId == "busy" }.steps.single().name, reports.first { it.sourceId == "busy" }.steps.toString())
        assertTrue(reports.first { it.sourceId == "good" }.outcome != Outcome.Fail)
    }

    @Test
    fun `the page that verifies the browser is not taken for the site`() {
        val page = "<html><head><title>One moment, please...</title></head><body>Please wait while your request is being verified...</body></html>"
        assertEquals("status 200, a page that verifies the browser", com.repodex.engine.browser.ChallengeCheck.reason(200, emptyMap(), page))
        assertNull(com.repodex.engine.browser.ChallengeCheck.reason(200, emptyMap(), "<title>One Moment, Please</title><p>Chapter 1</p>"))
    }
}
