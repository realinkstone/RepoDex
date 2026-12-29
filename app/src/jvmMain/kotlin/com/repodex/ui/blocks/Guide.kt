package com.repodex.ui.blocks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.repodex.core.blocks.Fetch
import com.repodex.core.blocks.Got
import com.repodex.core.blocks.MakeList
import com.repodex.core.blocks.Method
import com.repodex.core.blocks.RunOutcome
import com.repodex.ui.CardShape
import com.repodex.ui.Choice
import com.repodex.ui.Ink
import com.repodex.ui.InkIcons
import com.repodex.ui.KitButton
import com.repodex.ui.PillShape
import com.repodex.ui.rememberHover
import kotlinx.serialization.json.JsonObject

// What to do next, worked out from the last run: one plain sentence and the one button that does it.
private class Next(val text: String, val button: String? = null, val act: (() -> Unit)? = null)

private enum class Mark { Todo, Ok, Bad }

private fun mark(out: RunOutcome?, method: Method): Mark = when {
    out == null -> Mark.Todo
    out.error != null || out.issues.any { it.severity.name == "Fail" } -> Mark.Bad
    method == Method.Search && results(out).none { has(it, "title") } -> Mark.Bad
    method == Method.Details && !has(info(out), "title") -> Mark.Bad
    method == Method.Chapters && results(out).isEmpty() -> Mark.Bad
    method == Method.Pages && pages(out) == 0 -> Mark.Bad
    else -> Mark.Ok
}

// A list that takes every link of the page gives results too, so a step only counts once its list knows what repeats.
private fun mark(state: BlocksState, method: Method): Mark {
    val found = mark(state.outcomes[method], method)
    val open = state.doc?.chain(method).orEmpty().any { it is MakeList && it.on && it.css.isBlank() }
    return if (found == Mark.Ok && open) Mark.Todo else found
}

private fun results(out: RunOutcome) = Got.results(out)

private fun info(out: RunOutcome) = Got.info(out)

private fun pages(out: RunOutcome) = Got.pages(out)

private fun has(o: JsonObject?, key: String) = Got.has(o, key)

// The four steps in a row, joined by a line of ink, with how each one stands. The site's own settings sit at the end.
@Composable
fun Steps(state: BlocksState, site: Boolean, openSite: () -> Unit, open: (Method) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Method.entries.forEachIndexed { i, m ->
            if (i > 0) Box(Modifier.width(16.dp).height(1.dp).background(if (mark(state, Method.entries[i - 1]) == Mark.Ok) Ink.Ok else Ink.Line2))
            Step(i + 1, m, mark(state, m), state.running == m, !site && state.method == m) { open(m) }
        }
        Box(Modifier.weight(1f))
        Choice("Site and feeds", site, onClick = openSite)
    }
}

@Composable
private fun Step(number: Int, method: Method, mark: Mark, running: Boolean, picked: Boolean, onClick: () -> Unit) {
    val hover = rememberHover()
    val tone = when (mark) {
        Mark.Ok -> Ink.Ok
        Mark.Bad -> Ink.Bad
        Mark.Todo -> if (picked) Ink.Accent else Ink.Text3
    }
    Row(
        Modifier.clip(PillShape).background(if (picked) Ink.Picked else hover.fill(Color.Transparent, Ink.Neutral)).hoverable(hover.source).clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand).padding(start = 5.dp, end = 13.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(tone.copy(alpha = 0.12f)).border(1.dp, tone.copy(alpha = 0.5f), CircleShape), contentAlignment = Alignment.Center) {
            when {
                running -> Icon(InkIcons.Drop, "Running", Modifier.size(12.dp), tint = Ink.Accent)
                mark == Mark.Ok -> Icon(InkIcons.Check, "Works", Modifier.size(13.dp), tint = tone)
                mark == Mark.Bad -> Icon(InkIcons.Close, "Not yet", Modifier.size(11.dp), tint = tone)
                else -> Text("$number", style = Ink.serif(15).copy(color = tone))
            }
        }
        Text(method.title, style = Ink.action.copy(color = if (picked) Ink.Text1 else Ink.Text2), maxLines = 1)
    }
}

// The next thing to do for this step, in one sentence with the button that does it.
@Composable
fun Guide(state: BlocksState) {
    val next = next(state)
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(Ink.Picked).border(1.dp, Ink.Accent.copy(alpha = 0.3f), CardShape).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Icon(InkIcons.Bulb, null, Modifier.size(17.dp), tint = Ink.Accent)
        Text(next.text, Modifier.weight(1f), style = Ink.body)
        if (next.button != null && next.act != null) KitButton(next.button, primary = true, onClick = next.act)
    }
}

