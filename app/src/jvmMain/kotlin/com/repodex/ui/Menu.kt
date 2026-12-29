package com.repodex.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.dp

// A small sheet of paper with choices on it, opened from a button.
@Composable
fun InkMenu(open: Boolean, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(open, close, shape = Corner, containerColor = Ink.Raised, tonalElevation = 0.dp, shadowElevation = 12.dp, border = BorderStroke(1.dp, Ink.Line2)) {
        Column(Modifier.widthIn(min = 150.dp).padding(horizontal = 5.dp), content = content)
    }
}

@Composable
fun MenuLine(text: String, mono: Boolean = false, onClick: () -> Unit) {
    val hover = rememberHover()
    Text(
        text,
        Modifier.fillMaxWidth().clip(Corner).background(hover.fill(Color.Transparent, Ink.Picked)).hoverable(hover.source).clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 10.dp, vertical = 6.dp),
        style = if (mono) Ink.code else Ink.body,
        maxLines = 1,
    )
}
