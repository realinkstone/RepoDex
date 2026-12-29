package com.repodex.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asSkiaPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.skiaCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.repodex.core.PrefsStore
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.ptr.IntByReference
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Paint
import java.util.concurrent.TimeUnit
import kotlin.math.hypot

private val FallCurve = CubicBezierEasing(0.55f, 0f, 0.9f, 0.45f)
private val SplatCurve = CubicBezierEasing(0f, 0f, 0.58f, 1f)
private val RevealCurve = CubicBezierEasing(0.22f, 0.8f, 0.24f, 1f)
private const val DropShape = "M12 1.5C12 1.5 3 12.2 3 18.6a9 9 0 0 0 18 0C21 12.2 12 1.5 12 1.5z"

// The change between light and dark, the same one the Inkstone website has.
object ThemeChange {
    // True while a drop falls or its ink spreads. The switch waits for it.
    var running: Boolean by mutableStateOf(false)
        internal set

    fun toggle() {
        if (running) return
        PrefsStore.update { it.copy(theme = if (Ink.dark) "light" else "dark") }
    }
}

// Draws the app, and when the theme changes lets a drop of the new color fall to the middle. The new theme floods out from there.
@Composable
fun InkDrop(dark: Boolean, content: @Composable () -> Unit) {
    val layer = rememberGraphicsLayer()
    val shape = remember { PathParser().parsePathString(DropShape).toPath() }
    val fall = remember { Animatable(0f) }
    val splat = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }
    var recording by remember { mutableStateOf(false) }
    var before by remember { mutableStateOf<ImageBitmap?>(null) }
    var dropping by remember { mutableStateOf(false) }
    val want by rememberUpdatedState(dark)

    LaunchedEffect(Unit) {
        snapshotFlow { want }.collect { next ->
            if (next == Ink.dark) return@collect
            if (Motion.reduced) {
                Ink.dark = next
                return@collect
            }
            ThemeChange.running = true
            try {
                recording = true
                repeat(2) { withFrameNanos { } }
                val picture = runCatching { layer.toImageBitmap() }.getOrNull()
                recording = false
                fall.snapTo(0f)
                splat.snapTo(0f)
                reveal.snapTo(0f)
                dropping = true
                fall.animateTo(1f, tween(520, easing = FallCurve))
                splat.animateTo(1f, tween(110, easing = SplatCurve))
                before = picture
                Ink.dark = next
                dropping = false
                reveal.animateTo(1f, tween(760, easing = RevealCurve))
            } finally {
                Ink.dark = next
                recording = false
                before = null
                dropping = false
                ThemeChange.running = false
            }
        }
    }

    Box(
        Modifier.fillMaxSize().drawWithContent {
            if (recording) {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            } else {
                drawContent()
            }
            before?.let { old ->
                val radius = lerp(14.dp.toPx(), hypot(size.width / 2, size.height / 2) + 1f, reveal.value)
                val hole = Path().apply { addOval(Rect(center, radius)) }
                clipPath(hole, ClipOp.Difference) { drawImage(old) }
            }
            if (dropping) drop(shape, fall.value, splat.value)
        },
    ) { content() }
}

// The drop on its way down, longer as it falls and flat when it lands.
private fun DrawScope.drop(shape: Path, fall: Float, splat: Float) {
    val one = 1.dp.toPx()
    val middle = size.height / 2 / one
    val top = lerp(lerp(-60f, middle - 30f, fall), middle - 18f, splat)
    val wide = lerp(lerp(0.85f, 0.8f, fall), 1.5f, splat)
    val tall = lerp(lerp(1f, 1.22f, fall), 0.45f, splat)
    val next = if (Ink.dark) InkColors.Light else InkColors.Dark
    withTransform({
        translate(size.width / 2 - 12f * one, top * one)
        scale(one, one, Offset.Zero)
        scale(wide, tall, Offset(12f, 15f))
    }) {
        drawIntoCanvas { canvas ->
            val shade = Paint().apply {
                color = 0x47000000
                maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 3f)
            }
            canvas.skiaCanvas.save()
            canvas.skiaCanvas.translate(0f, 2f)
            canvas.skiaCanvas.drawPath(shape.asSkiaPath(), shade)
            canvas.skiaCanvas.restore()
        }
        drawPath(shape, next.page)
    }
}

private interface User32Motion : Library {
    fun SystemParametersInfoW(action: Int, param: Int, value: IntByReference, flags: Int): Boolean
}

// Whether the system asks apps to move less. The theme then changes with no drop.
object Motion {
    private const val ClientAreaAnimation = 0x1042

    @Volatile
    var reduced: Boolean = false
        private set

    // Asks the system, off the window thread.
    fun read() {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        reduced = runCatching {
            when {
                "mac" in os -> {
                    val asked = ProcessBuilder("defaults", "read", "com.apple.universalaccess", "reduceMotion").redirectErrorStream(true).start()
                    asked.waitFor(3, TimeUnit.SECONDS) && asked.inputStream.bufferedReader().readText().trim() == "1"
                }
                "win" in os -> {
                    val on = IntByReference(1)
                    Native.load("user32", User32Motion::class.java).SystemParametersInfoW(ClientAreaAnimation, 0, on, 0) && on.value == 0
                }
                else -> false
            }
        }.getOrDefault(false)
    }
}
