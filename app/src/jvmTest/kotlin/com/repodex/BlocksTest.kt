package com.repodex

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import com.repodex.core.PrefsStore
import com.repodex.core.blocks.Method
import com.repodex.core.blocks.NewFromSite
import com.repodex.ui.AppState
import com.repodex.ui.RepoDexTheme
import com.repodex.ui.Screen
import com.repodex.ui.Shell
import com.repodex.ui.blocks.BlocksState
import com.repodex.ui.blocks.FxPage
import com.repodex.ui.blocks.LocalPageFrame
import com.repodex.ui.blocks.PanelTab
import com.repodex.ui.blocks.PickMode
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.web.WebView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import java.awt.Window
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.swing.JFrame
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Makes a source from a real site with blocks and clicks parts of its page, drawn off screen in both themes.
// It needs the site, so it only runs with REPODEX_SHOTS (a folder for the pictures), REPODEX_SHOTS_REPO and REPODEX_SHOTS_SITE (an id and an address) set.
class BlocksTest {
    private val folder = System.getenv("REPODEX_SHOTS")?.let(::File)
    private val repo = System.getenv("REPODEX_SHOTS_REPO")?.let(::File)?.takeIf { it.isDirectory }
    private val site = System.getenv("REPODEX_SHOTS_SITE")?.split(' ')?.takeIf { it.size == 2 }

    private var now = 0L

    private fun <T> onPage(use: (WebView) -> T): T {
        val answer = CompletableFuture<T>()
        Platform.runLater { runCatching { use(FxPage.shared.panel!!.scene.root as WebView) }.fold(answer::complete, answer::completeExceptionally) }
        return answer.get(20, TimeUnit.SECONDS)
    }

    private var frame: JFrame? = null

    // A web view only paints in a window, so it gets one that lies off the screen and never takes the keyboard.
    private fun painted(panel: JFXPanel, wide: Int, tall: Int): ImageBitmap {
        val picture = BufferedImage(wide, tall, BufferedImage.TYPE_INT_ARGB)
        SwingUtilities.invokeAndWait {
            val window = frame ?: JFrame().apply {
                isUndecorated = true
                focusableWindowState = false
                type = Window.Type.UTILITY
                contentPane.add(panel)
                setBounds(-6000, -6000, wide, tall)
                isVisible = true
                frame = this
            }
            if (window.width != wide || window.height != tall) window.setSize(wide, tall)
            panel.paint(picture.graphics)
        }
        return picture.toComposeImageBitmap()
    }

    private fun script(code: String): String = onPage { it.engine.executeScript(code).toString() }

    private fun ImageComposeScene.run(millis: Int): org.jetbrains.skia.Image {
        var picture = render(now)
        repeat(millis / 16) {
            Thread.sleep(8)
            now += 16_000_000
            picture = render(now)
        }
        return picture
    }

    private fun ImageComposeScene.until(what: String, seconds: Int = 40, ready: () -> Boolean) {
        val end = System.nanoTime() + seconds * 1_000_000_000L
        while (!ready()) {
            assertTrue(System.nanoTime() < end, "$what did not happen")
            run(100)
        }
    }

    private fun keep(picture: org.jetbrains.skia.Image, name: String) = File(folder!!, "$name.png").apply { parentFile.mkdirs() }.writeBytes(picture.encodeToData()!!.bytes)

