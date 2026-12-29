package com.repodex.core.blocks

import org.jsoup.nodes.Comment
import org.jsoup.nodes.Document
import org.jsoup.nodes.Node

// Sites built with React send the slow parts of a page last, hidden, with a line of script that puts each one in its place.
// The picking page runs no scripts of the site, so the same moves are made here. Without them such a page shows grey boxes.
object LateParts {
    private val move = Regex("""\${'$'}R[CRS]\(\s*"([^"]+)"\s*,\s*"([^"]+)"""")

    fun settle(doc: Document) {
        var left = doc.select("script").flatMap { script -> move.findAll(script.data()).map { it.groupValues[1] to it.groupValues[2] } }
        // A late part can hold the place of another one, so what could not move yet is tried again.
        while (left.isNotEmpty()) {
            val waiting = left.filterNot { (place, part) -> put(doc, place, part) }
            if (waiting.size == left.size) return
            left = waiting
        }
    }

    private fun put(doc: Document, place: String, part: String): Boolean {
        val mark = doc.getElementById(place) ?: return false
        val from = doc.getElementById(part) ?: return false
        val start = mark.previousSibling()
        val parts = from.childNodes().toList()
        from.remove()
        parts.forEach { mark.before(it) }
        // Behind the mark stands what showed while the part was on its way, up to the comment that ends it.
        if (start is Comment && start.data.startsWith("$")) stand(mark).forEach(Node::remove)
        mark.remove()
        return true
    }

    private fun stand(mark: Node): List<Node> {
        var depth = 0
        val old = mutableListOf<Node>()
        var at = mark.nextSibling()
        while (at != null) {
            val note = (at as? Comment)?.data
            if (note == "/$") {
                if (depth == 0) return old
                depth--
            } else if (note != null && note.startsWith("$")) {
                depth++
            }
            old += at
            at = at.nextSibling()
        }
        return emptyList()
    }
}
