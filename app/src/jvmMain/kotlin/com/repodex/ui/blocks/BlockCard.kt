package com.repodex.ui.blocks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.repodex.core.blocks.Block
import com.repodex.core.blocks.BlockCode
import com.repodex.core.blocks.Fetch
import com.repodex.core.blocks.Keep
import com.repodex.core.blocks.Kind
import com.repodex.core.blocks.MakeList
import com.repodex.core.blocks.MakeObject
import com.repodex.core.blocks.MakeValues
import com.repodex.core.blocks.Method
import com.repodex.core.blocks.Script
import com.repodex.core.blocks.StepView
import com.repodex.ui.Body
import com.repodex.ui.CardShape
import com.repodex.ui.Choice
import com.repodex.ui.Field
import com.repodex.ui.IconAction
import com.repodex.ui.Ink
import com.repodex.ui.InkIcons
import com.repodex.ui.InkMenu
import com.repodex.ui.InkToggle
import com.repodex.ui.KitButton
import com.repodex.ui.Label
import com.repodex.ui.MenuLine
import com.repodex.ui.PillShape
import com.repodex.ui.Stamp
import com.repodex.ui.Tip
import com.repodex.ui.Tone
import com.repodex.ui.fadeTo
import com.repodex.ui.rememberHover

private fun icon(block: Block): ImageVector = when (block) {
    is Fetch -> InkIcons.Globe
    is MakeList -> InkIcons.Rows
    is MakeObject -> InkIcons.Braces
    is MakeValues -> InkIcons.Bullets
    is Keep -> InkIcons.Filter
    is Script -> InkIcons.Code
}

// One block: what it is, its settings, and under it what it gave on the last run.
@Composable
fun BlockCard(
    index: Int,
    block: Block,
    input: Kind,
    page: Boolean,
    method: Method,
    step: StepView?,
    failed: String?,
    running: Boolean,
    focused: Boolean,
    target: Boolean,
    canTarget: Boolean,
    referer: String?,
    change: (Block?) -> Unit,
    move: (Int) -> Unit,
    onPage: () -> Unit,
    onTarget: () -> Unit,
) {
    val edge = fadeTo(if (target) Ink.Accent else if (focused) Ink.Line2 else Ink.Line, 140)
    Column(Modifier.fillMaxWidth().clip(CardShape).border(if (target) 1.5.dp else 1.dp, edge, CardShape).background(Ink.Raised)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Text("${index + 1}", style = Ink.serif(26).copy(color = if (block.on) Ink.Accent else Ink.Text3))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(icon(block), null, Modifier.size(15.dp), tint = if (block.on) Ink.Text1 else Ink.Text3)
                    val name = Ink.body.copy(fontWeight = FontWeight.SemiBold, color = if (block.on) Ink.Text1 else Ink.Text3)
                    Text(BlockCode.title(block), style = name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (input != Kind.Nothing && block !is Fetch) Text("Gets ${input.title}", style = Ink.small.copy(color = Ink.Text3), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (target) Stamp("clicks go here", Tone.Accent) else if (canTarget) KitButton("Put clicks here", onClick = onTarget)
            Tip(if (block.on) "Turn this block off" else "Turn this block on", below = true) {
                InkToggle(block.on, Modifier.clip(PillShape).clickable { change(block.turned(!block.on)) }.pointerHoverIcon(PointerIcon.Hand))
            }
            Row {
                IconAction(InkIcons.ArrowUp, "Move up", Ink.Text3, size = 26) { move(-1) }
                IconAction(InkIcons.ArrowDown, "Move down", Ink.Text3, size = 26) { move(1) }
                IconAction(InkIcons.Trash, "Remove this block", Ink.Text3, size = 26) { change(null) }
            }
        }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (block) {
                is Fetch -> FetchEditor(block, method, change)
                is MakeList -> {
                    val hint = if (page) "selector of the part that repeats, like div.card" else "JSON path of the list, like data.items"
                    Field(block.css, { change(block.copy(css = it)) }, Modifier.fillMaxWidth(), placeholder = hint, mono = true)
                    FieldsEditor(block.fields, page, method) { change(block.copy(fields = it)) }
                }
                is MakeObject -> FieldsEditor(block.fields, page, method) { change(block.copy(fields = it)) }
                is MakeValues -> FieldLine(block.read, page, method, named = false, remove = null) { change(block.copy(read = it)) }
                is Keep -> KeepEditor(block, change)
                is Script -> {
                    Body("v is the value so far, \$ the last page, input has query, page, feed, id and chapter. Return the new value.", color = Ink.Text3)
                    Field(block.code, { change(block.copy(code = it)) }, Modifier.fillMaxWidth().heightIn(min = 60.dp), mono = true, singleLine = false)
                }
            }
        }
        StepStrip(step, failed, !block.on, running, referer, onPage)
    }
}

