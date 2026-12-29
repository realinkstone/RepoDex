package com.repodex.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.repodex.core.Alerts
import com.repodex.core.Browser
import com.repodex.core.Engine
import com.repodex.ui.AppState
import com.repodex.ui.Appearance
import com.repodex.ui.Body
import com.repodex.ui.Corner
import com.repodex.ui.Field
import com.repodex.ui.Files
import com.repodex.ui.HLine
import com.repodex.ui.Heading
import com.repodex.ui.Ink
import com.repodex.ui.InkIcons
import com.repodex.ui.InkToggle
import com.repodex.ui.Label
import com.repodex.ui.Panel
import com.repodex.ui.RailChoice
import com.repodex.ui.ScreenBar
import com.repodex.ui.screens.CodeLookSettings
import com.repodex.ui.screens.LookSettings
import com.repodex.ui.screens.ThemeSettings

// One page of settings. Words lists every setting on it, so search finds the page by any of them.
private class Section(val title: String, val icon: ImageVector, val about: String, val words: String, val content: @Composable ColumnScope.(AppState) -> Unit)

private val Sections = listOf(
    Section("Appearance", InkIcons.Drop, "Light and dark, sizes, fonts and the screen RepoDex opens on.", "theme light dark color size scale zoom text font start screen open on") { ThemeSettings(); LookSettings(); StartSettings() },
    Section("Editor", InkIcons.Code, "Typing help, indent, saving and the code font.", "autocomplete suggestions complete words brackets quotes close tab indent spaces auto save run again file changes font size keys shortcuts") {
        CodeLookSettings()
        EditorSettings()
    },
    Section("Checks and schedule", InkIcons.Clock, "Checking every source, by hand or on a timer.", "timer schedule hours parallel at once full check retry tray") { ScheduleSettings() },
    Section("Alerts", InkIcons.Bell, "Who hears about a source that breaks or works again.", "notice notification broken fixed ntfy discord webhook test") { AlertSettings(it) },
    Section("Engine", InkIcons.Chip, "How sources run: time limits and requests.", "timeout call source user agent requests network log keep") { EngineSettings() },
    Section("Browser", InkIcons.Globe, "The hidden browser for bot checks and executeInWebView.", "browser helper repodex-web chrome edge webview bot check cloudflare") { BrowserSettings() },
    Section("Files and data", InkIcons.Folder, "Where repositories and RepoDex's own data live.", "folder workspace repositories data backups settings file reset export import save load") { DataSettings() },
    Section("AI and command line", InkIcons.Robot, "Local access for AI tools and scripts, on this computer only.", "mcp ai claude command line cli tools scripts") { AccessSettings() },
    Section("About", InkIcons.Info, "Versions and paths.", "version java about paths license") { AboutSettings() },
)

@Composable
fun SettingsScreen(app: AppState) {
    var picked by rememberSaveable { mutableStateOf(Sections.first().title) }
    var query by rememberSaveable { mutableStateOf("") }
    val words = query.lowercase().split(' ').filter { it.isNotBlank() }
    val found = if (words.isEmpty()) Sections else Sections.filter { s -> "${s.title} ${s.about} ${s.words}".lowercase().let { all -> words.all { it in all } } }
    Column(Modifier.fillMaxSize()) {
        ScreenBar("Settings", "Saved as you change them") {
            Field(query, { query = it }, Modifier.width(260.dp), placeholder = "Search settings", search = true)
        }
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(232.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 26.dp, end = 10.dp, top = 6.dp, bottom = 20.dp)) {
                Sections.forEach { s ->
                    RailChoice(s.title, words.isEmpty() && s.title == picked, icon = s.icon, dim = s !in found) { picked = s.title; query = "" }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 26.dp, bottom = 24.dp)) {
                val shown = if (words.isEmpty()) Sections.filter { it.title == picked } else found
                if (shown.isEmpty()) Body("No setting matches \"$query\".", color = Ink.Text3)
                shown.forEach { s ->
                    Column(Modifier.widthIn(max = 820.dp)) {
                        Heading(s.title, size = 26)
                        Body(s.about, Modifier.padding(top = 1.dp, bottom = 12.dp), color = Ink.Text2)
                        Panel(Modifier.fillMaxWidth(), padding = 18.dp) { s.content(this, app) }
                        Spacer(Modifier.height(26.dp))
                    }
                }
            }
        }
    }
}

// One setting: its name and what it does on the left, the control on the right. Wide puts the control under it.
@Composable
fun Setting(title: String, about: String = "", wide: Boolean = false, control: @Composable RowScope.() -> Unit) {
    if (wide) {
        Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
            Body(title)
            if (about.isNotBlank()) Body(about, color = Ink.Text3)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), content = control)
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Body(title)
                if (about.isNotBlank()) Body(about, color = Ink.Text3)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp), content = control)
        }
    }
}

// An on or off setting. The whole row is the switch.
@Composable
fun Toggle(title: String, about: String = "", checked: Boolean, onChange: (Boolean) -> Unit) {
    Box(Modifier.fillMaxWidth().clip(Corner).clickable { onChange(!checked) }) {
        Setting(title, about) { InkToggle(checked) }
    }
}

// A thin line between groups inside one page, with a small heading.
@Composable
fun Group(title: String) {
    HLine(Modifier.padding(top = 14.dp, bottom = 14.dp))
    Label(title)
}
