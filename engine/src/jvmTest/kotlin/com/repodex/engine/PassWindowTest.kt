package com.repodex.engine

import com.repodex.engine.browser.BrowserBroker
import com.repodex.engine.browser.ChallengeWaiter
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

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

private const val Check = """{"check":true,"read":true}"""
private const val Moving = """{"check":false,"read":false}"""
private const val Site = """{"check":false,"read":true}"""
private const val Asked = """{"check":true,"read":true,"title":"Ingresando a NOVA..."}"""
private const val AskedAgain = """{"check":false,"read":false,"title":"Ingresando a NOVA..."}"""
private const val LetIn = """{"check":false,"read":false,"title":"NOVA"}"""

class PassWindowTest {
    @Test
    fun `the window is done as soon as the site shows after the check`(): Unit = runBlocking {
        val window = FakeWindow(Moving, Check, Check, Moving, Site)
        assertTrue(withTimeout(5_000) { ChallengeWaiter.personDone(window) { awaitCancellation() } })
        assertEquals(5, window.looks)
    }

    @Test
    fun `a page its scripts hold blank is known by its own title`(): Unit = runBlocking {
        assertTrue(withTimeout(5_000) { ChallengeWaiter.personDone(FakeWindow(Asked, Moving, LetIn)) { awaitCancellation() } })
    }

    @Test
    fun `a check that is read again slowly is not taken for the site`(): Unit = runBlocking {
        assertNull(withTimeoutOrNull(2_500) { ChallengeWaiter.personDone(FakeWindow(Asked, AskedAgain)) { awaitCancellation() } })
    }

    @Test
    fun `a check that passed by itself before the first look closes the window`(): Unit = runBlocking {
        val passed = """{"check":false,"read":false,"passed":true,"title":"17K"}"""
        assertTrue(withTimeout(5_000) { ChallengeWaiter.personDone(FakeWindow(Moving, passed)) { awaitCancellation() } })
    }

    @Test
    fun `a check that comes back keeps the window open`(): Unit = runBlocking {
        assertNull(withTimeoutOrNull(1_500) { ChallengeWaiter.personDone(FakeWindow(Check, Moving, Check)) { awaitCancellation() } })
    }

    @Test
    fun `a window that never showed a check is left to the person`(): Unit = runBlocking {
        assertNull(withTimeoutOrNull(1_500) { ChallengeWaiter.personDone(FakeWindow(Site)) { awaitCancellation() } })
    }

    @Test
    fun `closing the window by hand ends the wait`(): Unit = runBlocking {
        val closed = CompletableDeferred<Unit>()
        launch { delay(300); closed.complete(Unit) }
        assertFalse(withTimeout(5_000) { ChallengeWaiter.personDone(FakeWindow(Check)) { closed.await() } })
    }

    @Test
    fun `an answer lost while the page moves on is asked for again`(): Unit = runBlocking {
        assertTrue(withTimeout(8_000) { ChallengeWaiter.personDone(FakeWindow(Check, null, Site)) { awaitCancellation() } })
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
