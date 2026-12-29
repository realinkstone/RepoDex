package com.repodex.ui.blocks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp
import com.repodex.core.blocks.FieldRead
import com.repodex.core.blocks.Fix
import com.repodex.core.blocks.FixKinds
import com.repodex.core.blocks.Method
import com.repodex.core.blocks.Takes
import com.repodex.ui.Choice
import com.repodex.ui.Field
import com.repodex.ui.IconAction
import com.repodex.ui.Ink
import com.repodex.ui.InkIcons
import com.repodex.ui.InkMenu
import com.repodex.ui.Label
import com.repodex.ui.MenuLine
import com.repodex.ui.PillShape

// The field names each method's apps read, offered first.
fun namesFor(method: Method): List<String> = com.repodex.core.blocks.IntoBlock.names(method)

// The fields of a list or object block, each on its own line.
@Composable
fun FieldsEditor(fields: List<FieldRead>, page: Boolean, method: Method, change: (List<FieldRead>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("name", Modifier.width(104.dp), gap = 0.dp)
            Label(if (page) "selector inside the item" else "JSON path inside the item", Modifier.weight(1f), gap = 0.dp)
        }
        fields.forEachIndexed { i, f ->
            FieldLine(f, page, method, named = true, remove = { change(fields.filterIndexed { at, _ -> at != i }) }) { new ->
                change(fields.toMutableList().also { it[i] = new })
            }
        }
        val missing = namesFor(method).filter { name -> fields.none { it.name == name } }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            Label("add", Modifier.padding(end = 4.dp), gap = 0.dp)
            (missing.take(5).ifEmpty { listOf("field") }).forEach { name ->
                Choice("+ $name", false) { change(fields + FieldRead(name, take = if (name == "image") "image" else "text")) }
            }
        }
    }
}

// One field: its name, where it is, what to take, and the fixes after.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FieldLine(f: FieldRead, page: Boolean, method: Method, named: Boolean, remove: (() -> Unit)?, change: (FieldRead) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (named) NamePick(f.name, method, Modifier.width(98.dp)) { change(f.copy(name = it)) }
            Field(f.css, { change(f.copy(css = it)) }, Modifier.weight(1f), placeholder = "the item itself", mono = true)
            if (page) TakePick(f.take) { change(f.copy(take = it)) }
            if (remove != null) IconAction(InkIcons.Close, "Remove this field", Ink.Text3, size = 24, onClick = remove)
        }
        FlowRow(Modifier.padding(start = if (named) 104.dp else 0.dp, top = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (page && f.take == "attr") Field(f.attr, { change(f.copy(attr = it)) }, Modifier.width(110.dp), placeholder = "attribute", mono = true)
            if (named) Choice(if (f.many) "all matches" else "first match", f.many) { change(f.copy(many = !f.many)) }
            f.fixes.forEachIndexed { i, fix ->
                FixChip(fix, change = { new -> change(f.copy(fixes = f.fixes.toMutableList().also { it[i] = new })) }) {
                    change(f.copy(fixes = f.fixes.filterIndexed { at, _ -> at != i }))
                }
            }
            AddFix { kind -> change(f.copy(fixes = f.fixes + Fix(kind))) }
        }
    }
}

@Composable
private fun NamePick(name: String, method: Method, modifier: Modifier, change: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Field(name, change, Modifier, placeholder = "name", mono = true)
        Box(Modifier.align(Alignment.CenterEnd).size(18.dp).clickable { open = true }, contentAlignment = Alignment.Center) {
            Icon(InkIcons.ChevronDown, "Names", Modifier.size(13.dp), tint = Ink.Text3)
        }
        InkMenu(open, { open = false }) {
            namesFor(method).forEach { n -> MenuLine(n, mono = true) { change(n); open = false } }
        }
    }
}

@Composable
private fun TakePick(take: String, change: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(PillShape).border(1.dp, Ink.Line2, PillShape).clickable { open = true }.pointerHoverIcon(PointerIcon.Hand).padding(start = 11.dp, end = 7.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(Takes.page.firstOrNull { it.first == take }?.second ?: take, style = Ink.action.copy(color = Ink.Text1), maxLines = 1)
            Icon(InkIcons.ChevronDown, null, Modifier.size(13.dp), tint = Ink.Text3)
        }
        InkMenu(open, { open = false }) {
            Takes.page.forEach { (id, title) -> MenuLine(title) { change(id); open = false } }
        }
    }
}

// A fix that is on, with its words. A click on the cross takes it off.
@Composable
private fun FixChip(fix: Fix, change: (Fix) -> Unit, remove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.clip(PillShape).background(Ink.Picked).padding(start = 10.dp, end = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(FixKinds.title(fix.kind), style = Ink.action.copy(color = Ink.Accent), maxLines = 1)
            IconAction(InkIcons.Close, "Remove this fix", Ink.Accent, size = 22, onClick = remove)
        }
        if (FixKinds.needs(fix.kind) >= 1) Field(fix.a, { change(fix.copy(a = it)) }, Modifier.width(110.dp), placeholder = if (fix.kind == "regex") "pattern" else "text", mono = true)
        if (FixKinds.needs(fix.kind) >= 2) Field(fix.b, { change(fix.copy(b = it)) }, Modifier.width(90.dp), placeholder = "with", mono = true)
    }
}

@Composable
private fun AddFix(add: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.clip(PillShape).clickable { open = true }.pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(InkIcons.Plus, null, Modifier.size(13.dp), tint = Ink.Text3)
            Text("fix", style = Ink.small.copy(color = Ink.Text3))
        }
        InkMenu(open, { open = false }) {
            FixKinds.all.forEach { (id, title) -> MenuLine(title) { add(id); open = false } }
        }
    }
}
