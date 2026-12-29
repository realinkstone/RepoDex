package com.repodex

import com.repodex.core.blocks.PageAddress
import com.repodex.core.blocks.Sample
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Finding the title or the chapter a page of the site belongs to, for picking on a page the person went to by themselves.
class PageAddressTest {
    private val base = "https://site.test"

    private fun title(pattern: String, url: String, vararg known: String, base: String = this.base) =
        PageAddress.read(listOf(pattern), base, url, Sample(), known.toList())?.id

    private fun chapter(pattern: String, url: String, vararg known: String) =
        PageAddress.read(listOf(pattern), base, url, Sample(id = "/manga/one/"), known.toList())?.chapter

    @Test
    fun theSamePageIsKnownInItsManyForms() {
        assertTrue(PageAddress.same("https://www.Site.test/a/", "http://site.test/a#top"))
        assertTrue(PageAddress.same("https://site.test", "https://site.test/"))
        assertFalse(PageAddress.same("https://site.test/a?p=1", "https://site.test/a?p=2"))
        assertFalse(PageAddress.same("https://site.test/A", "https://site.test/a"))
        assertTrue(PageAddress.same("https://site.test/a?ref=home&p=1", "https://site.test/a?p=1&utm_source=x"))
    }

    @Test
    fun anIdIsWrittenAsTheKnownOnes() {
        assertEquals("/manga/two/", title("{id}", "https://site.test/manga/two/", "/manga/one/"))
        assertEquals("/manga/two", title("{id}", "https://www.site.test/manga/two#top", "/manga/one"))
        assertEquals("https://site.test/manga/two/", title("{id}", "https://site.test/manga/two/", "https://site.test/manga/one/"))
        assertEquals("manga/two", title("{id}", "https://site.test/manga/two", "manga/one"))
        assertEquals("two", title("{base}/manga/{id}/", "https://site.test/manga/two?from=home", "one"))
        assertEquals("/manga/two", title("{id}", "https://site.test/manga/two?ref=hero", "/manga/one?ref=new"))
        assertEquals("/manga/two", title("{id}", "https://site.test/manga/two?tab=synopsis", "/manga/one"))
        assertEquals("/title?no=2", title("{id}", "https://site.test/title?no=2&tab=reviews", "/title?no=1"))
        assertEquals("8", title("{base}/title?id={id}", "https://site.test/title?tab=about&id=8", "3"))
        assertEquals("7", title("{base}/title?id={id}", "https://site.test/title?id=7", "3"))
        assertEquals("two", title("/manga/{id}", "https://site.test/manga/two", base = "https://site.test/en"))
    }

    @Test
    fun otherPagesOfTheSiteAreNoTitle() {
        assertNull(title("{id}", "https://site.test/", "/manga/one/"))
        assertNull(title("{id}", "https://site.test/wrap-up", "/manga/one/"))
        assertNull(title("{id}", "https://site.test/"))
        assertNull(title("{id}", "https://site.test/genre/action/", "/manga/one/"))
        assertNull(title("{id}", "https://site.test/manga/one/chapter-1/", "/manga/one/"))
        assertNull(title("{id}", "https://other.test/manga/two/", "/manga/one/"))
        assertNull(title("{base}/manga/{id}", "https://site.test/manga/two/chapter-1"))
        assertNull(title("{base}/", "https://site.test/manga/two/", "/manga/one/"))
        assertNull(title("{value.link}", "https://site.test/manga/two/", "/manga/one/"))
    }

    // Before search is set up there is nothing to go by, or only the front page.
    @Test
    fun aTitleIsTakenWhenNoIdIsKnownYet() {
        assertEquals("/series/comic/two", title("{id}", "https://site.test/series/comic/two?ref=hero&tab=synopsis"))
        assertEquals("/series/comic/two", title("{id}", "https://site.test/series/comic/two", "/", "/#main-content"))
        assertEquals("/title?no=5", title("{id}", "https://site.test/title?no=5"))
    }

    @Test
    fun aChapterOfAnotherTitleCounts() {
        assertEquals("/manga/two/chapter-9/", chapter("{chapter}", "https://site.test/manga/two/chapter-9/", "/manga/one/chapter-1/"))
        assertNull(chapter("{chapter}", "https://site.test/manga/two/", "/manga/one/chapter-1/"))
        assertEquals("44", chapter("{base}/read/{chapter}", "https://site.test/read/44", "12"))
    }

    @Test
    fun aSearchPageGivesItsWords() {
        val found = PageAddress.read(listOf("{base}/page/{page}/?s={query}"), base, "https://site.test/page/2/?s=solo%20max", Sample(feed = "new"), emptyList())
        assertEquals(Sample(query = "solo max", feed = "new"), found)
    }

    // What is read out of an address opens the same page again.
    @Test
    fun bothWaysAgree() {
        val pages = listOf(
            Triple("{id}", "https://site.test/manga/two/", "/manga/one/"),
            Triple("{base}/manga/{id}/", "https://site.test/manga/two/", "one"),
            Triple("{base}/title?id={id}", "https://site.test/title?id=two", "one"),
        )
        pages.forEach { (pattern, url, known) ->
            val sample = PageAddress.read(listOf(pattern), base, url, Sample(), listOf(known))!!
            assertTrue(PageAddress.same(url, PageAddress.make(pattern, base, sample)!!), pattern)
        }
        assertNull(PageAddress.make("{value.link}", base, Sample(id = "x")))
    }
}
