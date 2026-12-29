package com.repodex.ui.screens

import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.repodex.core.CheckAll
import com.repodex.core.Opened
import com.repodex.core.SourceFiles
import com.repodex.core.SourceFilter
import com.repodex.core.Trash
import com.repodex.core.blocks.Keep
import com.repodex.core.took
import com.repodex.engine.check.Outcome
import com.repodex.engine.check.SourceReport
import com.repodex.engine.repo.IndexEdit
import com.repodex.engine.repo.LocalSource
import com.repodex.ui.AppState
import com.repodex.ui.Body
import com.repodex.ui.CardShape
import com.repodex.ui.Heading
import com.repodex.ui.IconAction
import com.repodex.ui.Ink
import com.repodex.ui.InkIcons
import com.repodex.ui.KitButton
import com.repodex.ui.Label
import com.repodex.ui.Mono
import com.repodex.ui.Panel
import com.repodex.ui.Pill
import com.repodex.ui.Screen
import com.repodex.ui.Stamp
import com.repodex.ui.Tone
import com.repodex.ui.TopInset
import com.repodex.ui.VLine
import com.repodex.ui.fadeTo
import com.repodex.ui.rememberHover
import java.io.File

private val IconShape = RoundedCornerShape(11.dp)

@Composable
fun SourceIcon(s: LocalSource, size: Dp) {
    val shaped = Modifier.size(size).clip(IconShape)
    if (s.entry.iconUrl.isNullOrBlank()) {
        Box(shaped.background(Ink.Neutral), contentAlignment = Alignment.Center) { Text(s.entry.name.take(1), style = Ink.serif((size.value * 0.55f).toInt())) }
    } else {
        SourceImage(s.entry.iconUrl, null, shaped)
    }
}

// The stamp of a source's last check.
@Composable
fun ResultStamp(report: SourceReport?) {
    val tone = when (report?.outcome) {
        null -> Tone.Off
        Outcome.Fail -> Tone.Bad
        Outcome.Warn -> Tone.Warn
        else -> Tone.Ok
    }
    Stamp(SourceFilter.resultOf(report), tone)
}

// One source as a card: who it is, where it sits and how its last check went. Its actions come out under the mouse.
@Composable
fun SourceCard(app: AppState, repo: Opened, s: LocalSource, report: SourceReport?, picked: Boolean, onClick: () -> Unit) {
    val e = s.entry
    val hover = rememberHover()
    val on = hover.isOn()
    val edge = fadeTo(if (picked) Ink.Accent.copy(alpha = 0.7f) else if (on) Ink.Text3.copy(alpha = 0.6f) else Ink.Line, 200)
    // How far the actions are out. They come in one after the other and leave together, quicker.
    val out = animateFloatAsState(if (on) 1f else 0f, tween(if (on) 420 else 170, easing = LinearEasing), label = "actions")
    val moving by remember { derivedStateOf { out.value > 0f } }
    Column(
        Modifier.fillMaxWidth().height(108.dp).clip(CardShape).background(if (picked) Ink.Picked else Color.Transparent).background(if (picked) Color.Transparent else Ink.Raised)
            .border(1.dp, edge, CardShape).hoverable(hover.source).clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
            .padding(start = 14.dp, end = 12.dp, top = 13.dp, bottom = 9.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            SourceIcon(s, 40.dp)
            Column(Modifier.weight(1f)) {
                Text(e.name, style = Ink.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Mono("${e.id} ${e.version}", color = Ink.Text3, maxLines = 1)
            }
        }
        Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                Text(
                    listOfNotNull(SourceFilter.placeOf(s), e.language?.uppercase(), "18+".takeIf { e.contentRating == "adult" }).joinToString("  ·  "),
                    Modifier.graphicsLayer {
                        val gone = part(out.value, 0f, 0.4f)
                        alpha = 1f - gone
                        translationY = -7.dp.toPx() * gone
                    },
                    style = Ink.small.copy(color = Ink.Text2),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (on || moving) {
                    Row(Modifier.offset(x = (-5).dp)) {
                        CardAction(0, out, InkIcons.Flask, "Open in Playground", s.file != null) { app.select(s); app.screen = Screen.Playground }
                        CardAction(1, out, InkIcons.Code, "Edit the code", s.file != null) { s.file?.let { app.edit(it) } }
                        CardAction(2, out, InkIcons.Blocks, "Edit with blocks", s.folder != null) { app.select(s); app.screen = Screen.Blocks }
                        CardAction(3, out, InkIcons.Seal, "Check this source", s.file != null) { check(app, repo, s) }
                    }
                }
            }
            if (s.file == null) Stamp("no index.js", Tone.Bad) else e.status?.let { Stamp(it, Tone.Warn) } ?: ResultStamp(report)
        }
    }
}