private fun next(state: BlocksState): Next {
    val m = state.method
    val out = state.outcomes[m]
    val chain = state.chain()
    val find = { state.tab = PanelTab.Find }
    val go = { to: Method -> { state.method = to; if (state.outcomes[to] == null) state.schedule(0) } }
    if (state.running == m) return Next("Running ${m.title.lowercase()}…")
    if (out == null) return Next("Press Run to try ${m.title.lowercase()}.", "Run") { state.schedule(0) }
    val searchOk = mark(state, Method.Search) == Mark.Ok
    if (m != Method.Search && !searchOk && state.samples[m]?.id.isNullOrBlank()) {
        return Next("Search has to work first, it gives the title to try here.", "Go to Search", go(Method.Search))
    }
    state.ask()?.takeUnless { out.error != null && chain.getOrNull(out.failedAt ?: -1) is Fetch }?.let { a ->
        val page = { state.tab = PanelTab.Page }
        // The page asks the question itself while it shows, so here it is only said where to look.
        return when {
            state.liveMode == PickMode.Site -> Next("In the site window, open the page you need and press Pick. ${a.prompt}")
            state.tab == PanelTab.Page -> Next("Pick on the page to the right. RepoDex asks for one part at a time and fills the blocks for you.")
            else -> Next(a.prompt, "Show the page", page)
        }
    }
    out.error?.let { error ->
        val at = out.failedAt
        val block = at?.let { chain.getOrNull(it) }
        val blocked = block is Fetch && Regex("HTTP (403|429|503)|Just a moment|challenge", RegexOption.IGNORE_CASE).containsMatchIn(error)
        if (blocked && block.browser) {
            return Next("The site still blocks it inside the browser. Open the site window, or wait a minute and press Run.")
        }
        if (blocked) {
            return if (com.repodex.core.Browser.helper != null) {
                Next("The site has a bot check, so plain requests are refused. Turn on the browser for every page of this source.", "Use the browser") { state.useBrowserEverywhere() }
            } else {
                Next("The site has a bot check, so it needs the browser helper. Pick a helper file in Settings, then restart RepoDex.")
            }
        }
        return if (block is Fetch) Next("Block ${at + 1} could not load the page: $error. Check its address, or turn on Use the browser.")
        else Next("Block ${(at ?: 0) + 1} failed: $error")
    }
    val fail = out.issues.firstOrNull { it.severity.name == "Fail" }
    return when (m) {
        Method.Search -> {
            val items = results(out)
            when {
                items.isEmpty() -> Next("No titles yet. On the right, type a title you see on the site into Find text, click it, then press Use on \"Make a list\".", "Open Find text", find)
                items.none { has(it, "title") } -> Next("Titles were found but have no name. Find a title on the right, click it, then Use \"Add the text as title\".", "Open Find text", find)
                items.none { has(it, "image") } -> Next("${items.size} titles, but no covers. Click a cover in Parts or on the site, then Use \"Add the picture as image\". Or skip it.", "Next: Details", go(Method.Details))
                else -> Next("${items.size} titles found. Next, the details page of one title.", "Next: Details", go(Method.Details))
            }
        }
        Method.Details -> {
            val i = info(out)
            when {
                fail != null -> Next("${fail.path} ${fail.message}")
                !has(i, "title") -> Next("Find the title of this page on the right, click it, then Use \"Use as title\".", "Open Find text", find)
                !has(i, "image") -> Next("Now the cover: click it in Parts or on the site, then Use \"Use as the cover\".", "Open Parts") { state.tab = PanelTab.Parts }
                !has(i, "desc") -> Next("Now the description: find a few words of it, click it, then Use \"Use as desc\". Or skip it.", "Next: Chapters", go(Method.Chapters))
                else -> Next("Details work. Next, the chapter list.", "Next: Chapters", go(Method.Chapters))
            }
        }
        Method.Chapters -> {
            val items = results(out)
            when {
                items.isEmpty() -> Next("No chapters yet. Find a chapter name on the right (like Chapter 1), click it, then Use \"Make a list\".", "Open Find text", find)
                fail != null -> Next("${fail.path} ${fail.message}")
                else -> Next("${items.size} chapters found. Next, the pictures of one chapter.", "Next: Pages", go(Method.Pages))
            }
        }
        Method.Pages -> when {
            pages(out) == 0 -> Next("No pages yet. Click one page picture in Parts or on the site, then Use \"Use these pictures as the pages\". If there are no pictures in Parts, turn on Use the browser in block 1.", "Open Parts") { state.tab = PanelTab.Parts }
            fail != null -> Next("${fail.path} ${fail.message}")
            Method.entries.all { mark(state, it) == Mark.Ok } -> Next("All four work. Save to write index.js, then Check this source on the Sources page.", if (state.dirty || state.handEdited) "Save" else null) { state.save() }
            else -> Next("${pages(out)} pages found. Go back to any step with a red mark.")
        }
    }
}
