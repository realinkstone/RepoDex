package com.repodex.ui.blocks

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.repodex.engine.repo.LocalSource
import com.repodex.core.Browser
import com.repodex.core.RepoTools
import com.repodex.core.blocks.Block
import com.repodex.core.blocks.BlockFiles
import com.repodex.core.blocks.BlockRunner
import com.repodex.core.blocks.BlockSource
import com.repodex.core.blocks.Ask
import com.repodex.core.blocks.Asks
import com.repodex.core.blocks.BrowserPick
import com.repodex.core.blocks.NewFromSite
import com.repodex.core.blocks.SearchFinder
import com.repodex.core.blocks.PickUpdate
import com.repodex.core.blocks.Fetch
import com.repodex.core.blocks.MakeList
import com.repodex.core.blocks.MakeObject
import com.repodex.core.blocks.MakeValues
import com.repodex.core.blocks.IntoBlock
import com.repodex.core.blocks.LivePick
import com.repodex.core.blocks.Method
import com.repodex.core.blocks.PageView
import com.repodex.core.blocks.PagePick
import com.repodex.core.blocks.PickEvent
import com.repodex.core.blocks.PickWindow
import com.repodex.core.blocks.RunOutcome
import com.repodex.core.blocks.Sample
import com.repodex.core.blocks.Suggest
import com.repodex.core.blocks.Suggestion
import com.repodex.ui.AppState
import com.repodex.ui.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.File

// Where parts are picked: on the fetched page, which shows inside RepoDex and can open in the person's own browser too, or in a window of the real site.
enum class PickMode { Page, Site }

// The Blocks screen for one source: the blocks being changed, the runs of each method, and what was picked on the page.
class BlocksState(val source: LocalSource, private val app: AppState) {
    val index: File = source.file ?: File(source.folder ?: File("."), "index.js")
    var doc by mutableStateOf(BlockFiles.read(index))
    var saved by mutableStateOf(doc)
    var handEdited by mutableStateOf(doc?.let { BlockFiles.handEdited(index, it) } ?: false)
    var method by mutableStateOf(Method.Search)
    val samples = mutableStateMapOf<Method, Sample>()
    val outcomes = mutableStateMapOf<Method, RunOutcome>()
    var running by mutableStateOf<Method?>(null)
    var focus by mutableStateOf<Int?>(null)
    var picked by mutableStateOf<Element?>(null)
    var suggestions by mutableStateOf<List<Suggestion>>(emptyList())
    var liveOpen by mutableStateOf(false)
    var liveMode by mutableStateOf<PickMode?>(null)
    var liveAddress by mutableStateOf<String?>(null)

    // True from the press on Site window until the window is there.
    var openingSite by mutableStateOf(false)
        private set
    val active = mutableStateMapOf<Method, Int>()
    private val skipped = mutableStateMapOf<String, Boolean>()
    private val answered = mutableStateMapOf<String, Boolean>()
    var said by mutableStateOf<Pair<String, Boolean>?>(null)
    var message by mutableStateOf<String?>(null)
    var tab by mutableStateOf(PanelTab.Page)
    private val runner = BlockRunner(app.console, app.network)
    private var job: Job? = null
    private var live: PickWindow? = null
    private var parsed: Pair<String, Document>? = null

    val dirty: Boolean get() = doc != saved

    init {
        if (doc != null) schedule(150)
    }

    fun chain(): List<Block> = doc?.chain(method).orEmpty()

    fun edit(blocks: List<Block>) {
        doc = doc?.withChain(method, blocks)
        schedule()
    }

    // Every fetch block of every method loads its page inside the browser, for sites with a bot check.
    fun useBrowserEverywhere() {
        var current = doc ?: return
        Method.entries.forEach { m -> current = current.withChain(m, current.chain(m).map { b -> if (b is Fetch) b.copy(browser = true) else b }) }
        doc = current
        message = "The browser is on for every fetch block"
        refetch()
    }

    fun editSource(change: (BlockSource) -> BlockSource) {
        doc = doc?.let(change)
        schedule()
    }