@Composable
private fun FetchEditor(block: Fetch, method: Method, change: (Block?) -> Unit) {
    Label("address, with ${method.inputs} {base} {value}", gap = 0.dp)
    Field(block.url, { change(block.copy(url = it)) }, Modifier.fillMaxWidth(), placeholder = "{base}/search?q={query}", mono = true)
    if (method == Method.Search) {
        Field(block.emptyUrl, { change(block.copy(emptyUrl = it)) }, Modifier.fillMaxWidth(), placeholder = "address to browse, with no search words (optional)", mono = true)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf("html" to "HTML page", "json" to "JSON", "text" to "Text").forEach { (id, title) -> Choice(title, block.read == id) { change(block.copy(read = id)) } }
        Box(Modifier.size(10.dp))
        Choice("POST", block.post) { change(block.copy(post = !block.post)) }
        Choice("Use the browser", block.browser) { change(block.copy(browser = !block.browser)) }
    }
    if (block.post) Field(block.body, { change(block.copy(body = it)) }, Modifier.fillMaxWidth(), placeholder = "form body, like action=search&q={query}", mono = true)
    if (block.browser) Field(block.wait, { change(block.copy(wait = it)) }, Modifier.fillMaxWidth(), placeholder = "wait for this selector before reading (optional)", mono = true)
    if (method == Method.Search && block.read == "html") {
        Field(block.next, { change(block.copy(next = it)) }, Modifier.fillMaxWidth(), placeholder = "next page link, so paging stops (optional)", mono = true)
    }
}

@Composable
private fun KeepEditor(block: Keep, change: (Block?) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Field(block.field, { change(block.copy(field = it)) }, Modifier.weight(1f), placeholder = "field, like title", mono = true)
        listOf("filled" to "has a value", "contains" to "contains", "not" to "does not contain", "matches" to "matches", "unique" to "first of each").forEach { (id, title) ->
            Choice(title, block.test == id) { change(block.copy(test = id)) }
        }
    }
    if (block.test in setOf("contains", "not", "matches")) Field(block.value, { change(block.copy(value = it)) }, Modifier.fillMaxWidth(), placeholder = "text or regex", mono = true)
}

// The small button between blocks that puts a new one there.
@Composable
fun AddBlock(page: Boolean, add: (Block) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val hover = rememberHover()
        val tint = fadeTo(if (hover.isOn() || open) Ink.Accent else Ink.Text3, 120)
        Row(
            Modifier.clip(PillShape).hoverable(hover.source).clickable { open = true }.pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 12.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(InkIcons.Plus, null, Modifier.size(13.dp), tint = tint)
            Text("Add a block", style = Ink.small.copy(color = tint))
        }
        InkMenu(open, { open = false }) {
            val items: List<Pair<String, () -> Block>> = listOf(
                "Fetch a page" to { Fetch() },
                "Make a list" to { MakeList() },
                "Make an object" to { MakeObject() },
                "Make a list of values" to { MakeValues() },
                "Keep only" to { Keep(field = if (page) "title" else "") },
                "JavaScript" to { Script() },
            )
            items.forEach { (title, make) -> MenuLine(title) { add(make()); open = false } }
        }
    }
}
