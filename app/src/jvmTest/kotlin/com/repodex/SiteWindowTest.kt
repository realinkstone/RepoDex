package com.repodex

import com.repodex.core.Browser
import com.repodex.core.PrefsStore
import com.repodex.core.blocks.BlockSource
import com.repodex.core.blocks.Feed
import com.repodex.core.blocks.Fetch
import com.repodex.core.blocks.FieldRead
import com.repodex.core.blocks.Fix
import com.repodex.core.blocks.MakeList
import com.repodex.core.blocks.MakeObject
import com.repodex.core.blocks.Method
import com.repodex.ui.AppState
import com.repodex.ui.blocks.BlocksState
import com.repodex.ui.blocks.PickMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

// Goes through a real site in the site window: around it as usual, to a title, and then picks there.
// It needs the site and shows a window, so it only runs with REPODEX_SITE set:
// a repository, the id of a source, the site, the css of a link to a title, of the tab that opens its description, and of the description, one on each line.
class SiteWindowTest {
    private val set = System.getenv("REPODEX_SITE")?.lines()?.takeIf { it.size == 6 }

    private fun eval(code: String): String = runBlocking {
        (Browser.helper!!.ask("eval", mapOf("page" to JsonPrimitive(1), "script" to JsonPrimitive("String($code)")))["value"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    }

    private fun until(what: String, seconds: Int = 15, ready: () -> Boolean) {
        val end = System.nanoTime() + seconds * 1_000_000_000L
        while (!ready()) {
            if (System.nanoTime() > end) fail("$what did not happen. " + runCatching { eval("[location.href, document.readyState, window.__tsTold, $BAR, $SAY].join(' | ')").replace('\n', ' ') }.getOrNull())
            Thread.sleep(150)
        }
    }

    private fun press(name: String) = eval("Array.from(document.querySelectorAll('#__ts_bar button')).filter(function(b){ return b.textContent === '$name'; })[0].click()")

    private fun hover(css: String) = eval("document.querySelector(${JsonPrimitive(css)}).dispatchEvent(new MouseEvent('mouseover', { bubbles: true }))")

    @Test
    fun browsesFirstAndPicksThen() {
        val (repo, id, base, link, tab) = set ?: return
        val about = set[5]
        System.getenv("REPODEX_SITE_HOME")?.let { System.setProperty("user.home", it) }
        PrefsStore.readOnly = true
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val app = AppState(scope)
        app.open(File(repo))
        val state = BlocksState(app.opened.value!!.sources.first { it.entry.id == id }, app)
        val path = listOf(Fix("path"))
        state.start(
            BlockSource(
                base = base,
                feeds = listOf(Feed("recent", "Latest")),
                search = listOf(Fetch(url = "{base}/"), MakeList(css = link, fields = listOf(FieldRead("mangaId", "", "link", fixes = path), FieldRead("title", "")))),
                details = listOf(Fetch(url = "{id}"), MakeObject(fields = listOf(FieldRead("title", "h1")))),
            ),
        )
        until("the search") { state.outcomes[Method.Search] != null && state.running == null }
        val first = state.sample(Method.Details).id
        assertTrue(first.isNotBlank(), "search gave ${state.outcomes[Method.Search]?.let { "${it.error} ${it.steps[0]?.page?.size} ${it.steps[1]?.count} ${it.result.toString().take(300)}" }}")
        println("first title: $first")
        state.openLive(PickMode.Site)
        until("the site window") { state.liveMode == PickMode.Site }
        until("the bar") { "Look around" in eval(BAR) }

        // While looking around nothing is outlined, and a link of the site opens.
        val other = "document.querySelectorAll(${JsonPrimitive(link)})"
        hover(link)
        assertEquals("none", eval("document.getElementById('__ts_box').style.display"))
        val target = eval("(function(){ var l = Array.from($other).filter(function(a){ return a.href.indexOf(${JsonPrimitive(first.substringBefore('?'))}) < 0; }); l[3].scrollIntoView({ block: 'center' }); l[3].click(); return l[3].href; })()")
        until("the title") { eval("location.pathname").let { it.length > 1 && it in target } }
        println("went to: ${eval("location.href")}")
        println("bar: ${eval(BAR)}")

        // The step moves on to the details, whose sample is another title: the window goes there.
        state.method = Method.Details
        state.schedule(0)
        until("the page of the step") { eval("location.href").contains(first.substringBefore('?')) && "Open any title" in eval(BAR) }
        println("followed to: ${eval("location.href")}")

        // The person opens another title, which loads a new page, and picks its description there.
        eval("location.href = ${JsonPrimitive(target)}")
        until("the bar on the next page") { eval("location.href").startsWith(target.substringBefore('?')) && "Open any title" in eval(BAR) }
        // The site hides the description under a tab, which opens as usual. It is not asked what is painted, as the window can lie behind others.
        val open = { eval("(document.querySelector(${JsonPrimitive(tab)}) || { getAttribute: function () { return 'none' } }).getAttribute('aria-selected')") }
        until("the tab") { open() != "none" }
        until("the open tab") {
            if (open() != "true") eval("['mousedown', 'mouseup', 'click'].forEach(function (n) { document.querySelector(${JsonPrimitive(tab)}).dispatchEvent(new MouseEvent(n, { bubbles: true, cancelable: true, button: 0 })); })")
            Thread.sleep(300)
            open() == "true"
        }
        println("with the tab open: ${eval("location.href")}")
        press("Pick")
        until("the question") { "Click" in eval(BAR) }
        until("the question about the description") {
            val asked = eval(BAR)
            if ("description" !in asked) press("Skip").also { until("the next question") { eval(BAR) != asked } }
            "description" in eval(BAR)
        }
        println("bar: ${eval(BAR)}")
        hover(about)
        assertEquals("block", eval("document.getElementById('__ts_box').style.display"))
        val before = eval("location.href")
        eval("document.querySelector(${JsonPrimitive(about)}).click()")
        until("the answer") { state.said != null || eval("(document.getElementById('__ts_say') || {}).style.color") == "rgb(184, 39, 44)" }
        println("sample now: ${state.sample(Method.Details).id}, chapters: ${state.sample(Method.Chapters).id}")
        println("said: ${state.said}, on the page: ${eval(SAY)}")
        assertEquals(before, eval("location.href"))
        assertContains(target, state.sample(Method.Details).id)
        assertEquals(true, state.said?.second)
        until("the description in what the source gives") { "\"desc\"" in state.outcomes[Method.Details]?.result.toString() }
        println("details: ${state.outcomes[Method.Details]?.result.toString().take(400)}")

        // Pick stays on until the person turns it off.
        assertEquals("false", eval("document.querySelector('#__ts_bar button').getAttribute('aria-pressed')"))
        press("Browse")
        hover("h1")
        assertEquals("none", eval("document.getElementById('__ts_box').style.display"))
        println("frames with a bar: ${eval("Array.from(document.querySelectorAll('iframe')).filter(function(f){ try { return !!f.contentDocument.getElementById('__ts_bar') } catch (e) { return false } }).length")}")
        state.closeLive()
        Thread.sleep(600)
        scope.cancel()
    }

    private companion object {
        const val BAR = "(document.getElementById('__ts_bar') || {}).innerText"
        const val SAY = "(document.getElementById('__ts_say') || {}).textContent"
    }
}
