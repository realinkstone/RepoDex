package com.repodex.ui.blocks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.repodex.core.Browser
import com.repodex.core.blocks.Ask
import com.repodex.core.blocks.BlockCode
import com.repodex.core.blocks.IntoBlock
import com.repodex.core.blocks.Method
import com.repodex.core.blocks.PagePick
import com.repodex.core.blocks.PageView
import com.repodex.core.blocks.PickScript
import com.repodex.core.blocks.Suggest
import com.repodex.core.blocks.Suggestion
import com.repodex.ui.AppState
import com.repodex.ui.Body
import com.repodex.ui.Choice
import com.repodex.ui.Corner
import com.repodex.ui.EmptyState
import com.repodex.ui.Field
import com.repodex.ui.HLine
import com.repodex.ui.IconAction
import com.repodex.ui.Ink
import com.repodex.ui.InkIcons
import com.repodex.ui.KitButton
import com.repodex.ui.Label
import com.repodex.ui.Mono
import com.repodex.ui.Panel
import com.repodex.ui.PillShape
import com.repodex.ui.editor.CodeStyle
import org.jsoup.nodes.Element

enum class PanelTab(val title: String) { Page("Page"), Suggest("Suggestions"), Parts("Parts"), Find("Find text"), Code("Code") }

// The page a fetch block got, like a small browser: its tabs, its address, the question to answer and the page itself.
@Composable
fun PagePanel(app: AppState, state: BlocksState, modifier: Modifier) {
    val view = state.page()
    val doc = remember(view?.second?.html) { state.document() }
    val choose = { e: Element -> state.pick(e) }
    val ask = state.ask()
    val onSite = state.liveMode == PickMode.Site
    // The page opens by itself, and again after the site window was closed.
    LaunchedEffect(state.tab, view?.second?.url, state.liveOpen, state.openingSite) {
        if (state.tab == PanelTab.Page && view != null && !state.liveOpen && !state.openingSite) state.openLive(PickMode.Page)
    }
    LaunchedEffect(state.method, ask?.id, state.liveOpen) { state.pushAsk() }
    LaunchedEffect(Ink.dark) {
        PickScript.dark = Ink.dark
        state.themeChanged()
    }
    Panel(modifier.fillMaxSize(), padding = 0.dp) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            PanelTab.entries.forEach { t -> Choice(if (t == PanelTab.Suggest && state.suggestions.isNotEmpty()) "${t.title} ${state.suggestions.size}" else t.title, state.tab == t) { state.tab = t } }
        }
        AddressBar(state, view)
        HLine()
        if (state.tab == PanelTab.Page) {
            if (view == null) {
                EmptyState(InkIcons.Globe, "No page yet", "Press Run. The page a fetch block gets shows here, and a click on any part of it fills the blocks.")
            } else {
                AskBar(state, ask)
                Box(Modifier.fillMaxWidth().weight(1f).padding(start = 8.dp, end = 8.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
                    when {
                        state.openingSite -> Waiting("Opening the site window")
                        onSite -> EmptyState(InkIcons.Pointer, "The site window is open", "The site works as usual there, so open the page you need first. Then press Pick at the bottom and click its parts.") {
                            KitButton("Pick here again", InkIcons.Undo, primary = true) { state.closeLive() }
                        }
                        else -> SitePane(state.liveAddress, app.palette, Modifier.fillMaxSize()) { state.openInBrowser() }
                    }
                }
            }
            return@Panel
        }
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            if (ask == null) Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(Corner).background(Ink.Picked).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(InkIcons.ArrowRight, null, Modifier.size(14.dp), tint = Ink.Accent)
                Body(IntoBlock.about(state.chain(), state.target()), Modifier.weight(1f), color = Ink.Text1)
            }
            when (state.tab) {
                PanelTab.Suggest -> Suggestions(state)
                PanelTab.Parts -> if (doc == null) Body("No page yet", color = Ink.Text3) else Parts(state, doc, choose)
                PanelTab.Find -> if (doc == null) Body("No page yet", color = Ink.Text3) else Finder(doc, state, choose)
                PanelTab.Code -> CodeView(state)
                PanelTab.Page -> Unit
            }
        }
    }
}

// Where the page came from, and the other places to pick from it.
@Composable
private fun AddressBar(state: BlocksState, view: Pair<Int, PageView>?) {
    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.weight(1f).height(32.dp).clip(PillShape).background(Ink.Bg).border(1.dp, Ink.Line, PillShape).padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(InkIcons.Globe, null, Modifier.size(14.dp), tint = Ink.Text3)
            Mono(view?.second?.url ?: "no page yet", Modifier.weight(1f), color = if (view != null) Ink.Text1 else Ink.Text3, maxLines = 1)
            if (view != null) Label("block ${view.first + 1}", gap = 0.dp)
            IconAction(InkIcons.Refresh, "Fetch it again", enabled = view != null, size = 26) { state.refetch() }
            IconAction(InkIcons.Eye, "Show the parts the site hides", enabled = state.liveOpen, size = 26) { state.revealHidden() }
            IconAction(InkIcons.External, "Open in my browser", enabled = state.liveOpen && state.liveMode == PickMode.Page, size = 26) { state.openInBrowser() }
        }
        when {
            state.liveMode == PickMode.Site -> KitButton("Close site window", InkIcons.Close) { state.closeLive() }
            Browser.helper != null -> KitButton(if (state.openingSite) "Opening" else "Site window", InkIcons.Pointer, enabled = view != null && !state.openingSite) {
                state.tab = PanelTab.Page
                state.openLive(PickMode.Site)
            }
        }
    }
}

