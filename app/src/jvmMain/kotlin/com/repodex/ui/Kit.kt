package com.repodex.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The tones a pill or a stamp can take. The colors come from the theme on every use.
enum class Tone {
    Ok,
    Bad,
    Warn,
    Accent,
    Off,
    ;

    val fg: Color
        get() = when (this) {
            Ok -> Ink.Ok
            Bad -> Ink.Bad
            Warn -> Ink.Warn
            Accent -> Ink.Accent
            Off -> Ink.Text2
        }
    val bg: Color get() = if (this == Off) Ink.Neutral else fg.copy(alpha = 0.11f)
}

val Corner = RoundedCornerShape(10.dp)
val CardShape = RoundedCornerShape(16.dp)
val PillShape = RoundedCornerShape(percent = 50)
private val StampShape = RoundedCornerShape(5.dp)

// The room a Mac keeps at the top for the three window buttons, which sit on the app's own paper.
val TopInset: Dp = if (Keys.mac) 26.dp else 0.dp

@Composable
fun Pill(text: String, tone: Tone, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.clip(PillShape).background(tone.bg).padding(horizontal = 9.dp, vertical = 2.dp),
        style = Ink.small.copy(color = tone.fg, fontSize = Ink.label.fontSize * 1.1f),
        maxLines = 1,
    )
}

