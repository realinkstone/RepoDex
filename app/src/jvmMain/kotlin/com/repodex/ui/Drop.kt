package com.repodex.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

// A chip that opens a small sheet under it, with whatever there is to pick.
@Composable
fun DropChip(text: String, active: Boolean, modifier: Modifier = Modifier, width: Dp = 250.dp, sheet: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var height by remember { mutableIntStateOf(0) }
    val hover = rememberHover()
    val edge = if (active) Ink.Accent.copy(alpha = 0.55f) else if (open || hover.isOn()) Ink.Text3 else Ink.Line2
    val color = if (active) Ink.Accent else Ink.Text2
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(160), label = "turn")
    Box(modifier.onSizeChanged { height = it.height }) {
        Row(
            Modifier.clip(PillShape).background(if (active) Ink.Picked else Ink.Raised).border(1.dp, edge, PillShape).hoverable(hover.source)
                .clickable { open = !open }.pointerHoverIcon(PointerIcon.Hand).heightIn(min = 30.dp).padding(start = 13.dp, end = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text, Modifier.widthIn(max = 200.dp), style = Ink.action.copy(color = color), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(InkIcons.ChevronDown, null, Modifier.size(13.dp).graphicsLayer { rotationZ = turn }, tint = color)
        }
        if (open) {
            val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
            Popup(offset = IntOffset(0, height + gap), onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
                Column(
                    Modifier.padding(bottom = 20.dp).width(width).heightIn(max = 380.dp).shadow(18.dp, CardShape).clip(CardShape).background(Ink.Raised)
                        .border(1.dp, Ink.Line2, CardShape).verticalScroll(rememberScrollState()).padding(8.dp),
                ) { sheet { open = false } }
            }
        }
    }
}

// One line of such a sheet, with a check that inks in when it is picked.
@Composable
fun DropLine(text: String, picked: Boolean, count: Int? = null, many: Boolean = false, onClick: () -> Unit) {
    val hover = rememberHover()
    Row(
        Modifier.fillMaxWidth().clip(Corner).background(hover.fill(Color.Transparent, Ink.Neutral)).hoverable(hover.source).clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        InkCheck(picked, round = !many)
        Text(text, Modifier.weight(1f), style = Ink.body.copy(color = if (count == 0 && !picked) Ink.Text3 else Ink.Text1), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null) Mono(count.toString(), color = Ink.Text3)
    }
}

// A check mark in red ink, on a square when many can be picked and on a circle when one can.
@Composable
fun InkCheck(picked: Boolean, round: Boolean = false) {
    val shape = if (round) CircleShape else RoundedCornerShape(5.dp)
    val fill by animateColorAsState(if (picked) Ink.Accent else Color.Transparent, tween(120), label = "check")
    Box(Modifier.size(16.dp).clip(shape).background(fill).border(1.dp, if (picked) Color.Transparent else Ink.Line2, shape), contentAlignment = Alignment.Center) {
        if (picked) Icon(InkIcons.Check, null, Modifier.size(11.dp), tint = Ink.OnAccent)
    }
}