@Composable
private fun Suggestions(state: BlocksState) {
    val e = state.picked
    if (e == null) {
        Body("Right-click a part of the page, or pick one under Parts or Find text. RepoDex then offers what it can become.", color = Ink.Text3)
        return
    }
    val doc = state.document()
    Column(Modifier.fillMaxWidth().clip(Corner).background(Ink.Bg).border(1.dp, Ink.Line, Corner).padding(10.dp)) {
        Label("picked <${e.tagName()}>")
        Mono(doc?.let { PagePick.first(it, e) } ?: e.cssSelector(), color = Ink.Accent, maxLines = 2)
        Body(e.text().take(160).ifBlank { PagePick.take(e, "image") ?: "(no text)" }, color = Ink.Text2, maxLines = 3)
    }
    LazyColumn(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(state.suggestions) { s -> SuggestionCard(s) { state.apply(s) } }
        if (state.suggestions.isEmpty()) item { Body("Nothing fits this part for ${state.method.title}.", color = Ink.Text3) }
    }
}

@Composable
fun SuggestionCard(s: Suggestion, use: () -> Unit) {
    var done by remember(s) { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(Corner).background(Ink.Raised).border(1.dp, Ink.Line, Corner).padding(10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(s.title, style = Ink.body.copy(fontWeight = FontWeight.SemiBold))
            Body(s.detail, color = Ink.Text3, maxLines = 2)
            s.sample.take(3).forEach { Mono(it, color = Ink.Text2, maxLines = 1) }
        }
        KitButton(if (done) "Done" else if (s.copy != null) "Copy" else "Use", if (done) InkIcons.Check else if (s.copy != null) InkIcons.Copy else null, primary = !done && s.copy == null) {
            use()
            done = true
        }
    }
}

@Composable
private fun Parts(state: BlocksState, doc: org.jsoup.nodes.Document, choose: (Element) -> Unit) {
    val parts = remember(doc) { PagePick.parts(doc) }
    val focus = state.page()?.first ?: -1
    val hints = remember(doc, state.chain()) { Suggest.hints(state.page()?.second?.html.orEmpty(), state.chain(), focus) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(hints) { s -> SuggestionCard(s) { state.apply(s) } }
        if (parts.isEmpty()) item { Body("Nothing on this page repeats or stands out. It may be built by scripts, try Use the browser.", color = Ink.Text3) }
        items(parts) { p ->
            Row(Modifier.fillMaxWidth().clip(Corner).clickable { choose(p.element) }.padding(horizontal = 6.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mono(p.title, Modifier.weight(0.45f), color = Ink.Accent, maxLines = 1)
                Body(p.look, Modifier.weight(0.55f), color = Ink.Text2, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Finder(doc: org.jsoup.nodes.Document, state: BlocksState, choose: (Element) -> Unit) {
    var text by remember { mutableStateOf("") }
    val found = remember(doc, text) { PagePick.find(doc, text, list = state.method != Method.Details) }
    Field(text, { text = it }, Modifier.fillMaxWidth(), placeholder = "type text you see on the site, like a title")
    LazyColumn(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        items(found) { e ->
            Column(Modifier.fillMaxWidth().clip(Corner).clickable { choose(e) }.padding(horizontal = 6.dp, vertical = 5.dp)) {
                Mono("<${e.tagName()}> ${PagePick.simple(e)}", color = Ink.Accent, maxLines = 1)
                Body(e.ownText().ifBlank { e.attr("alt").ifBlank { e.attr("title") } }.take(120), color = Ink.Text2, maxLines = 1)
            }
        }
        if (text.length >= 2 && found.isEmpty()) item { Body("No part of the fetched page has that text. If you see it on the site, the site's scripts make it.", color = Ink.Text3) }
    }
}

@Composable
private fun CodeView(state: BlocksState) {
    val code = remember(state.doc) { state.doc?.let(BlockCode::write).orEmpty() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label("index.js as it will be saved, plain JavaScript any app can run", Modifier.weight(1f), gap = 0.dp)
        KitButton("Copy", InkIcons.Copy) { com.repodex.ui.Files.copy(code) }
    }
    SelectionContainer {
        Text(code, Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 6.dp), style = CodeStyle.copy(color = Ink.Text2))
    }
}

// The one thing to click now, with Skip. After a click it says what was taken.
@Composable
private fun AskBar(state: BlocksState, ask: Ask?) {
    var searching by remember(state) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (ask != null) Ink.Accent else Ink.Ok))
            Column(Modifier.weight(1f)) {
                Text(ask?.prompt ?: "${state.method.title} has what it needs.", style = Ink.body.copy(fontWeight = FontWeight.SemiBold))
                val said = state.said
                when {
                    said != null -> Text(said.first, style = Ink.small.copy(color = if (said.second) Ink.Ok else Ink.Bad), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    ask == null -> Text("Right-click any part to see every choice. ${IntoBlock.about(state.chain(), state.target())}", style = Ink.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (state.method == Method.Search) KitButton(if (searching) "Close" else "Set the search") { searching = !searching }
            if (ask != null) KitButton("Skip") { state.skipAsk() }
        }
        if (searching && state.method == Method.Search) {
            var pasted by remember { mutableStateOf("") }
            val use = {
                state.pasteResults(pasted)
                pasted = ""
                searching = false
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val hint = "Click the site's search box, or paste the address of its results"
                Field(pasted, { pasted = it }, Modifier.weight(1f), placeholder = hint, mono = true, onDone = { if ("://" in pasted) use() })
                KitButton("Use", primary = true, enabled = "://" in pasted, onClick = use)
            }
        }
    }
}
