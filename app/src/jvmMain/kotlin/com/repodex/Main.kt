package com.repodex

import androidx.compose.ui.window.WindowExceptionHandlerFactory
import androidx.compose.ui.window.WindowExceptionHandler
import androidx.compose.ui.window.LocalWindowExceptionHandlerFactory
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.repodex.cli.Cli
import com.repodex.core.Alerts
import com.repodex.core.PrefsStore
import com.repodex.ui.AppState
import com.repodex.ui.Ink
import com.repodex.ui.Keys
import com.repodex.ui.Mark
import com.repodex.ui.Motion
import com.repodex.ui.Palette
import com.repodex.ui.RepoDexTheme
import com.repodex.ui.Screen
import com.repodex.ui.Shell
import com.repodex.ui.editor.Item
import com.repodex.ui.screenOfDigit
import com.repodex.ui.blocks.FxPage
import com.repodex.ui.blocks.PageLayer
import com.repodex.ui.window.MacLook
import com.repodex.ui.window.ProblemWindow
import com.repodex.ui.window.ResizeHandles
import com.repodex.ui.window.WindowBar
import com.repodex.ui.window.drawnFrame
import java.awt.Dimension
import java.io.File
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// The number keys, so Ctrl and a number opens a screen.
private val digits = listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)

// Lets the app draw under the title bar of a Mac, so the top of the window is the paper or the ink of the theme.
private fun paperTitleBar(window: ComposeWindow) {
    if (!Keys.mac) return
    window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
    window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
    window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
}

@OptIn(ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    // The dialogs of a Mac follow the system, and the menu bar gets the app's name.
    if (System.getProperty("os.name").lowercase().contains("mac")) {
        System.setProperty("apple.awt.application.appearance", "system")
        System.setProperty("apple.awt.application.name", "RepoDex")
    }
    // The setup file starts the app with --setup, and Windows starts it with --uninstall to take it away. Mac and Linux install through their own packages.
    if (("--setup" in args || "--uninstall" in args) && System.getProperty("os.name").lowercase().contains("win")) {
        val splash = args.firstOrNull { it.startsWith("--splash=") }?.substringAfter('=')?.toLongOrNull()
        val later = args.firstOrNull { it.startsWith("--later=") }?.substringAfter('=')?.let(::File)
        com.repodex.setup.runSetup(if ("--setup" in args) com.repodex.setup.SetupMode.Install else com.repodex.setup.SetupMode.Uninstall, splash, later)
    }
    // A hidden run that only loads the code of the app, which the archive of classes is made from.
    if ("--warm" in args) com.repodex.setup.ClassArchive.warmUp()
    if ("--class-archive" in args) {
        com.repodex.setup.ClassArchive.makeNow()
        exitProcess(0)
    }
    // Opens the page view of Blocks once and says whether it works. The build asks this of the packed app.
    if ("--page-view" in args) exitProcess(if (FxPage.works()) 0 else 1)
    if (args.isNotEmpty()) exitProcess(Cli.run(args))
    PageLayer.prepare()
    application {
        val scope = rememberCoroutineScope()
        val app = remember { AppState(scope) }
        var visible by remember { mutableStateOf(true) }
        val tray = rememberTrayState()
        val icon = rememberVectorPainter(Mark.tile)
        LaunchedEffect(Unit) {
            Alerts.desktop = { title, text -> tray.sendNotification(Notification(title, text, Notification.Type.Warning)) }
            launch(Dispatchers.IO) { Motion.read() }
            app.schedule.start(scope)
            com.repodex.setup.ClassArchive.makeLater()
            PrefsStore.now.lastRepo?.let(::File)?.takeIf { it.isDirectory }?.let { app.open(it, runCatching { Screen.valueOf(PrefsStore.now.startScreen) }.getOrDefault(Screen.Start)) }
        }
        val keep = PrefsStore.now.keepInTray && PrefsStore.now.scheduleOn
        if (keep || !visible) {
            Tray(icon, tray, tooltip = "RepoDex", onAction = { visible = true }) {
                Item("Open RepoDex") { visible = true }
                Item("Check all sources now") {
                    app.checkEverything()
                }
                Item("Quit") { exitApplication() }
            }
        }
        val state = rememberWindowState(size = DpSize(1320.dp, 860.dp))
        val close = { if (keep) visible = false else exitApplication() }
        var problem by remember { mutableStateOf<Throwable?>(null) }
        problem?.let { error ->
            ProblemWindow(error, ::paperTitleBar, again = {
                app.screen = Screen.Start
                problem = null
            }, quit = ::exitApplication)
            return@application
        }
        val watch = remember {
            WindowExceptionHandlerFactory { _ ->
                WindowExceptionHandler { error ->
                    error.printStackTrace()
                    problem = error
                }
            }
        }
        CompositionLocalProvider(LocalWindowExceptionHandlerFactory provides watch) {
            Window(
                onCloseRequest = close,
                visible = visible,
                title = "RepoDex",
                icon = icon,
                state = state,
                undecorated = drawnFrame,
                resizable = true,
                onPreviewKeyEvent = { e ->
                    val ctrl = e.isCtrlPressed || e.isMetaPressed
                    val digit = digits.indexOf(e.key)
                    when {
                        e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown || !ctrl -> false
                        e.key == Key.K || (e.isShiftPressed && e.key == Key.P) -> {
                            app.palette = !app.palette
                            true
                        }
                        e.key == Key.Comma -> {
                            app.screen = Screen.Alerts
                            true
                        }
                        digit >= 0 && !e.isShiftPressed -> {
                            com.repodex.ui.screenOfDigit(digit)?.let { app.screen = it; app.palette = false }
                            true
                        }
                        else -> false
                    }
                },
            ) {
                remember(window) { paperTitleBar(window) }
                val prefs by PrefsStore.prefs.collectAsState()
                // A picked theme sets the look when the ink lands, and the computer's own needs nothing.
                LaunchedEffect(prefs.theme, Ink.dark) { MacLook.set(if (prefs.theme == "system") null else Ink.dark) }
                LaunchedEffect(window) { window.minimumSize = Dimension(900, 600) }
                val opened by app.opened.collectAsState()
                RepoDexTheme {
                    Box(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize()) {
                            if (drawnFrame) WindowBar(window, state, opened?.title, close) { bar -> WindowDraggableArea(Modifier.fillMaxSize()) { bar() } }
                            Box(Modifier.weight(1f)) { Shell(app) }
                        }
                        if (drawnFrame && state.placement != WindowPlacement.Maximized) ResizeHandles(window)
                        if (app.palette) com.repodex.ui.Palette(app)
                    }
                }
            }
        }
    }
}