// The share of a movement that is done between two points of it, slowing down at the end.
private fun part(all: Float, from: Float, to: Float): Float = EaseOutCubic.transform(((all - from) / (to - from)).coerceIn(0f, 1f))

// One action of a card. It rises into the place the line of text left, a moment after the one before it.
@Composable
private fun CardAction(index: Int, out: State<Float>, icon: ImageVector, tip: String, enabled: Boolean, onClick: () -> Unit) {
    val start = 0.12f + index * 0.11f
    Box(
        Modifier.graphicsLayer {
            val here = part(out.value, start, start + 0.55f)
            alpha = here
            translationY = 12.dp.toPx() * (1f - here)
            scaleX = 0.8f + 0.2f * here
            scaleY = scaleX
        },
    ) { IconAction(icon, tip, enabled = enabled, onClick = onClick) }
}

private fun check(app: AppState, repo: Opened, s: LocalSource) {
    app.checks.start(repo.path.absolutePath, listOf(s), partial = true)
    app.screen = Screen.CheckAll
}

// What the sheet is doing besides showing the source.
private enum class SheetMode { Look, Edit, Copy, Delete }

// Everything about one source, on a sheet beside the cards. It grows when there is something to fill in.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourceSheet(app: AppState, repo: Opened, s: LocalSource, report: SourceReport?, close: () -> Unit) {
    var mode by remember(s.entry.id) { mutableStateOf(SheetMode.Look) }
    val e = s.entry
    val folder = repo.repo
    val wide = mode == SheetMode.Edit || mode == SheetMode.Copy
    val width by animateDpAsState(if (wide) 660.dp else 400.dp, tween(240), label = "sheet")
    val hasBlocks = remember(s) { s.folder?.let { File(it, "blocks.json").isFile } == true }
    fun turn(next: SheetMode) {
        mode = if (mode == next) SheetMode.Look else next
    }
    Row(Modifier.width(width).fillMaxHeight()) {
        VLine()
        Column(Modifier.weight(1f).fillMaxHeight().background(Ink.Side).verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = TopInset + 16.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                SourceIcon(s, 56.dp)
                Box(Modifier.weight(1f))
                IconAction(InkIcons.Close, "Close", Ink.Text3, onClick = close)
            }
            Heading(e.name, Modifier.padding(top = 12.dp), size = 28)
            Mono("${e.id}  ${e.version}", color = Ink.Text3, maxLines = 1)
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                ResultStamp(report)
                if (s.file == null) Stamp("no index.js", Tone.Bad)
                e.status?.let { Stamp(it, Tone.Warn) }
                Pill(SourceFilter.placeOf(s), Tone.Off)
                e.language?.let { Pill(it, Tone.Off) }
                if (e.contentRating == "adult") Pill("adult", Tone.Warn)
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KitButton("Playground", InkIcons.Flask, primary = true, enabled = s.file != null) { app.select(s); app.screen = Screen.Playground }
                KitButton("Check", InkIcons.Seal, enabled = s.file != null) { check(app, repo, s) }
                KitButton("Code", InkIcons.Code, enabled = s.file != null) { s.file?.let { app.edit(it) } }
            }
            Row(Modifier.padding(top = 8.dp).offset(x = (-6).dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconAction(InkIcons.Blocks, if (hasBlocks) "Edit with blocks" else "Make with blocks", enabled = s.folder != null, size = 32) { app.select(s); app.screen = Screen.Blocks }
                if (folder != null) {
                    IconAction(InkIcons.Note, "Edit its entry", if (mode == SheetMode.Edit) Ink.Accent else Ink.Text2, size = 32) { turn(SheetMode.Edit) }
                    IconAction(InkIcons.Braces, "Edit its entry as JSON", size = 32) { app.edit(folder.indexFile, IndexEdit.lineOf(folder.indexFile.readText(), e.id)) }
                    IconAction(InkIcons.Copy, "Copy as a new source", if (mode == SheetMode.Copy) Ink.Accent else Ink.Text2, enabled = s.folder != null, size = 32) { turn(SheetMode.Copy) }
                }
                IconAction(InkIcons.FolderOpen, "Show the folder", enabled = s.folder != null, size = 32) { SourceFiles.showFolder(s) }
                IconAction(InkIcons.Trash, "Delete", if (mode == SheetMode.Delete) Ink.Bad else Ink.Text2, size = 32) { turn(SheetMode.Delete) }
            }
            Spacer(Modifier.height(8.dp))
            when (mode) {
                SheetMode.Look -> Unit
                SheetMode.Edit -> folder?.let { EntryEditor(app, it, s) { mode = SheetMode.Look } }
                SheetMode.Copy -> folder?.let { NewSourcePanel(app, it, s) { mode = SheetMode.Look } }
                SheetMode.Delete -> Confirm(app, repo, s) { mode = SheetMode.Look }
            }
            Details(s, report)
        }
    }
}

