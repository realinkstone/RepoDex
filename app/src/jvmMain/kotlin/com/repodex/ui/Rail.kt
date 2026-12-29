package com.repodex.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp

val RailShape = RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)

// The hairline a list hangs on, with a red stroke that grows on it beside the picked line.
@Composable
fun Modifier.railMark(picked: Boolean): Modifier {
    val grown by animateFloatAsState(if (picked) 1f else 0f, tween(220), label = "mark")
    val line = Ink.Line2
    val seal = Ink.Accent
    return drawBehind {
        drawLine(line, Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx())
        val height = (size.height - 14.dp.toPx()) * grown
        if (height > 0f) drawLine(seal, Offset(0f, (size.height - height) / 2), Offset(0f, (size.height + height) / 2), 2.dp.toPx(), StrokeCap.Round)
    }
}