    fun start(made: BlockSource) {
        doc = made
        outcomes.clear()
        schedule(0)
    }

    // Clears every block so a new site can start from the start panel. A saved blocks.json goes to the backups.
    fun startOver() {
        job?.cancel()
        closeLive()
        try {
            BlockFiles.remove(index)
        } catch (error: Exception) {
            message = "Could not remove blocks.json: ${error.message}"
            return
        }
        doc = null
        saved = null
        handEdited = false
        outcomes.clear()
        samples.clear()
        picked = null
        suggestions = emptyList()
        focus = null
        method = Method.Search
        tab = PanelTab.Page
        runner.forget()
        message = "Blocks cleared. index.js is unchanged until you save new blocks"
    }

    fun schedule(wait: Long = 450) {
        job?.cancel()
        job = app.scope.launch {
            delay(wait)
            run(method)
        }
    }

    fun refetch() {
        runner.forget()
        schedule(0)
    }

    fun sample(m: Method): Sample = samples[m] ?: auto(m)

    private fun auto(m: Method): Sample = when (m) {
        Method.Search -> Sample()
        Method.Details, Method.Chapters -> Sample(id = firstId())
        Method.Pages -> Sample(id = firstId(), chapter = firstChapter())
    }

    private fun firstId(): String =
        (((outcomes[Method.Search]?.result as? JsonObject)?.get("results") as? JsonArray)?.firstOrNull() as? JsonObject)?.get("mangaId")?.let { (it as? JsonPrimitive)?.content }.orEmpty()

    private fun firstChapter(): String =
        ((outcomes[Method.Chapters]?.result as? JsonArray)?.firstOrNull() as? JsonObject)?.get("id")?.let { (it as? JsonPrimitive)?.content }.orEmpty()

    // Runs a method, first running the ones it takes its sample from when they have not run yet.
    suspend fun run(m: Method) {
        val current = doc ?: return
        if (m != Method.Search && samples[m]?.id.isNullOrBlank() && outcomes[Method.Search] == null) run(Method.Search)
        if (m == Method.Pages && samples[m]?.chapter.isNullOrBlank() && outcomes[Method.Chapters] == null) run(Method.Chapters)
        running = m
        try {
            val out = withContext(Dispatchers.IO) { runner.run(current, source.entry.hosts, m, sample(m)) }
            outcomes[m] = out
            if (m == method) {
                val keep = focus?.takeIf { out.steps[it]?.page != null }
                focus = keep ?: out.steps.entries.filter { it.value.page != null }.maxByOrNull { it.key }?.key
                refreshPicked()
                syncPicker()
            }
        } finally {
            running = null
        }
    }

    // The page the right side shows: the one the focused block fetched.
    fun page(): Pair<Int, PageView>? {
        val steps = outcomes[method]?.steps ?: return null
        val at = focus?.takeIf { steps[it]?.page != null } ?: steps.entries.filter { it.value.page != null }.maxByOrNull { it.key }?.key ?: return null
        return at to steps.getValue(at).page!!
    }

    fun document(): Document? {
        val view = page()?.second ?: return null
        parsed?.takeIf { it.first === view.html || it.first == view.html }?.let { return it.second }
        return PagePick.parse(view.html, view.url).also { parsed = view.html to it }
    }

    // The question RepoDex asks about the page now, or null when this method has what it needs.
    fun ask(): Ask? {
        val keys = { map: Map<String, Boolean> -> map.keys.filter { it.startsWith("${method.name}:") }.map { it.substringAfter(':') }.toSet() }
        return Asks.current(method, outcomes[method], chain(), document(), keys(skipped), keys(answered))
    }

    fun skipAsk() {
        ask()?.let { skipped["${method.name}:${it.id}"] = true }
        said = null
        pushAsk()
    }

    // Answers the question with the clicked part.
    fun answer(element: Element): Boolean {
        val a = ask() ?: return false
        val doc = document() ?: return false
        val result = a.take(doc, element, chain())
        said = result.said to (result.chain != null)
        result.chain?.let {
            answered["${method.name}:${a.id}"] = true
            edit(it)
        }
        return true
    }

