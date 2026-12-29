package com.repodex.core.blocks

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

// Goes between the address a fetch block has, like {base}/manga/{id}, and the address of a page of the site, both ways.
object PageAddress {
    private val mark = Regex("""\{(\w+)(?:\.([\w.]+))?\}""")
    private val numbered = setOf("page")

    // What sites add to their links to count clicks. It never changes the page.
    private val counting = Regex("(?i)(ref|utm_\\w+|fbclid|gclid|_gl)=.*")

    // Whether both addresses show the same page. The www, a last slash, what stands behind a # and the marks that count clicks make no difference.
    fun same(a: String, b: String): Boolean = plain(a) == plain(b)

    // The page the block opens for a sample, or null when its address needs what an earlier block gave.
    fun make(pattern: String, base: String, sample: Sample): String? {
        if (mark.findAll(pattern).any { it.groupValues[1] !in setOf("base", "id", "chapter", "query", "page") }) return null
        val filled = mark.replace(pattern) { m ->
            when (m.groupValues[1]) {
                "base" -> base
                "id" -> sample.id
                "chapter" -> sample.chapter
                "query" -> URLEncoder.encode(sample.query, Charsets.UTF_8).replace("+", "%20")
                else -> "1"
            }
        }
        return whole(filled, base).takeIf { it.isNotBlank() }
    }

    // The sample that makes one of these blocks open the page, or null when it is not a page of theirs.
    // The ids that are known already tell how an id of this source looks, so a news page is not taken for a title.
    fun read(patterns: List<String>, base: String, url: String, now: Sample, known: List<String>): Sample? =
        patterns.firstNotNullOfOrNull { read(it, base, url, now, known.filter { id -> parts(id).isNotEmpty() }) }

    private fun read(pattern: String, base: String, url: String, now: Sample, known: List<String>): Sample? {
        val marks = mark.findAll(pattern).toList()
        val names = marks.map { it.groupValues[1] }.filter { it != "base" }
        if (names.none { it in setOf("id", "chapter", "query") } || names.any { it !in setOf("id", "chapter", "query", "page") }) return null
        // An id that is the whole address: kept with its host or without, as the ones known already.
        val bare = pattern.startsWith("{id}") || pattern.startsWith("{chapter}")
        // A site adds things of its own behind the ?, like the tab that is open, so only what the block or a known id has there counts.
        val keys = keys(pattern) + if (bare) known.flatMap(::keys) else emptyList()
        // With no id known yet, it counts where the path alone names no page of its own, like /title?no=5.
        val all = bare && known.isEmpty() && plain(url).substringBefore('?').count { it == '/' } < 2
        val address = plain(url, keep = { all || it in keys })
        val host = plain(origin(base))
        if (bare && !address.startsWith("$host/")) return null
        val text = if (bare) pattern else whole(pattern.replace("{base}", base), base)
        var at = 0
        val rule = StringBuilder()
        val order = mutableListOf<String>()
        val shape = if (bare) text else plain(text)
        mark.findAll(shape).forEach { m ->
            rule.append(Regex.escape(shape.substring(at, m.range.first)))
            at = m.range.last + 1
            val name = m.groupValues[1]
            if (name in numbered) rule.append("\\d*") else rule.append("(.+?)").also { order += name }
        }
        rule.append(Regex.escape(shape.substring(at).trimEnd('/')))
        val target = if (bare) address.removePrefix(host) else address
        val found = Regex(rule.toString()).matchEntire(target) ?: return null
        var sample = now
        order.forEachIndexed { i, name ->
            val value = found.groupValues[i + 1]
            sample = when (name) {
                "query" -> sample.copy(query = runCatching { URLDecoder.decode(value, Charsets.UTF_8) }.getOrDefault(value))
                else -> {
                    val id = if (bare && i == 0) dressed(value, url, base, known, last = shape.trimEnd('/').endsWith('}')) else value
                    if (!fits(id, known, chapter = name == "chapter", bare = bare)) return null
                    if (name == "id") sample.copy(id = id) else sample.copy(chapter = id)
                }
            }
        }
        return sample
    }

    // The path of the page, written as the known ids are: with the host or without, and with a last slash where the site has one.
    private fun dressed(path: String, url: String, base: String, known: List<String>, last: Boolean): String {
        val slash = if (last && url.substringBefore('#').substringBefore('?').endsWith("/") && '?' !in path) "/" else ""
        return when {
            known.any { it.startsWith("http") } -> origin(url) + path + slash
            known.isNotEmpty() && known.none { it.startsWith("/") } -> (path + slash).removePrefix(URI(base).rawPath.orEmpty().trimEnd('/')).trimStart('/')
            else -> path + slash
        }
    }

    // Whether an id looks like the known ones: as many parts, and in the same folder of the site as one of them.
    // The chapters of another title stand in a folder of their own, so for those only the first part has to agree.
    private fun fits(id: String, known: List<String>, chapter: Boolean, bare: Boolean): Boolean {
        val parts = parts(id)
        if (parts.isEmpty()) return false
        if (known.isEmpty()) return bare || parts.size == 1
        return known.map(::parts).any { k ->
            k.size == parts.size && (k.dropLast(1) == parts.dropLast(1) || chapter && k.first() == parts.first())
        }
    }

    private fun keys(address: String): List<String> = plain(address).substringAfter('?', "").split('&').map { it.substringBefore('=') }.filter { it.isNotBlank() }

    private fun parts(id: String) = plain(id).substringBefore('?').split('/').filter { it.isNotBlank() }

    private fun origin(url: String): String = Regex("^[a-z]+://[^/?#]+", RegexOption.IGNORE_CASE).find(url)?.value ?: url

    private fun plain(url: String, keep: (String) -> Boolean = { true }): String {
        val cut = url.trim().substringBefore('#').replace(Regex("^[a-z]+://(www\\.)?", RegexOption.IGNORE_CASE), "")
        val query = cut.substringAfter('?', "").split('&').filterNot { it.isBlank() || counting.matches(it) || !keep(it.substringBefore('=')) }.joinToString("&")
        val path = cut.substringBefore('?').trimEnd('/')
        val host = path.substringBefore('/')
        return host.lowercase() + path.removePrefix(host) + if (query.isNotBlank()) "?$query" else ""
    }

    // The same rules the made code has for an address that is not whole.
    private fun whole(address: String, base: String): String = when {
        address.isBlank() || Regex("^[a-z][a-z0-9+.-]*:", RegexOption.IGNORE_CASE).containsMatchIn(address) -> address
        address.startsWith("//") -> base.substringBefore("//").ifBlank { "https:" } + address
        address.startsWith("/") -> origin(base) + address
        address.startsWith("?") -> base + address
        else -> "$base/" + address.removePrefix("./")
    }
}
