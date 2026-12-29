package com.repodex.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// One way in: a card with its icon on a seal tile, a serif name and a line about it.
@Composable
fun Door(title: String, about: String, icon: ImageVector, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val hover = rememberHover()
    val on = hover.isOn() || open
    val edge by animateColorAsState(if (on) Ink.Accent.copy(alpha = 0.6f) else Ink.Line, tween(140), label = "edge")
    val tilt by animateFloatAsState(if (hover.isOn()) -6f else 0f, tween(200), label = "tilt")
    Column(
        modifier.clip(CardShape).background(Ink.Raised).border(1.dp, edge, CardShape).hoverable(hover.source).clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand).padding(16.dp),
    ) {
        Box(
            Modifier.size(38.dp).graphicsLayer { rotationZ = tilt }.clip(Corner).background(Ink.Picked).border(1.dp, Ink.Accent.copy(alpha = 0.35f), Corner),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(20.dp), tint = Ink.Accent) }
        Heading(title, Modifier.padding(top = 16.dp), size = 22, dot = false)
        Text(about, Modifier.padding(top = 1.dp), style = Ink.small.copy(color = Ink.Text3), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
