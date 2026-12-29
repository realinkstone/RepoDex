package com.repodex.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// The RepoDex mark: an index card with a red seal. It has its own colors, so draw it with no tint.
object Mark {
    private val paper = SolidColor(Color(0xFFF8F3E7))
    private val seal = SolidColor(Color(0xFFB5342A))
    private val dark = SolidColor(Color(0xFF14110D))

    // The mark alone, for the dark bars of the app.
    val plain: ImageVector by lazy { draw("RepoDexMark", 52f, tile = false) }

    // The mark on its dark tile, for the window and the tray, which can be light or dark.
    val tile: ImageVector by lazy { draw("RepoDexIcon", 72f, tile = true) }

    // The card and seal are drawn around the point 34, 34.5, which goes to the middle of a square of the given side.
    private fun draw(name: String, side: Float, tile: Boolean): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, side, side).apply {
            if (tile) addPath(nodes("M16 0H56A16 16 0 0 1 72 16V56A16 16 0 0 1 56 72H16A16 16 0 0 1 0 56V16A16 16 0 0 1 16 0Z"), fill = dark)
            addGroup(translationX = side / 2 - 34f, translationY = side / 2 - 34.5f)
            addPath(
                nodes("M9 17a4 4 0 0 1 4 -4h14a4 4 0 0 1 3.4 1.9L33 19h18a5 5 0 0 1 5 5V35.644A12.5 12.5 0 0 0 38.644 53H14a5 5 0 0 1 -5 -5Z"),
                fill = paper,
            )
            addPath(nodes("M17 29h20M17 37h13"), stroke = dark, strokeLineWidth = 3f, strokeLineCap = StrokeCap.Round)
            addPath(nodes("M39 46a10 10 0 1 0 20 0a10 10 0 1 0 -20 0Z"), fill = seal)
            clearGroup()
        }.build()

    private fun nodes(path: String) = PathParser().parsePathString(path).toNodes()
}
