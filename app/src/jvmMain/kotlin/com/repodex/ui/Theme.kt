package com.repodex.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.platform.SystemFont
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.repodex.core.Prefs
import com.repodex.core.PrefsStore
import java.awt.GraphicsEnvironment

// The colors of code, one set for each theme.
@Immutable
class CodeColors(
    val keyword: Color,
    val text: Color,
    val number: Color,
    val comment: Color,
    val call: Color,
    val property: Color,
    val constant: Color,
)

// One theme: the paper, the ink on it and the red seal.
@Immutable
class InkColors(
    val page: Color,
    val side: Color,
    val well: Color,
    val tile: Color,
    val soft: Color,
    val line: Color,
    val line2: Color,
    val text1: Color,
    val text2: Color,
    val text3: Color,
    val seal: Color,
    val sealHover: Color,
    val onSeal: Color,
    val ok: Color,
    val bad: Color,
    val warn: Color,
    val mark: Color,
    val scrim: Color,
    val code: CodeColors,
) {
    companion object {
        // Cream paper with sumi ink.
        val Light = InkColors(
            page = Color(0xFFF8F3E7),
            side = Color(0xFFF1EAD9),
            well = Color(0xFFF4EDDD),
            tile = Color(0xFFFFFCF4),
            soft = Color(0xFFEDE4D0),
            line = Color(0x1F1A1712),
            line2 = Color(0x331A1712),
            text1 = Color(0xFF1A1712),
            text2 = Color(0xFF5B5447),
            text3 = Color(0xFF756C5A),
            seal = Color(0xFFB5342A),
            sealHover = Color(0xFF9E2A21),
            onSeal = Color(0xFFFFF8EC),
            ok = Color(0xFF18794E),
            bad = Color(0xFFB8272C),
            warn = Color(0xFF8A5419),
            mark = Color(0x4DE2A33B),
            scrim = Color(0x661A1712),
            code = CodeColors(
                keyword = Color(0xFFB02A3C),
                text = Color(0xFF1F5B45),
                number = Color(0xFF1F5FA8),
                comment = Color(0xFF7A715F),
                call = Color(0xFF6A3FA8),
                property = Color(0xFF1F5FA8),
                constant = Color(0xFF9A5212),
            ),
        )

        // The warm black of the ink stone, with words the color of paper.
        val Dark = InkColors(
            page = Color(0xFF100E0B),
            side = Color(0xFF0B0A08),
            well = Color(0xFF0B0A08),
            tile = Color(0xFF18150F),
            soft = Color(0xFF221E17),
            line = Color(0x1AF3ECDC),
            line2 = Color(0x2EF3ECDC),
            text1 = Color(0xFFF3ECDC),
            text2 = Color(0xFFB3A995),
            text3 = Color(0xFF8C8372),
            seal = Color(0xFFE0503F),
            sealHover = Color(0xFFEF6A58),
            onSeal = Color(0xFF100E0B),
            ok = Color(0xFF4CC38A),
            bad = Color(0xFFF66F81),
            warn = Color(0xFFF0B25A),
            mark = Color(0x40F9B44E),
            scrim = Color(0x99000000),
            code = CodeColors(
                keyword = Color(0xFFF08A7B),
                text = Color(0xFFA9C99A),
                number = Color(0xFF8FBBE8),
                comment = Color(0xFF7F7767),
                call = Color(0xFFC7A9F0),
                property = Color(0xFF9CC4EA),
                constant = Color(0xFFE9B872),
            ),
        )
    }
}

// The colors and type of the app. Each is read from the theme on every use, so a change of theme shows at once.
object Ink {
    // True while the dark theme shows. Only the theme and its ink drop set it.
    var dark: Boolean by mutableStateOf(true)
        internal set

    val colors: InkColors get() = if (dark) InkColors.Dark else InkColors.Light

    val Bg: Color get() = colors.well
    val Side: Color get() = colors.side
    val Surface: Color get() = colors.page
    val Raised: Color get() = colors.tile
    val Line: Color get() = colors.line
    val Line2: Color get() = colors.line2
    val Neutral: Color get() = colors.soft
    val Picked: Color get() = colors.seal.copy(alpha = if (dark) 0.16f else 0.10f)
    val Text1: Color get() = colors.text1
    val Text2: Color get() = colors.text2
    val Text3: Color get() = colors.text3
    val Accent: Color get() = colors.seal
    val AccentHover: Color get() = colors.sealHover
    val OnAccent: Color get() = colors.onSeal
    val Ok: Color get() = colors.ok
    val Bad: Color get() = colors.bad
    val Warn: Color get() = colors.warn
    val Mark: Color get() = colors.mark
    val Scrim: Color get() = colors.scrim