    // Sets the search address and tries one search, so the results show in the page.
    fun useSearch(url: String) {
        val current = doc ?: return
        doc = NewFromSite.withSearch(current, url)
        if (sample(Method.Search).query.isBlank()) samples[Method.Search] = sample(Method.Search).copy(query = "the")
        said = "Search address set to $url. Trying a search for \"${sample(Method.Search).query}\"." to true
        schedule(0)
    }

    // A click on the site's search box: take the search address from the page when it has one.
    fun searchBox() {
        val page = document() ?: return
        val found = SearchFinder.find(page, doc?.base.orEmpty())
        if (found != null) {
            useSearch(found)
        } else {
            said = "This search box works with the site's scripts. Search on the site in your web browser, copy the address of the results, and paste it below." to false
        }
    }

    fun pasteResults(address: String) {
        val found = SearchFinder.fromResults(address, doc?.base.orEmpty())
        if (found == null) said = "Could not find the search words in that address. It should look like site.com/search?q=words." to false else useSearch(found)
    }

    fun pushAsk() {
        val pick = live ?: return
        val prompt = ask()?.prompt
        app.scope.launch { pick.update(PickUpdate.ask(prompt)) }
    }

    // The block that clicks go into: the one picked, or else the first list, object or values block.
    fun target(): Int? = active[method]?.takeIf { IntoBlock.canTake(chain().getOrNull(it)) } ?: IntoBlock.default(chain())

    fun activate(i: Int) {
        active[method] = i
        val steps = outcomes[method]?.steps.orEmpty()
        steps.entries.filter { it.key <= i && it.value.page != null }.maxByOrNull { it.key }?.key?.let { focus = it }
        refreshPicked()
        syncPicker()
    }

    // The target block's suggestions first, then the general ones that do not say the same thing.
    private fun suggestFor(doc: Document, element: Element): List<Suggestion> {
        val into = IntoBlock.suggest(doc, element, method, chain(), target())
        val general = Suggest.forElement(doc, element, method, chain()).filterNot { s ->
            into.isNotEmpty() && (s.title.startsWith("Add ") || s.title.startsWith("Use these") && into.any { it.title.contains("the values of block") })
        }
        return into + general
    }

    fun pick(element: Element, showList: Boolean = true) {
        picked = element
        suggestions = document()?.let { suggestFor(it, element) }.orEmpty()
        if (showList) tab = PanelTab.Suggest
    }

    private fun refreshPicked() {
        val doc = document() ?: return
        val old = picked ?: return
        if (old.ownerDocument() != doc) {
            picked = null
            suggestions = emptyList()
        } else {
            suggestions = suggestFor(doc, old)
        }
    }

    fun apply(s: Suggestion) {
        s.change?.let { edit(it(chain())) }
        s.copy?.let {
            Files.copy(it)
            message = "Copied $it"
        }
    }

    fun save() {
        val current = doc ?: return
        try {
            val written = BlockFiles.save(index, current)
            doc = written
            saved = written
            handEdited = false
            app.opened.value?.repo?.let { repo -> RepoTools.fixHashes(repo, repo.sources.filter { it.entry.id == source.entry.id }) }
            message = "Saved index.js and blocks.json"
        } catch (error: Exception) {
            message = "Could not save: ${error.message}"
        }
    }

    // Opens the focused page for picking, here or in a window of the site. The one that was open before closes.
    fun openLive(mode: PickMode) {
        val view = page()?.second ?: return run { message = "Run a fetch block first, so there is a page to open" }
        val running = live
        if (running != null && running.open && liveMode == mode) return
        val helper = Browser.helper
        if (mode == PickMode.Site && helper == null) return run { message = Browser.missing ?: "The browser helper is not there" }
        val pick: PickWindow = if (mode == PickMode.Site && helper != null) LivePick(helper) else BrowserPick()
        live = pick
        openingSite = mode == PickMode.Site
        app.scope.launch {
            try {
                running?.close()
                if (pick is BrowserPick) pick.update(view.url, view.html, reveals())
                pick.update(PickUpdate.ask(ask()?.prompt))
                pick.open(view.url, view.html)
                if (live !== pick) return@launch pick.close()
                pick.update(PickUpdate.ask(ask()?.prompt))
                liveMode = mode
                liveAddress = (pick as? BrowserPick)?.address
                liveOpen = pick.open
                openingSite = false
                if (!pick.open) message = "Could not open the site window"
                val watch = launch { pick.closed() }
                while (isActive && pick.open && live === pick) {
                    pick.poll().forEach { event -> handle(pick, event) }
                    delay(200)
                }
                watch.cancel()
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                message = "Could not open the page: ${error.message}"
            } finally {
                if (live === pick) {
                    live = null
                    clearLive()
                }
            }
        }
    }