    @Test
    fun picksOnARealPage() {
        if (folder == null || repo == null || site == null) return
        // The site window keeps its cookies in the home folder, so it gets one of its own.
        val home = System.getenv("REPODEX_SHOTS_WINDOW")
        if (home != null) {
            System.setProperty("user.home", home)
            System.getenv("REPODEX_SHOTS_HELPER")?.let { System.setProperty("repodex.webhelper", it) }
        }
        PrefsStore.readOnly = true
        PrefsStore.update { it.copy(theme = "dark", uiScale = 100, textScale = 100, smallSidebar = false) }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val app = AppState(scope)
        app.open(repo)
        val scene = ImageComposeScene(1320, 860, Density(1f)) {
            CompositionLocalProvider(LocalPageFrame provides { panel, modifier ->
                BoxWithConstraints(modifier) {
                    val wide = constraints.maxWidth
                    val tall = constraints.maxHeight
                    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
                    LaunchedEffect(wide, tall) {
                        while (true) {
                            picture = painted(panel, wide, tall)
                            delay(400)
                        }
                    }
                    picture?.let { Image(it, null) }
                }
            }) { RepoDexTheme { Shell(app) } }
        }
        app.select(app.opened.value!!.sources.first { it.entry.id == site[0] })
        app.screen = Screen.Blocks
        keep(scene.run(700), "1-choose")
        val state: BlocksState = app.blocksFor(app.session.value!!.source)
        state.start(runBlocking { NewFromSite.blocks(site[1], null).first })
        scene.until("the first run") { state.outcomes[Method.Search] != null && state.running == null }
        keep(scene.run(200), "2-waiting")
        scene.until("the page") { FxPage.shared.ready || FxPage.shared.failed != null }
        assertNull(FxPage.shared.failed)
        Thread.sleep(2500)
        keep(scene.run(900), "3-page")
        println("page: " + script("JSON.stringify({tall: document.body.scrollHeight, words: document.body.innerText.length, pictures: document.images.length, loaded: Array.from(document.images).filter(function(i){return i.naturalWidth}).length, sheets: document.styleSheets.length, back: getComputedStyle(document.body).backgroundColor, wide: innerWidth})"))

        // A right click opens the choices on the page.
        val part = "Array.from(document.querySelectorAll('main a')).filter(function(a){var r=a.getBoundingClientRect(); return a.innerText.trim().length>8 && r.top+scrollY>420 && r.left>0 && r.right<innerWidth && r.height>8})[0]"
        script("var t=$part; t.scrollIntoView({block:'center'}); var r=t.getBoundingClientRect(); t.dispatchEvent(new MouseEvent('mouseover',{bubbles:true})); t.dispatchEvent(new MouseEvent('contextmenu',{bubbles:true,cancelable:true,clientX:r.left+20,clientY:r.top+10})); 'ok'")
        scene.until("the pop-up", 10) { script("!!document.getElementById('__ts_menu')") == "true" }
        keep(scene.run(900), "4-menu")
        assertNotNull(state.picked)

        // The other theme reaches the open page.
        PrefsStore.update { it.copy(theme = "light") }
        scene.run(2600)
        script("var t=$part; var r=t.getBoundingClientRect(); t.dispatchEvent(new MouseEvent('contextmenu',{bubbles:true,cancelable:true,clientX:r.left+20,clientY:r.top+10})); 'ok'")
        scene.until("the pop-up in the other theme", 10) { script("!!document.getElementById('__ts_menu')") == "true" }
        assertEquals("rgb(255, 252, 244)", script("getComputedStyle(document.getElementById('__ts_menu')).backgroundColor"))
        keep(scene.run(900), "5-light")

        state.tab = PanelTab.Suggest
        keep(scene.run(500), "6-suggestions")
        state.tab = PanelTab.Parts
        keep(scene.run(500), "7-parts")
        state.method = Method.Details
        state.schedule(0)
        state.tab = PanelTab.Page
        scene.until("the details") { state.outcomes[Method.Details] != null && state.running == null }
        Thread.sleep(3000)
        keep(scene.run(1200), "8-details")

        if (System.getenv("REPODEX_SHOTS_WINDOW") != null) {
            state.openLive(PickMode.Site)
            keep(scene.run(300), "9-opening")
            scene.until("the site window") { state.liveMode == PickMode.Site }
            keep(scene.run(3000), "10-site")
            // A click on the real site comes back here, and its answer shows on the site.
            state.picked = null
            val ask = { code: String -> runBlocking { com.repodex.core.Browser.helper!!.ask("eval", mapOf("page" to JsonPrimitive(1), "script" to JsonPrimitive(code)))["value"].toString() } }
            println("site: " + ask("JSON.stringify({title: document.title, bar: (document.getElementById('__ts_bar') || {}).innerText, links: document.links.length})"))
            val press = { name: String -> ask("Array.from(document.querySelectorAll('#__ts_bar button')).filter(function(b){ return b.textContent === '$name'; })[0].click()") }
            val pick = { css: String -> ask("(function(){ var t=Array.from(document.querySelectorAll('$css')).filter(function(a){return a.innerText.trim().length>8 && a.offsetHeight})[0]; t.scrollIntoView({block:'center'}); var r=t.getBoundingClientRect(); t.dispatchEvent(new MouseEvent('contextmenu',{bubbles:true,cancelable:true,clientX:r.left+20,clientY:r.top+10})); return t.innerText; })()") }
            // Search has no selector yet, so its first title is the front page. That is not taken for one.
            press("Pick")
            pick("main a")
            scene.until("the notice on the front page", 15) { "not the page of a title" in ask("(document.getElementById('__ts_say') || {}).textContent") }
            assertNull(state.picked)
            // The site works as usual under Browse, so a title can be opened there and picked on.
            press("Browse")
            val title = ask("(function(){ var a=Array.from(document.links).filter(function(l){return /series.comic.[^\\/]+$/.test(l.pathname)})[0]; setTimeout(function(){ a.click(); }, 50); return a.pathname; })()").trim('"')
            scene.until("the title", 20) { ask("location.pathname").trim('"') == title && "Open any title" in ask("(document.getElementById('__ts_bar') || {}).innerText") }
            scene.run(2500)
            press("Pick")
            println("title: $title, picked: " + pick("a, p"))
            scene.until("the pick from the site", 15) { state.picked != null }
            scene.run(900)
            assertEquals(title, state.sample(Method.Details).id)
            println("site: " + ask("(document.getElementById('__ts_menu') || {}).innerText"))
            state.closeLive()
            state.tab = PanelTab.Page
            scene.until("the page after the site window", 20) { state.liveMode == PickMode.Page && FxPage.shared.ready }
            keep(scene.run(1200), "11-back")
        }
        scene.close()
        scope.cancel()
        SwingUtilities.invokeAndWait { frame?.dispose() }
    }
}
