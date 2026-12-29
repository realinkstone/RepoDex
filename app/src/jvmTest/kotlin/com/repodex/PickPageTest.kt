package com.repodex

import com.repodex.core.blocks.BrowserPick
import com.repodex.core.blocks.LateParts
import com.repodex.core.blocks.PickEvent
import com.repodex.core.blocks.PickScript
import com.repodex.core.blocks.PickUpdate
import kotlinx.coroutines.runBlocking
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

// The page RepoDex serves for picking, as the pane and a browser tab get it.
class PickPageTest {
    private val site = "<html><head><title>Site</title></head><body><h1>Name</h1><script>stolen()</script><img data-src='/c.jpg'></body></html>"

    private fun open(use: (BrowserPick) -> Unit) = runBlocking {
        val pick = BrowserPick()
        pick.open("https://site.test/list", site)
        try {
            use(pick)
        } finally {
            pick.close()
        }
        assertFalse(pick.open)
    }

    private fun get(address: String): String =
        HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI(address)).build(), HttpResponse.BodyHandlers.ofString()).body()

    @Test
    fun onlyTheBrowserPageCarriesTheQuestionBar() = open { pick ->
        assertContains(get(pick.address), "BAR = false")
        assertContains(get(pick.browserAddress), "BAR = true")
    }

    @Test
    fun theScriptsOfTheSiteAreGone() = open { pick ->
        val page = get(pick.address)
        assertFalse("stolen()" in page)
        assertContains(page, "https%3A%2F%2Fsite.test%2Fc.jpg")
    }

    @Test
    fun aPageOpenedLaterHasTheThemeOfTheApp() = open { pick ->
        runBlocking { pick.update(PickUpdate.theme(false)) }
        assertContains(get(pick.address), "C = false ? ink : paper")
        runBlocking { pick.update(PickUpdate.theme(true)) }
        assertContains(get(pick.address), "C = true ? ink : paper")
    }

    @Test
    fun aClickComesBackAsAnEvent() = open { pick ->
        val post = HttpRequest.newBuilder(URI(pick.address.replace("/page", "/event"))).POST(HttpRequest.BodyPublishers.ofString("""{"tag":"h1","text":"Name","menu":true}""")).build()
        HttpClient.newHttpClient().send(post, HttpResponse.BodyHandlers.ofString())
        val event = assertIs<PickEvent.Clicked>(runBlocking { pick.poll() }.single())
        assertEquals("h1", event.print.tag)
        assertTrue(event.menu)
    }

    // A late part takes the place of its grey box, and one inside another follows.
    @Test
    fun latePartsStandWhereTheyBelong() {
        val doc = org.jsoup.Jsoup.parse(
            """<main><!--$?--><template id="B:0"></template><p>grey</p><!--$--><i>grey too</i><!--/$--><!--/$--><p>after</p></main>
            <div hidden id="S:1"><h2>Inner</h2></div><script>${'$'}RC("B:1","S:1")</script>
            <div hidden id="S:0"><h1>Title</h1><!--$?--><template id="B:1"></template><p>grey</p><!--/$--></div><script>${'$'}RC=function(a,b){};${'$'}RC("B:0","S:0")</script>""",
        )
        LateParts.settle(doc)
        assertEquals("Title Inner after", doc.selectFirst("main")!!.text())
        assertEquals(0, doc.select("template, [hidden]").size)
    }

    // The words of a question go in last, so they can hold any of the marks the script is filled in at.
    @Test
    fun aQuestionCannotBreakTheScript() {
        val script = PickScript.make(null, 3, 4, ask = "Click SERVER or \"VERSION\"")
        assertContains(script, """ASK = "Click SERVER or \"VERSION\""""")
        assertContains(script, "V = 3, S = 4")
    }
}