    private fun clearLive() {
        openingSite = false
        liveOpen = false
        liveAddress = null
        liveMode = null
    }

    // Shows the fetched page in the person's own browser as well. Both follow the same clicks.
    fun openInBrowser() {
        val address = (live as? BrowserPick)?.takeIf { it.open }?.browserAddress ?: return run { message = "The page is not open yet. Try again in a moment" }
        val opened = runCatching {
            java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE) &&
                true.also { java.awt.Desktop.getDesktop().browse(java.net.URI(address)) }
        }.getOrDefault(false)
        if (!opened) Files.copy(address)
        message = if (opened) "Opened the page in your browser" else "Copied the address of the page. Paste it into your browser"
    }

    // Tells an open page which theme the app has now.
    fun themeChanged() {
        val pick = live ?: return
        app.scope.launch { pick.update(PickUpdate.theme(com.repodex.core.blocks.PickScript.dark)) }
    }

    // Keeps an open browser tab on the page the right side shows.
    private fun syncPicker() {
        pushAsk()
        val pick = live as? BrowserPick ?: return
        val view = page()?.second ?: return
        pick.update(view.url, view.html, reveals())
    }

    // The selectors the blocks read, so the browser page shows those parts even when the site hides them until its scripts run.
    private fun reveals(): List<String> = chain().flatMap { block ->
        when (block) {
            is MakeList -> if (block.css.isBlank()) emptyList() else listOf(block.css) + block.fields.filter { it.css.isNotBlank() }.map { "${block.css} ${it.css}" }
            is MakeObject -> block.fields.map { it.css }.filterNot { bareTag.matches(it.trim()) }
            is MakeValues -> listOf(block.read.css)
            is Fetch -> listOf(block.next)
            else -> emptyList()
        }
    }.filter { it.isNotBlank() }.distinct()

    private val bareTag = Regex("(?i)[a-z][a-z0-9]*")

    // Shows every part the site keeps hidden until its scripts run.
    fun revealHidden() {
        val pick = live ?: return
        app.scope.launch { pick.update(kotlinx.serialization.json.buildJsonObject { put("revealAll", kotlinx.serialization.json.JsonPrimitive(true)) }) }
    }

    private suspend fun handle(pick: PickWindow, event: PickEvent) {
        when (event) {
            is PickEvent.Clicked -> {
                val doc = document() ?: return
                val element = PagePick.match(doc, event.print)
                if (element == null) {
                    picked = null
                    suggestions = emptyList()
                    pick.update(PickUpdate.say("That part is not in the page the source gets. The site's scripts make it, so turn on Use the browser in the fetch block.", false))
                } else if (!event.menu && method == Method.Search && SearchFinder.isSearchBox(element)) {
                    searchBox()
                    said?.let { (text, ok) -> pick.update(PickUpdate.say(text, ok)) }
                } else if (!event.menu && answer(element)) {
                    said?.let { (text, ok) -> pick.update(PickUpdate.say(text, ok)) }
                } else {
                    pick(element, showList = liveMode == PickMode.Site)
                    pick.update(PickUpdate.menu(suggestions, IntoBlock.about(chain(), target())))
                }
            }
            is PickEvent.Chose -> suggestions.getOrNull(event.index)?.let(::apply)
            PickEvent.Skip -> skipAsk()
        }
    }

    fun closeLive() {
        val pick = live ?: return
        live = null
        clearLive()
        app.scope.launch { pick.close() }
    }
}
