package com.repodex.ui.blocks

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.repodex.ui.Body
import com.repodex.ui.Corner
import com.repodex.ui.EmptyState
import com.repodex.ui.Ink
import com.repodex.ui.InkIcons
import com.repodex.ui.KitButton
import com.repodex.ui.ThemeChange
import java.util.Base64
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javafx.application.Platform
import javafx.concurrent.Worker
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.paint.Color
import javafx.scene.web.WebView
import kotlinx.coroutines.delay

// Whether the app can draw over the page. Where it cannot, the page steps aside for whatever has to show on top.
object PageLayer {
    var blends: Boolean = false
        private set

    // Asked for before the first window opens. Compose offers it on Mac and Windows, and it is only on where it was tried.
    fun prepare() {
        blends = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
        if (blends) System.setProperty("compose.interop.blending", "true")
    }
}

// Puts the panel of the page on the screen. The tests, which have no window, draw a picture of it instead.
val LocalPageFrame = staticCompositionLocalOf<@Composable (JFXPanel, Modifier) -> Unit> {
    { panel, modifier -> SwingPanel(factory = { panel }, modifier = modifier) }
}

// The fetched page shown inside RepoDex, in a web view that runs in the app. Until it is there the pane says so in its own words.
@Composable
fun SitePane(address: String?, covered: Boolean, modifier: Modifier, elsewhere: () -> Unit) {
    val page = FxPage.shared
    DisposableEffect(page) { onDispose { page.load(null) } }
    LaunchedEffect(address) {
        // One frame first, so the wait shows before the web view starts, which takes a moment the first time.
        withFrameNanos { }
        withFrameNanos { }
        page.start()
        page.load(address)
        delay(8000)
        page.showAnyway()
    }
    val panel = page.panel
    val failed = page.failed
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            failed != null -> EmptyState(InkIcons.Alert, "The page cannot show here", failed) {
                KitButton("Open in my browser", InkIcons.External, primary = true, onClick = elsewhere)
                KitButton("Try again", InkIcons.Refresh) { page.retry(address) }
            }
            address == null || panel == null || !page.ready -> Waiting("Opening the page")
            covered || !PageLayer.blends && ThemeChange.running -> Box(Modifier.fillMaxSize())
            else -> LocalPageFrame.current(panel, Modifier.fillMaxSize().clip(Corner))
        }
    }
}

// A drop of ink that breathes while something is on its way.
@Composable
fun Waiting(text: String) {
    val beat = rememberInfiniteTransition(label = "wait")
    val glow by beat.animateFloat(0.3f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "drop")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(InkIcons.Drop, null, Modifier.size(26.dp).graphicsLayer { alpha = glow }, tint = Ink.Accent)
        Body(text, color = Ink.Text3)
    }
}

// One JavaFX web view in a Swing panel, kept for as long as the app runs. Every change to it runs on the JavaFX thread.
class FxPage {
    var panel by mutableStateOf<JFXPanel?>(null)
        private set
    var ready by mutableStateOf(false)
        private set
    var failed by mutableStateOf<String?>(null)
        private set

    private var view: WebView? = null

    @Volatile
    private var wanted: String? = null

    // Starts the web view. When a part of it is missing the pane says so, and the rest of the app goes on.
    fun start() {
        if (panel != null || failed != null) return
        try {
            val made = JFXPanel()
            Platform.setImplicitExit(false)
            Platform.runLater { runCatching { fill(made) }.onFailure(::fail) }
            panel = made
        } catch (error: Throwable) {
            fail(error)
        }
    }

    private fun fill(into: JFXPanel) {
        val made = WebView()
        made.isContextMenuEnabled = false
        // Sites that set no color count on white, as in every browser.
        made.pageFill = Color.WHITE
        val engine = made.engine
        // The page shows as soon as its text is there, as pictures can take much longer.
        engine.documentProperty().addListener { _, _, doc -> if (doc != null && wanted != null && engine.location == wanted) ready = true }
        engine.loadWorker.stateProperty().addListener { _, _, state ->
            if (state == Worker.State.SUCCEEDED && wanted != null && engine.location == wanted) ready = true
            if (state == Worker.State.FAILED && wanted != null) failed = "It did not load: ${engine.loadWorker.exception?.message ?: "no reason was given"}"
        }
        view = made
        into.scene = Scene(made).apply { stylesheets.add(SCROLLBAR) }
        wanted?.let(engine::load)
    }

    private fun fail(error: Throwable) {
        failed = "The web view of RepoDex did not start (${error::class.simpleName}: ${error.message}). Pick on the page in your own browser instead."
    }

    fun load(address: String?) {
        if (address == wanted && ready) return
        wanted = address
        ready = false
        if (panel != null) Platform.runLater { view?.engine?.load(address ?: "about:blank") }
    }

    // A page that is still working after a while shows with what it has.
    fun showAnyway() {
        if (wanted != null && panel != null && failed == null) ready = true
    }

    fun retry(address: String?) {
        failed = null
        ready = false
        wanted = null
        if (view == null) panel = null
        start()
        load(address)
    }

    companion object {
        // A thin bar with no arrows, in a grey that fits a dark site and a light one.
        private val SCROLLBAR = "data:text/css;base64," + Base64.getEncoder().encodeToString(
            (
                ".scroll-bar{-fx-background-color:#8c8372,rgba(255,255,255,.12);-fx-background-insets:0}" +
                    ".scroll-bar:vertical{-fx-pref-width:11}.scroll-bar:horizontal{-fx-pref-height:11}" +
                    ".scroll-bar .track,.scroll-bar .track-background{-fx-background-color:#2a261e}" +
                    ".scroll-bar .thumb{-fx-background-color:#8c8372;-fx-background-insets:2.5;-fx-background-radius:9}" +
                    ".scroll-bar .thumb:hover{-fx-background-color:#b3a995}" +
                    ".scroll-bar .increment-button,.scroll-bar .decrement-button,.scroll-bar .increment-arrow,.scroll-bar .decrement-arrow{-fx-padding:0;-fx-background-color:transparent;-fx-shape:null}"
                ).toByteArray(),
        )

        val shared: FxPage by lazy { FxPage() }

        // Starts a web view, opens a line of text in it and asks for its document, as the pane does. The build runs this on the packed app, so a missing part of Java shows there.
        fun works(): Boolean {
            val done = CountDownLatch(1)
            var title = ""
            var root = ""
            return try {
                val panel = JFXPanel()
                Platform.runLater {
                    val made = WebView()
                    panel.scene = Scene(made)
                    made.engine.documentProperty().addListener { _, _, doc -> if (doc != null) root = doc.documentElement.tagName }
                    made.engine.loadWorker.stateProperty().addListener { _, _, state ->
                        if (state == Worker.State.SUCCEEDED) {
                            title = made.engine.executeScript("document.title").toString()
                            done.countDown()
                        }
                    }
                    made.engine.loadContent("<title>ink</title><p>stone</p>")
                }
                done.await(60, TimeUnit.SECONDS) && title == "ink" && root.equals("html", ignoreCase = true)
            } catch (error: Throwable) {
                System.err.println("The page view did not start: $error")
                false
            }
        }
    }
}
