package com.repodex.ui.screens

import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.repodex.engine.check.PictureHeaders
import com.repodex.engine.net.HttpRules
import com.repodex.engine.runtime.CallResult
import com.repodex.engine.runtime.LogLevel
import com.repodex.engine.shape.Severity
import com.repodex.core.PrefsStore
import com.repodex.core.SourceSession
import com.repodex.ui.AppState
import com.repodex.ui.Body
import com.repodex.ui.Choice
import com.repodex.ui.Corner
import com.repodex.ui.HLine
import com.repodex.ui.Ink
import com.repodex.ui.KitButton
import com.repodex.ui.Label
import com.repodex.ui.Mono
import com.repodex.ui.Pill
import com.repodex.ui.Tone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private val pretty = Json { prettyPrint = true }

// A button to the line a stack points at, the first one inside the source file.
@Composable
fun StackLink(app: AppState, text: String, file: java.io.File?) {
    val f = file ?: return
    val line = Regex(Regex.escape(f.name) + ":(\\d+)").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: return
    KitButton("Open ${f.name} at line $line", Icons.Outlined.Code, Modifier.padding(top = 8.dp)) { app.edit(f, line) }
}

@Composable
fun ResultPane(app: AppState, session: SourceSession, modifier: Modifier) {
    val play = app.play
    val result = play.result
    Column(modifier.fillMaxWidth().padding(10.dp)) {
        if (result == null) {
            com.repodex.ui.EmptyState(
                androidx.compose.material.icons.Icons.Outlined.PlayCircleOutline,
                "Nothing run yet",
                com.repodex.ui.Keys.say("Pick a method on the left and press Run, or Ctrl+Enter. Results show the way an app would show them, with every field problem listed."),
            )
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when (val call = result.call) {
                is CallResult.Value -> {
                    Pill(describe(call.value), Tone.Ok)
                    Pill("${call.millis} ms", Tone.Ok)
                    if (call.promised && result.method == PlayMethod.Custom) Pill("returned a promise", Tone.Off)
                }
                is CallResult.Failure -> Pill(if (call.timedOut) "timed out" else "threw", Tone.Bad)
                is CallResult.Missing -> Pill("no such method", Tone.Bad)
            }
            val fails = result.issues.count { it.severity == Severity.Fail }
            val warns = result.issues.count { it.severity == Severity.Warn }
            if (fails > 0) Pill("$fails problems", Tone.Bad)
            if (warns > 0) Pill("$warns warnings", Tone.Warn)
            Box(Modifier.weight(1f))
            listOf("Rendered", "JSON", "Issues").forEachIndexed { i, name -> Choice(name, play.view == i) { play.view = i } }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
            when (val call = result.call) {
                is CallResult.Failure -> SelectionContainer {
                    Column {
                        Body(call.message, color = Ink.Bad)
                        call.stack?.takeIf { it.isNotBlank() }?.let { Mono(it, Modifier.padding(top = 6.dp), color = Ink.Text2) }
                        StackLink(app, listOfNotNull(call.message, call.stack).joinToString("\n"), session.source.file)
                    }
                }
                is CallResult.Missing -> Body("The source has no ${call.method}.", color = Ink.Bad)
                is CallResult.Value -> when (play.view) {
                    1 -> JsonView(call.value)
                    2 -> IssuesView(result)
                    else -> Rendered(app, session, result, call.value)
                }
            }
        }
    }
}

@Composable
private fun Rendered(app: AppState, session: SourceSession, result: PlayResult, value: JsonElement) {
    val play = app.play
    when (result.method) {
        PlayMethod.Browse, PlayMethod.Search -> TitleGrid(value, play.metadata != null, onNext = { play.run(app.scope, session, result.method, nextPage = true) }) { id ->
            play.mangaId = id
            play.run(app.scope, session, PlayMethod.Details)
        }
        PlayMethod.Genres -> GenreList(value) { id ->
            play.genre = id
            play.run(app.scope, session, PlayMethod.Browse)
        }
        PlayMethod.Details -> DetailsView(value, onChapters = { play.run(app.scope, session, PlayMethod.Chapters) }) { volumes ->
            play.mangaId = volumes
            play.run(app.scope, session, PlayMethod.Chapters)
        }
        PlayMethod.Chapters -> ChapterList(value) { id ->
            play.chapterId = id
            play.run(app.scope, session, if (session.source.entry.isVideo) PlayMethod.Videos else PlayMethod.Open)
        }
        PlayMethod.Open -> PagesView(value, result.referer, session.source.entry.isProse)
        PlayMethod.Videos -> VideosView(value)
        else -> JsonView(value)
    }
}