// A result, pressed on like a name seal: square corners, a line around it and small capitals.
@Composable
fun Stamp(text: String, tone: Tone, modifier: Modifier = Modifier) {
    val color = if (tone == Tone.Off) Ink.Text3 else tone.fg
    Text(
        text.uppercase(),
        modifier.clip(StampShape).background(color.copy(alpha = 0.07f)).border(1.dp, color.copy(alpha = 0.45f), StampShape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        style = Ink.label.copy(color = color, fontSize = Ink.label.fontSize * 0.95f),
        maxLines = 1,
    )
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier.padding(bottom = 7.dp), style = Ink.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Mono(text: String, modifier: Modifier = Modifier, color: Color = Ink.Text1, maxLines: Int = Int.MAX_VALUE) {
    Text(text, modifier, style = Ink.code.copy(color = color), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Body(text: String, modifier: Modifier = Modifier, color: Color = Ink.Text1, maxLines: Int = Int.MAX_VALUE) {
    Text(text, modifier, style = Ink.body.copy(color = color), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

// A heading in serif that ends in a red dot, the way the pages of the Inkstone website do.
@Composable
fun Heading(text: String, modifier: Modifier = Modifier, size: Int = 24, dot: Boolean = true) {
    val seal = Ink.Accent
    Text(
        buildAnnotatedString {
            append(text)
            if (dot) withStyle(SpanStyle(color = seal)) { append(".") }
        },
        modifier,
        style = Ink.serif(size),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

// A sheet of paper laid on the page.
@Composable
fun Panel(modifier: Modifier = Modifier, padding: Dp = 14.dp, border: Color = Ink.Line, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.clip(CardShape).background(Ink.Raised).border(1.dp, border, CardShape).padding(padding), content = content)
}

// One number of a strip of figures.
class Figure(val label: String, val value: String, val color: Color? = null, val onClick: (() -> Unit)? = null)

// Numbers side by side on one sheet, with a hairline between them.
@Composable
fun Figures(figures: List<Figure>, modifier: Modifier = Modifier, size: Int = 30) {
    Row(modifier.fillMaxWidth().clip(CardShape).background(Ink.Raised).border(1.dp, Ink.Line, CardShape).height((size * 1.12f + 44).dp)) {
        figures.forEachIndexed { at, figure ->
            if (at > 0) VLine(Modifier.padding(vertical = 14.dp))
            val hover = rememberHover()
            Column(
                Modifier.weight(1f).fillMaxHeight().background(if (figure.onClick != null) hover.fill(Color.Transparent, Ink.Neutral) else Color.Transparent)
                    .hoverable(hover.source).clickable(enabled = figure.onClick != null) { figure.onClick?.invoke() }.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(figure.value, style = Ink.serif(size).copy(color = figure.color ?: Ink.Text1), maxLines = 1)
                Text(figure.label.uppercase(), Modifier.padding(top = 3.dp), style = Ink.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// How far something is, as a line of red ink.
@Composable
fun InkProgress(part: Float, modifier: Modifier = Modifier) {
    val shown by animateFloatAsState(part.coerceIn(0f, 1f), tween(240), label = "progress")
    Box(modifier.fillMaxWidth().height(3.dp).clip(PillShape).background(Ink.Line2)) {
        Box(Modifier.fillMaxWidth(shown).fillMaxHeight().clip(PillShape).background(Ink.Accent))
    }
}

@Composable
fun KitButton(
    text: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val hover = rememberHover()
    val pressed by hover.source.collectIsPressedAsState()
    val shrink by animateFloatAsState(if (pressed) 0.96f else 1f, tween(120), label = "press")
    val fg = when {
        !enabled -> Ink.Text3
        primary -> Ink.OnAccent
        else -> Ink.Text1
    }
    val fill = when {
        primary && enabled -> hover.fill(Ink.Accent, Ink.AccentHover)
        primary -> Ink.Neutral
        enabled -> hover.fill(Ink.Raised, Ink.Neutral)
        else -> Color.Transparent
    }
    Row(
        modifier
            .graphicsLayer { scaleX = shrink; scaleY = shrink }
            .clip(PillShape)
            .background(fill)
            .border(1.dp, if (primary) Color.Transparent else Ink.Line2, PillShape)
            .hoverable(hover.source)
            .clickable(hover.source, null, enabled = enabled, onClick = onClick)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .heightIn(min = 30.dp)
            .padding(horizontal = 13.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(15.dp), tint = fg)
        Text(text, style = Ink.action.copy(color = fg), maxLines = 1)
    }
}

// The on and off control: a pill with a round knob, red while on.
@Composable
fun InkToggle(checked: Boolean, modifier: Modifier = Modifier) {
    val at by animateDpAsState(if (checked) 16.dp else 0.dp, tween(180), label = "knob")
    val fill by animateColorAsState(if (checked) Ink.Accent else Ink.Neutral, tween(180), label = "track")
    Box(modifier.width(38.dp).height(22.dp).clip(PillShape).background(fill).border(1.dp, if (checked) Color.Transparent else Ink.Line2, PillShape).padding(3.dp)) {
        Box(Modifier.offset(x = at).size(16.dp).clip(CircleShape).background(if (checked) Ink.OnAccent else Ink.Text3))
    }
}

@Composable
fun Switch(label: String, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(modifier.fillMaxWidth().clip(Corner).clickable { onChange(!checked) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Body(label, Modifier.weight(1f), color = Ink.Text3)
        InkToggle(checked)
    }
}

// The head of a screen: its name in serif with what it shows under it, and its actions on the right.
@Composable
fun ScreenBar(title: String, subtitle: String = "", trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 26.dp, end = 22.dp, top = 14.dp + TopInset, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Heading(title, size = 30)
            if (subtitle.isNotEmpty()) Text(subtitle, Modifier.padding(top = 1.dp), style = Ink.small.copy(color = Ink.Text3), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = trailing)
    }
}

@Composable
fun HLine(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
}

@Composable
fun VLine(modifier: Modifier = Modifier) {
    Box(modifier.width(1.dp).fillMaxHeight().background(Ink.Line))
}

// One of a few options side by side. The picked one is a drop of ink.
@Composable
fun Choice(text: String, picked: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val hover = rememberHover()
    val fill by animateColorAsState(if (picked) Ink.Text1 else if (hover.isOn()) Ink.Neutral else Color.Transparent, tween(140), label = "choice")
    Text(
        text,
        modifier
            .clip(PillShape)
            .background(fill)
            .hoverable(hover.source)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        style = Ink.action.copy(color = if (picked) Ink.Surface else Ink.Text2),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

// One line of a list to pick from, hung on a rail. The picked one gets a red mark on the rail and a wash of red.
@Composable
fun RailChoice(text: String, picked: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, dim: Boolean = false, onClick: () -> Unit) {
    val hover = rememberHover()
    Row(modifier.fillMaxWidth().railMark(picked), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.fillMaxWidth().padding(start = 1.dp).clip(RailShape).background(if (picked) Ink.Picked else hover.fill(Color.Transparent, Ink.Neutral))
                .hoverable(hover.source).clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = if (picked) Ink.Accent else if (dim) Ink.Line2 else Ink.Text3)
            Text(
                text,
                style = Ink.body.copy(color = if (picked) Ink.Text1 else if (dim) Ink.Text3 else Ink.Text2, fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    mono: Boolean = false,
    singleLine: Boolean = true,
    search: Boolean = false,
    onDone: (() -> Unit)? = null,
) {
    val style: TextStyle = if (mono) Ink.code else Ink.body
    val shape = if (search) PillShape else Corner
    val state = rememberTextFieldState(value)
    val latest by rememberUpdatedState(onChange)
    val touch = remember { MutableInteractionSource() }
    val focused by touch.collectIsFocusedAsState()
    val edge by animateColorAsState(if (focused) Ink.Accent.copy(alpha = 0.7f) else Ink.Line2, tween(120), label = "edge")
    LaunchedEffect(value) { if (state.text.toString() != value) state.setTextAndPlaceCursorAtEnd(value) }
    LaunchedEffect(state) { snapshotFlow { state.text.toString() }.collect { latest(it) } }
    BasicTextField(
        state = state,
        modifier = modifier,
        textStyle = style,
        interactionSource = touch,
        cursorBrush = SolidColor(Ink.Accent),
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(),
        keyboardOptions = KeyboardOptions(imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default),
        onKeyboardAction = { onDone?.invoke() },
        decorator = { inner ->
            Row(
                Modifier.clip(shape).background(Ink.Raised).border(1.dp, edge, shape).padding(horizontal = if (search) 13.dp else 10.dp, vertical = 6.dp),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (search) Icon(InkIcons.Search, null, Modifier.size(15.dp), tint = Ink.Text3)
                Box(Modifier.weight(1f)) {
                    if (state.text.isEmpty()) Text(placeholder, style = style.copy(color = Ink.Text3), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            }
        },
    )
}
