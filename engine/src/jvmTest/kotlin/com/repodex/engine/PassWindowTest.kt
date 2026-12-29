package com.repodex.engine

import com.repodex.engine.browser.BrowserBroker
import com.repodex.engine.browser.BrowserFetchRequest
import com.repodex.engine.browser.ChallengeWaiter
import com.repodex.engine.browser.PassEnd
import com.repodex.engine.browser.RenderPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

// A window that answers each look with the next state, and keeps the last one. A null state never answers.
private class FakeWindow(private vararg val states: String?) : RenderPage {
    var looks = 0

    override suspend fun load(url: String) {}

    override suspend fun loadMarkup(html: String, baseUrl: String) {}

    override suspend fun eval(script: String): String {
        val state = states[looks.coerceAtMost(states.size - 1)]
        looks++
        return Base64.getEncoder().encodeToString((state ?: awaitCancellation()).encodeToByteArray())
    }

    override suspend fun close() {}
}

// A site with an open front page and a check on its lists, which clears once a page is opened on a list.
private class GuardedSite {
    val opened = mutableListOf<String>()
    private var cleared = false

    fun page(): RenderPage = object : RenderPage {
        override val waits: Boolean get() = true

        override suspend fun load(url: String) {
            opened += url
            if ("/manga-list/" in url) cleared = true
        }

        override suspend fun loadMarkup(html: String, baseUrl: String) {}

        override suspend fun eval(script: String): String {
            val answer = when {
                "challenged" in script -> """{"challenged":false,"complete":true,"url":"https://guarded.example/"}"""
                cleared -> """{"done":true,"statusCode":200,"url":"","body":"titles","headers":{}}"""
                else -> """{"done":true,"statusCode":403,"url":"","body":"","headers":{"cf-mitigated":"challenge"}}"""
            }
            return Base64.getEncoder().encodeToString(answer.encodeToByteArray())
        }

        override suspend fun close() {}
    }
}

private const val Check = """{"check":true,"read":true}"""
private const val Moving = """{"check":false,"read":false}"""
private const val Site = """{"check":false,"read":true,"site":true}"""
private const val Plain = """{"check":false,"read":true}"""
private const val OneMoment = """{"check":true,"self":true,"read":true,"title":"One moment, please..."}"""
private const val Asked = """{"check":true,"read":true,"title":"Ingresando a NOVA..."}"""
private const val AskedAgain = """{"check":false,"read":false,"title":"Ingresando a NOVA..."}"""
private const val LetIn = """{"check":false,"read":false,"title":"NOVA"}"""

class PassWindowTest {
    @Test
    fun `the window is done as soon as the site shows after the check`(): Unit = runBlocking {
        val window = FakeWindow(Moving, Check, Check, Moving, Site)
        assertEquals(PassEnd.Passed, withTimeout(5_000) { ChallengeWaiter.personDone(window) { awaitCancellation() } })
        assertEquals(5, window.looks)
    }

    @Test
    fun `a page its scripts hold blank is known by its own title`(): Unit = runBlocking {
        assertEquals(PassEnd.Passed, withTimeout(5_000) { ChallengeWaiter.personDone(FakeWindow(Asked, Moving, LetIn)) { awaitCancellation() } })
    }

    @Test
    fun `a check that is read again slowly is not taken for the site`(): Unit = runBlocking {
        assertNull(withTimeoutOrNull(2_500) { ChallengeWaiter.personDone(FakeWindow(Asked, AskedAgain)) { awaitCancellation() } })
    }

    @Test
    fun `a check that passed by itself before the first look closes the window`(): Unit = runBlocking {
        val passed = """{"check":false,"read":false,"passed":true,"title":"17K"}"""
        assertEquals(PassEnd.Passed, withTimeout(5_000) { ChallengeWaiter.personDone(FakeWindow(Moving, passed)) { awaitCancellation() } })
    }

    @Test
    fun `a check that comes back keeps the window open`(): Unit = runBlocking {
        assertNull(withTimeoutOrNull(1_500) { ChallengeWaiter.personDone(FakeWindow(Check, Moving, Check)) { awaitCancellation() } })
    }

    @Test
    fun `a window that never showed a check is left to the person`(): Unit = runBlocking {
        assertNull(withTimeoutOrNull(1_500) { ChallengeWaiter.personDone(FakeWindow(Plain)) { awaitCancellation() } })
    }

    @Test
    fun `a window that shows the site and no check closes by itself`(): Unit = runBlocking {
        val window = FakeWindow(Moving, Site)
        assertEquals(PassEnd.Passed, withTimeout(5_000) { ChallengeWaiter.personDone(window) { awaitCancellation() } })
        assertEquals(5, window.looks)
    }

    @Test
    fun `a second check after the first keeps the window open`(): Unit = runBlocking {
        val window = FakeWindow(Check, Plain, Moving, OneMoment, OneMoment, Plain, Moving, Site)
        assertEquals(PassEnd.Passed, withTimeout(8_000) { ChallengeWaiter.personDone(window) { awaitCancellation() } })
        assertEquals(8, window.looks)
    }

    @Test
    fun `a check that runs by itself and never lets go ends the wait`(): Unit = runBlocking {
        val window = FakeWindow(OneMoment, Moving, OneMoment)
        assertEquals(PassEnd.Refused, withTimeout(5_000) { ChallengeWaiter.personDone(window, 1.seconds) { awaitCancellation() } })
    }

    @Test
    fun `the page opens on the address that met the check, not on the open front page`(): Unit = runBlocking {
        val site = GuardedSite()
        val broker = BrowserBroker({ site.page() })
        val answer = broker.fetch(BrowserFetchRequest("https://guarded.example/manga-list/latest"))
        assertEquals(200, answer.statusCode)
        assertEquals(listOf("https://guarded.example/", "https://guarded.example/manga-list/latest"), site.opened)
        broker.fetch(BrowserFetchRequest("https://guarded.example/manga-list/hot"))
        assertEquals(2, site.opened.size)
        broker.close()
    }

    @Test
    fun `closing the window by hand ends the wait`(): Unit = runBlocking {
        val closed = CompletableDeferred<Unit>()
        launch { delay(300); closed.complete(Unit) }
        assertEquals(PassEnd.Closed, withTimeout(5_000) { ChallengeWaiter.personDone(FakeWindow(Check)) { closed.await() } })
    }

    @Test
    fun `an answer lost while the page moves on is asked for again`(): Unit = runBlocking {
        assertEquals(PassEnd.Passed, withTimeout(8_000) { ChallengeWaiter.personDone(FakeWindow(Check, null, Site)) { awaitCancellation() } })
    }

    @Test
    fun `a pass is done while hidden pages take every slot`(): Unit = runBlocking {
        val broker = BrowserBroker({ awaitCancellation() }, { }, maxPages = 1)
        val busy = launch { broker.render(com.repodex.engine.browser.RenderRequest("https://busy.example/")) }
        delay(200)
        withTimeout(3_000) { broker.solve("https://passed.example/") }
        busy.cancel()
    }
}
