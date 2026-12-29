package com.repodex

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.repodex.core.PrefsStore
import com.repodex.ui.AppState
import com.repodex.ui.Ink
import com.repodex.ui.Palette
import com.repodex.ui.RepoDexTheme
import com.repodex.ui.Screen
import com.repodex.ui.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Draws every screen off screen in both themes. With REPODEX_SHOTS set to a folder it keeps the pictures there,
// and with REPODEX_SHOTS_REPO set to a repository it draws them with that one open.
class ScreensTest {
    private val folder = System.getenv("REPODEX_SHOTS")?.let(::File)
    private val repo = System.getenv("REPODEX_SHOTS_REPO")?.let(::File)?.takeIf { it.isDirectory }

    @Test
    fun light() = draw("light")

    @Test
    fun dark() = draw("dark")

    // The drop has to end with the other theme on the whole window.
    @Test
    fun theDropChangesTheTheme() {
        PrefsStore.readOnly = true
        PrefsStore.update { it.copy(theme = "dark") }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val app = AppState(scope)
        val scene = ImageComposeScene(900, 600, Density(1f)) { RepoDexTheme { Shell(app) } }
        val clock = Clock(scene)
        clock.run(300)
        assertTrue(Ink.dark)
        PrefsStore.update { it.copy(theme = "light") }
        // The page the ink uncovers is the new theme from its first frame, with nothing left to fade.
        var waited = 0
        while (Ink.dark && waited < 2000) {
            clock.run(16)
            waited += 16
        }
        val first = clock.run(64)
        keep(first, "drop-first")
        val early = Bitmap.makeFromImage(first)
        listOf(16, 160, 700).forEachIndexed { at, millis -> keep(clock.run(millis), "drop-$at") }
        val last = clock.run(400)
        assertTrue(!Ink.dark)
        val pixels = Bitmap.makeFromImage(last)
        assertEquals(0xFFF8F3E7.toInt(), pixels.getColor(890, 590), "the page is paper to its corner")
        val middle = (440..460 step 2).flatMap { x -> (290..310 step 2).map { y -> x to y } }
        assertTrue(middle.all { (x, y) -> early.getColor(x, y) == pixels.getColor(x, y) }, "no color is still fading under the ink")
        scene.close()
        scope.cancel()
    }

    private fun draw(theme: String) {
        PrefsStore.readOnly = true
        PrefsStore.update { it.copy(theme = theme, uiScale = 100, textScale = 100, smallSidebar = false) }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val app = AppState(scope)
        repo?.let { app.open(it) }
        val scene = ImageComposeScene(1320, 860, Density(1f)) {
            RepoDexTheme {
                Shell(app)
                if (app.palette) Palette(app)
            }
        }
        val clock = Clock(scene)
        for (screen in Screen.entries) {
            if (screen == Screen.Editor) app.session.value?.source?.file?.let { app.edit(it) } else app.screen = screen
            val picture = clock.run(900)
            val pixels = Bitmap.makeFromImage(picture)
            val page = if (theme == "light") 0xFFF8F3E7 else 0xFF100E0B
            assertEquals(page.toInt(), pixels.getColor(244, 2), "$screen has the $theme page")
            keep(picture, "$theme-${screen.name}")
        }
        app.screen = Screen.Sources
        app.openSource = app.opened.value?.sources?.firstOrNull { it.entry.description != null }?.entry?.id
        keep(clock.run(900), "$theme-Sheet")
        app.palette = true
        keep(clock.run(500), "$theme-Palette")
        scene.close()
        scope.cancel()
    }

    private fun keep(picture: Image, name: String) {
        val file = File(folder ?: return, "$name.png")
        file.parentFile.mkdirs()
        file.writeBytes(picture.encodeToData()!!.bytes)
    }

    // Draws frames one after the other, in step with real time, as work off the window thread takes real time.
    private class Clock(private val scene: ImageComposeScene) {
        private var now = 0L

        fun run(millis: Int): Image {
            var picture = scene.render(now)
            repeat(millis / 16) {
                Thread.sleep(8)
                now += 16_000_000
                picture = scene.render(now)
            }
            return picture
        }
    }
}
