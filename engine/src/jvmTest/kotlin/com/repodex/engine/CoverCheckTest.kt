package com.repodex.engine

import com.repodex.engine.check.CheckDepth
import com.repodex.engine.check.CheckStep
import com.repodex.engine.check.Outcome
import com.repodex.engine.check.PictureHeaders
import com.repodex.engine.check.SourceCheck
import com.repodex.engine.check.SourceReport
import com.repodex.engine.net.HttpRequest
import com.repodex.engine.net.RawResponse
import com.repodex.engine.net.Transport
import com.repodex.engine.repo.SettingField
import com.repodex.engine.repo.SettingOption
import com.repodex.engine.repo.SourceEntry
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoverCheckTest {
    // The site answers as usual and every address under /c/, or another folder, answers what the test says.
    private class PictureWeb(private val folder: String = "/c/", private val picture: suspend (HttpRequest) -> RawResponse) : Transport {
        private val site = FakeWeb(GoodWeb)
        val asked = mutableListOf<HttpRequest>()

        override suspend fun send(request: HttpRequest): RawResponse {
            if (folder !in request.url) return site.send(request)
            synchronized(asked) { asked += request }
            return picture(request)
        }
    }

    private fun answer(status: Int, body: String, vararg headers: Pair<String, String>) = RawResponse(status, mapOf(*headers), body.encodeToByteArray())
    private val good = answer(200, Picture, "content-type" to "image/gif")
    private val entry = SourceEntry(id = "test", name = "Test", version = "1.0.0", website = "https://example.org/home", hosts = listOf("example.org"))

    private suspend fun check(web: Transport, code: String = GoodSource, entry: SourceEntry = this.entry, depth: CheckDepth = CheckDepth.Quick): SourceReport =
        SourceCheck(entry, code, options(web), depth).run()

    private fun SourceReport.step(name: String): CheckStep = steps.first { it.name == name }

    @Test
    fun `covers that load pass`(): Unit = runBlocking {
        val step = check(PictureWeb { good }).step("covers")
        assertEquals(Outcome.Pass, step.outcome, step.detail)
        assertEquals("2 of 2 load", step.detail)
    }

    @Test
    fun `covers that answer 404 fail the source`(): Unit = runBlocking {
        val report = check(PictureWeb { answer(404, "gone") })
        assertEquals(Outcome.Fail, report.step("covers").outcome)
        assertEquals("covers: none of 2 load: example.org answers 404", report.summary)
        assertTrue("https://example.org/c/a1.jpg" in report.step("covers").issues.first().message)
    }

    @Test
    fun `a web page sent as a picture fails`(): Unit = runBlocking {
        val step = check(PictureWeb { answer(200, "<!doctype html><html><svg></svg></html>", "content-type" to "image/jpeg") }).step("covers")
        assertEquals(Outcome.Fail, step.outcome)
        assertTrue("not a picture" in step.detail, step.detail)
    }

    @Test
    fun `one missing cover is a warning`(): Unit = runBlocking {
        val step = check(PictureWeb { if ("a1" in it.url) answer(404, "gone") else good }).step("covers")
        assertEquals(Outcome.Warn, step.outcome)
        assertTrue(step.detail.startsWith("1 of 2 do not load"), step.detail)
    }

    @Test
    fun `covers that need the site's address say what to return`(): Unit = runBlocking {
        val web = PictureWeb { if (it.headers["Referer"] == "https://example.org/") good else answer(403, "no") }
        val step = check(web).step("covers")
        assertEquals(Outcome.Fail, step.outcome)
        assertTrue("Return referer: 'https://example.org/'" in step.detail, step.detail)
        val fixed = GoodSource.replace("title: t.name,", "title: t.name, referer: base + '/',")
        assertEquals(Outcome.Pass, check(web, fixed).step("covers").outcome)
    }

    @Test
    fun `details that forget the address their cover needs fail`(): Unit = runBlocking {
        val web = PictureWeb { if (it.headers["Referer"] == "https://example.org/") good else answer(403, "no") }
        val report = check(web, GoodSource.replace("title: t.name,", "title: t.name, referer: base + '/',"))
        assertEquals(Outcome.Pass, report.step("covers").outcome)
        assertEquals(Outcome.Fail, report.step("details cover").outcome)
    }

    @Test
    fun `the headers a title returns are sent, and the app's agent only without one`(): Unit = runBlocking {
        val web = PictureWeb { if (it.headers["User-Agent"] == "Plain/1.0") good else answer(200, "<html></html>") }
        assertEquals(Outcome.Fail, check(web).step("covers").outcome)
        assertTrue("iPhone" in web.asked.first().headers.getValue("User-Agent"))
        val fixed = GoodSource.replace("title: t.name,", "title: t.name, headers: { 'User-Agent': 'Plain/1.0' },")
        assertEquals(Outcome.Pass, check(web, fixed).step("covers").outcome)
    }

    @Test
    fun `a bot check in place of the pictures is a warning, not a fault`(): Unit = runBlocking {
        val report = check(PictureWeb { answer(403, "<title>Just a moment...</title>", "cf-mitigated" to "challenge") })
        assertEquals(Outcome.Warn, report.step("covers").outcome)
        assertFalse(report.needsPass)
    }

    @Test
    fun `covers that are only slow are a warning`(): Unit = runBlocking {
        val web = PictureWeb { delay(60_000); good }
        val quick = options(web).let { it.copy(rules = it.rules.copy(timeoutMillis = 1_000)) }
        val step = SourceCheck(entry, GoodSource, quick, CheckDepth.Quick).run().step("covers")
        assertEquals(Outcome.Warn, step.outcome)
        assertTrue("did not finish in 1 s" in step.detail, step.detail)
    }

    @Test
    fun `a redirect to the picture is followed`(): Unit = runBlocking {
        val web = PictureWeb { if ("moved" in it.url) good else answer(302, "", "location" to "/c/moved.gif") }
        assertEquals(Outcome.Pass, check(web).step("covers").outcome)
    }

    @Test
    fun `a host that fails to connect is named`(): Unit = runBlocking {
        val step = check(PictureWeb { throw IllegalStateException("connection refused") }).step("covers")
        assertEquals("none of 2 load: example.org: connection refused", step.detail)
        assertEquals(Outcome.Fail, step.outcome)
        val stalled = check(PictureWeb { throw IllegalStateException("Socket timeout has expired [url=${it.url}, socket_timeout=unknown] ms") }).step("covers")
        assertEquals("none of 2 load: example.org: Socket timeout has expired", stalled.detail)
        assertEquals(Outcome.Warn, stalled.outcome)
    }

    @Test
    fun `the pictures of a cover setting are tried too`(): Unit = runBlocking {
        val code = GoodSource.replace("image: base + '/c/' + t.id + '.jpg'", "image: base + '/c/' + (App.getSourceSetting('coverQuality') || 'normal') + '/' + t.id + '.jpg'")
        val field = SettingField(key = "coverQuality", label = "Cover quality", type = "select", default = JsonPrimitive("normal"), options = listOf("normal", "low").map { SettingOption(it, it) })
        val report = check(PictureWeb { if ("/low/" in it.url) answer(404, "gone") else good }, code, entry.copy(settingsSchema = listOf(field)), CheckDepth.Full)
        assertEquals(Outcome.Pass, report.step("covers").outcome)
        assertEquals(Outcome.Fail, report.step("covers with Cover quality = low").outcome)
    }

    @Test
    fun `covers that are broken anyway are not asked for again`(): Unit = runBlocking {
        val web = PictureWeb { delay(1); answer(404, "gone") }
        val report = check(web, depth = CheckDepth.Full)
        assertEquals(1, report.steps.count { "cover" in it.name }, report.steps.toString())
    }

    @Test
    fun `a Referer in headers wins over referer`() {
        val item = buildJsonObject { put("referer", "https://a.org/"); putJsonObject("headers") { put("referer", "https://b.org/") } }
        assertEquals(mapOf("referer" to "https://b.org/"), PictureHeaders.of(item))
        assertEquals(mapOf("Referer" to "https://a.org/"), PictureHeaders.of(buildJsonObject { put("referer", "https://a.org/") }))
        assertEquals(emptyMap(), PictureHeaders.of(null))
    }

    private val twoPages = GoodSource.replace("pages: [base + '/p/' + chapterId + '/1.jpg']", "pages: [1, 2, 3].map(n => base + '/p/' + chapterId + '/' + n + '.jpg')")

    @Test
    fun `the first and last page of a chapter must load`(): Unit = runBlocking {
        val web = PictureWeb("/p/") { good }
        assertEquals(Outcome.Pass, check(web, twoPages).step("newest pages").outcome)
        assertEquals(listOf("1.jpg", "3.jpg"), web.asked.map { it.url.substringAfterLast('/') }.sorted())
        val gone = check(PictureWeb("/p/") { answer(404, "gone") }, twoPages).step("newest pages")
        assertEquals(Outcome.Fail, gone.outcome)
        assertEquals("none of 2 load: example.org answers 404", gone.detail)
        val one = check(PictureWeb("/p/") { if ("/3" in it.url) answer(404, "gone") else good }, twoPages).step("newest pages")
        assertEquals(Outcome.Warn, one.outcome)
    }

    @Test
    fun `pages are asked for with the referer of the chapter`(): Unit = runBlocking {
        val web = PictureWeb("/p/") { if (it.headers["Referer"] == "https://example.org/") good else answer(403, "no") }
        val without = check(web, twoPages).step("newest pages")
        assertEquals(Outcome.Fail, without.outcome)
        assertTrue("Return referer: 'https://example.org/' next to pages" in without.detail, without.detail)
        val fixed = twoPages.replace("return { id: chapterId,", "return { referer: base + '/', id: chapterId,")
        assertEquals(Outcome.Pass, check(web, fixed).step("newest pages").outcome)
    }

    @Test
    fun `pages behind a bot check are a warning and lazy pages are skipped`(): Unit = runBlocking {
        val behind = check(PictureWeb("/p/") { answer(403, "<title>Just a moment...</title>", "cf-mitigated" to "challenge") }, twoPages)
        assertEquals(Outcome.Warn, behind.step("newest pages").outcome)
        val lazy = GoodSource.replace("base + '/p/' + chapterId + '/1.jpg'", "'https://boundless-lazy-page/1'")
        assertTrue(check(PictureWeb("/p/") { good }, lazy).steps.none { it.name == "newest pages" })
    }
}