@Composable
fun JsonView(value: JsonElement) {
    val lines = remember(value) { pretty.encodeToString(JsonElement.serializer(), value).lines() }
    SelectionContainer {
        LazyColumn(Modifier.fillMaxSize()) {
            items(lines.size) { i -> Mono(lines[i], maxLines = 1) }
        }
    }
}

@Composable
private fun IssuesView(result: PlayResult) {
    if (result.issues.isEmpty()) return Body("No field problems. Every field the apps read has the right name and type.", color = Ink.Ok)
    LazyColumn(Modifier.fillMaxSize()) {
        items(result.issues) { issue ->
            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(issue.severity.name.lowercase(), if (issue.severity == Severity.Fail) Tone.Bad else Tone.Warn)
                Mono(issue.path.ifEmpty { "result" }, color = Ink.Text2)
                Body(issue.message)
            }
        }
    }
}

@Composable
fun SourceImage(url: String?, referer: String?, modifier: Modifier, crop: Boolean = true) {
    SourceImage(url, if (referer == null) emptyMap() else mapOf("Referer" to referer), modifier, crop)
}

// A picture asked for with the headers its title returns, the way the apps ask. TellFailure writes on the box when it does not load.
@Composable
fun SourceImage(url: String?, headers: Map<String, String>, modifier: Modifier, crop: Boolean = true, tellFailure: Boolean = false) {
    val context = LocalPlatformContext.current
    val agent = PrefsStore.now.userAgent.ifBlank { HttpRules.IphoneWebViewAgent }
    val request = remember(url, headers, agent) {
        val sent = NetworkHeaders.Builder().apply { PictureHeaders.withAgent(headers, agent).forEach { (name, value) -> set(name, value) } }.build()
        // A picture kept from before, or from a request with other headers, would hide that it no longer loads.
        ImageRequest.Builder(context).data(url).httpHeaders(sent).memoryCacheKeyExtra("headers", headers.toString())
            .diskCachePolicy(if (tellFailure) CachePolicy.DISABLED else CachePolicy.ENABLED).build()
    }
    var failed by remember(request) { mutableStateOf(false) }
    if (failed && tellFailure) {
        // A page of a chapter has no height of its own until it loads.
        Box(modifier.heightIn(min = 60.dp).background(Ink.Bad.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) { Mono("didn't load", color = Ink.Bad) }
        return
    }
    AsyncImage(
        request, null, modifier.background(Ink.Neutral),
        onError = { failed = true },
        contentScale = if (crop) ContentScale.Crop else ContentScale.FillWidth,
    )
}

@Composable
fun ConsolePane(app: AppState, session: SourceSession) {
    val lines by app.console.lines.collectAsState()
    val mine = remember(lines, session) { lines.filter { it.sourceId == session.source.entry.id }.takeLast(300) }
    val list = rememberLazyListState()
    LaunchedEffect(mine.size) { if (mine.isNotEmpty()) list.scrollToItem(mine.lastIndex) }
    HLine()
    Column(Modifier.fillMaxWidth().height(150.dp).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("console", Modifier.weight(1f))
            Body("Clear", Modifier.clickable { app.console.clear() }, color = Ink.Accent)
        }
        SelectionContainer {
            LazyColumn(state = list) {
                itemsIndexed(mine) { _, line ->
                    val color = when (line.level) {
                        LogLevel.Error -> Ink.Bad
                        LogLevel.Warn -> Ink.Warn
                        LogLevel.Debug -> Ink.Text3
                        else -> Ink.Text1
                    }
                    Mono("${line.level.name.lowercase().padEnd(5)} ${line.text}", color = color)
                }
            }
        }
    }
}

fun describe(value: JsonElement): String = when {
    value is JsonArray -> "${value.size} items"
    value is JsonObject && value["results"] is JsonArray -> "${(value["results"] as JsonArray).size} titles"
    value is JsonObject && value["pages"] is JsonArray -> "${(value["pages"] as JsonArray).size} pages"
    value is JsonObject && value["mangaInfo"] != null -> "details"
    else -> "done"
}

@Composable
fun Cover(image: String?, title: String, modifier: Modifier = Modifier, headers: Map<String, String> = emptyMap(), onClick: () -> Unit) {
    Column(modifier.clip(Corner).clickable(onClick = onClick).padding(2.dp)) {
        if (image.isNullOrBlank() || !image.startsWith("http")) {
            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(Corner).background(Ink.Bad.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                Mono(if (image.isNullOrBlank()) "no image" else "not a full address", color = Ink.Bad)
            }
        } else {
            SourceImage(image, headers, Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(Corner), tellFailure = true)
        }
        Body(title, Modifier.padding(top = 4.dp).widthIn(max = 160.dp), maxLines = 2)
    }
}
