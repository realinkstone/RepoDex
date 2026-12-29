package com.repodex.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

private val Spring = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

// The switch between light and dark. A press lets the drop fall.
@Composable
fun ThemeSwitch(modifier: Modifier = Modifier) {
    val dark = Ink.dark
    val hover = rememberHover()
    val at by animateDpAsState(if (dark) 18.dp else 0.dp, tween(400, easing = Spring), label = "knob")
    // The sun and moon turn in only once the switch was used, not when the app opens.
    val turn = remember { Animatable(1f) }
    var last by remember { mutableStateOf(dark) }
    LaunchedEffect(dark) {
        if (dark == last) return@LaunchedEffect
        last = dark
        turn.snapTo(0f)
        turn.animateTo(1f, tween(550, easing = Spring))
    }
    Tip(if (dark) "Light theme" else "Dark theme") {
        Box(
            modifier.width(42.dp).height(24.dp).clip(PillShape).background(Ink.Neutral).border(1.dp, fadeTo(if (hover.isOn()) Ink.Accent else Ink.Line2, 160), PillShape)
                .hoverable(hover.source).clickable(role = Role.Switch, onClickLabel = "Change the theme") { ThemeChange.toggle() }
                .pointerHoverIcon(PointerIcon.Hand).padding(2.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.offset(x = at).size(20.dp).shadow(1.dp, CircleShape).clip(CircleShape).background(Ink.Raised), contentAlignment = Alignment.Center) {
                Icon(
                    if (dark) InkIcons.Moon else InkIcons.Sun,
                    if (dark) "Dark" else "Light",
                    Modifier.size(12.dp).graphicsLayer {
                        rotationZ = lerp(-140f, 0f, turn.value)
                        val grown = lerp(0.3f, 1f, turn.value)
                        scaleX = grown
                        scaleY = grown
                    },
                    tint = Ink.Text1,
                )
            }
        }
    }
}