@Composable
private fun Confirm(app: AppState, repo: Opened, s: LocalSource, close: () -> Unit) {
    val folder = s.folder?.let { it.relativeToOrNull(repo.path)?.path ?: it.path }
    Panel(Modifier.fillMaxWidth().padding(vertical = 6.dp), border = Ink.Bad.copy(alpha = 0.5f)) {
        Heading("Delete ${s.entry.name}?", size = 20, dot = false)
        Body(
            buildString {
                if (folder != null) append("The folder $folder goes to the ${Trash.name}, so you can bring it back. ")
                append("Its entry leaves versioning.json, and a copy of the old file is kept in RepoDex's backups folder.")
            },
            Modifier.padding(top = 4.dp),
            color = Ink.Text2,
        )
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KitButton("Delete", InkIcons.Trash, primary = true) {
                val repoFolder = repo.repo ?: return@KitButton
                app.notice = runCatching { SourceFiles.delete(repoFolder, s) }.getOrElse { it.message ?: "Could not delete" }
                close()
                app.refresh()
            }
            KitButton("Keep it") { close() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Details(s: LocalSource, report: SourceReport?) {
    val e = s.entry
    e.description?.let { Body(it, Modifier.padding(top = 6.dp), color = Ink.Text2) }
    if (report != null) {
        Label("Last check, ${ago(report.startedAt)}, ${took(report.millis)}", Modifier.padding(top = 18.dp))
        report.steps.filter { it.outcome == Outcome.Fail || it.outcome == Outcome.Warn }.take(6).forEach { step ->
            Column(Modifier.padding(bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stamp(if (step.outcome == Outcome.Fail) "fail" else "warn", if (step.outcome == Outcome.Fail) Tone.Bad else Tone.Warn)
                    Mono(step.name, color = Ink.Text2, maxLines = 1)
                }
                Body(step.detail, Modifier.padding(top = 3.dp), maxLines = 3)
            }
        }
        if (report.firstProblem == null) Body(report.summary, color = Ink.Ok)
    }
    Label("Entry", Modifier.padding(top = 18.dp))
    Fact("Site", e.website ?: "none")
    Fact("Author", listOfNotNull(e.author, e.authorUrl).joinToString("  ").ifEmpty { "not given" })
    Fact("File", s.file?.path ?: "missing")
    Fact("sha256", when (s.hashMatches()) { true -> "matches"; false -> "does not match the file"; null -> "not listed" })
    e.statusNote?.let { Fact("Status", it) }
    Fact("Hosts", e.hosts?.joinToString(", ") ?: "no list, so every host is allowed")
    e.hostsNote?.let { Fact("Hosts note", it) }
    Fact("Settings", e.settingsSchema.filter { it.key != null }.joinToString(", ") { "${it.label.ifBlank { it.key!! }} (${it.type})" }.ifEmpty { "none" })
    Fact("Tags", e.tags.joinToString(", ").ifEmpty { "none" })
    if (e.capabilities.isNotEmpty()) {
        Label("Features", Modifier.padding(top = 18.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { e.capabilities.forEach { Pill(it, Tone.Off) } }
    }
}

@Composable
private fun Fact(name: String, value: String) {
    Row(Modifier.padding(vertical = 4.dp)) {
        Text(name, Modifier.width(82.dp), style = Ink.small.copy(color = Ink.Text3))
        SelectionContainer(Modifier.weight(1f)) { Body(value, maxLines = 4) }
    }
}
