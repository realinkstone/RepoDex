package com.repodex.ui.window

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.repodex.ui.Body
import com.repodex.ui.Files
import com.repodex.ui.Heading
import com.repodex.ui.Ink
import com.repodex.ui.InkIcons
import com.repodex.ui.KitButton
import com.repodex.ui.Mark
import com.repodex.ui.Mono
import com.repodex.ui.Panel
import com.repodex.ui.RepoDexTheme
import com.repodex.ui.TopInset

// What shows in place of the window after an error nothing in it caught. Work that runs behind the window, like a check, goes on.
@Composable
fun ProblemWindow(error: Throwable, prepare: (ComposeWindow) -> Unit, again: () -> Unit, quit: () -> Unit) {
    val state = rememberWindowState(size = DpSize(560.dp, 380.dp), position = WindowPosition(androidx.compose.ui.Alignment.Center))
    Window(quit, state = state, title = "RepoDex", icon = rememberVectorPainter(Mark.tile), resizable = false) {
        remember(window) { prepare(window) }
        RepoDexTheme {
            Column(
                Modifier.fillMaxSize().background(Ink.Surface).padding(start = 26.dp, end = 26.dp, bottom = 22.dp, top = 20.dp + TopInset),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Heading("Something went wrong", size = 30)
                Body("RepoDex closed its window because of an error. Open it again to go on. Checks that were running still are.", color = Ink.Text2)
                Panel(Modifier.fillMaxWidth().weight(1f)) {
                    SelectionContainer(Modifier.verticalScroll(rememberScrollState())) { Mono(brief(error), color = Ink.Text2) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KitButton("Open RepoDex again", InkIcons.Replay, primary = true, onClick = again)
                    KitButton("Copy the details", InkIcons.Copy) { Files.copy(error.stackTraceToString()) }
                    KitButton("Quit", onClick = quit)
                }
            }
        }
    }
}

// The error and what caused it, without the lines of code.
private fun brief(error: Throwable): String =
    generateSequence(error) { it.cause }.take(4).joinToString("\n") { "${it::class.simpleName}: ${it.message ?: "no message"}" }