    val mono: FontFamily get() = Appearance.codeFamily
    val body: TextStyle get() = TextStyle(color = Text1, fontSize = 13.sp, lineHeight = 19.sp, fontFamily = Appearance.uiFamily)
    val small: TextStyle get() = TextStyle(color = Text2, fontSize = 12.sp, lineHeight = 17.sp, fontFamily = Appearance.uiFamily)
    val action: TextStyle get() = small.copy(fontWeight = FontWeight.Medium)
    val code: TextStyle get() = TextStyle(color = Text1, fontSize = 12.sp, lineHeight = 18.sp, fontFamily = mono)

    // The small capitals over a group. Callers pass the words as written.
    val label: TextStyle
        get() = TextStyle(color = Text3, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.10.em, fontFamily = Fonts.mono, fontWeight = FontWeight.Medium)

    // Page titles, headings and figures.
    fun serif(size: Int): TextStyle =
        TextStyle(color = Text1, fontSize = size.sp, lineHeight = (size * 1.12f).sp, letterSpacing = (-0.015).em, fontFamily = Fonts.serif)
}

// The three Inkstone faces, which come with the app. Their licenses sit beside them.
object Fonts {
    val serif: FontFamily = FontFamily(
        Font("fonts/instrument_serif.ttf", FontWeight.Normal),
        Font("fonts/instrument_serif_italic.ttf", FontWeight.Normal, FontStyle.Italic),
    )
    val sans: FontFamily = FontFamily(
        Font("fonts/inter_regular.ttf", FontWeight.Normal),
        Font("fonts/inter_medium.ttf", FontWeight.Medium),
        Font("fonts/inter_semibold.ttf", FontWeight.SemiBold),
    )
    val mono: FontFamily = FontFamily(
        Font("fonts/plex_mono_regular.ttf", FontWeight.Normal),
        Font("fonts/plex_mono_medium.ttf", FontWeight.Medium),
    )
}

// The fonts and sizes picked in Appearance, kept as state so every text that reads them follows a change.
object Appearance {
    var uiFamily: FontFamily by mutableStateOf(Fonts.sans)
        private set
    var codeFamily: FontFamily by mutableStateOf(Fonts.mono)
        private set
    var codeSize: Int by mutableIntStateOf(13)
        private set

    // The font families on this computer, for the pickers.
    val installed: List<String> by lazy { GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames.toList() }

    internal fun follow(prefs: Prefs) {
        uiFamily = familyOf(prefs.uiFont) ?: Fonts.sans
        codeFamily = familyOf(prefs.codeFont) ?: Fonts.mono
        codeSize = prefs.codeSize.coerceIn(9, 28)
    }

    @OptIn(ExperimentalTextApi::class)
    private fun familyOf(name: String): FontFamily? =
        name.trim().takeIf { it.isNotEmpty() && it in installed }?.let { FontFamily(SystemFont(it)) }
}

// The theme picked in Settings, or the one of the system.
@Composable
private fun wantsDark(prefs: Prefs): Boolean = when (prefs.theme) {
    "light" -> false
    "dark" -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun RepoDexTheme(content: @Composable () -> Unit) {
    val prefs by PrefsStore.prefs.collectAsState()
    val dark = wantsDark(prefs)
    remember { Ink.dark = dark }
    SideEffect { Appearance.follow(prefs) }
    val base = LocalDensity.current
    val density = remember(base, prefs.uiScale, prefs.textScale) {
        Density(base.density * prefs.uiScale.coerceIn(75, 200) / 100f, base.fontScale * prefs.textScale.coerceIn(75, 200) / 100f)
    }
    val plain = if (Ink.dark) darkColorScheme() else lightColorScheme()
    val scheme = plain.copy(
        primary = Ink.Accent,
        onPrimary = Ink.OnAccent,
        background = Ink.Surface,
        surface = Ink.Surface,
        surfaceVariant = Ink.Raised,
        onSurface = Ink.Text1,
        onSurfaceVariant = Ink.Text2,
        outline = Ink.Line2,
        outlineVariant = Ink.Line,
        error = Ink.Bad,
        surfaceContainer = Ink.Raised,
        surfaceContainerHigh = Ink.Raised,
        surfaceContainerHighest = Ink.Neutral,
    )
    CompositionLocalProvider(LocalDensity provides density) {
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(LocalRippleConfiguration provides RippleConfiguration(Ink.Accent, Touch)) { InkDrop(dark, content) }
        }
    }
}

// Every control draws its own hover, so the press is all that is left to the ripple.
private val Touch = RippleAlpha(draggedAlpha = 0f, focusedAlpha = 0.08f, hoveredAlpha = 0f, pressedAlpha = 0.10f)
