package com.repodex

import com.repodex.cli.mcp.Args
import com.repodex.cli.mcp.BrowserTools
import com.repodex.cli.mcp.Ctx
import com.repodex.cli.mcp.Mcp
import com.repodex.cli.mcp.Need
import com.repodex.core.PrefsStore
import com.repodex.core.SiteScripts
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// The tools an AI app drives the browser window with. The live run of them needs a site and is done by hand.
class BrowserToolsTest {
    private val before = PrefsStore.now

    // Tests never write over the settings of the person who runs them.
    @BeforeTest
    fun leaveSettings() {
        PrefsStore.readOnly = true
    }

    @AfterTest
    fun putBack() {
        PrefsStore.update { before }
        PrefsStore.readOnly = false
    }

    private fun call(name: String, vararg args: Pair<String, String>) = runBlocking {
        BrowserTools.all.first { it.name == name }.run(Ctx({ _, _, _ -> }, { _, _ -> }), Args(JsonObject(args.associate { (k, v) -> k to JsonPrimitive(v) })))
    }

    @Test
    fun theSwitchHidesEveryToolThatDrivesTheBrowser() {
        PrefsStore.update { it.copy(mcpBrowser = false) }
        assertTrue(BrowserTools.all.none { it.need.allowed })
        PrefsStore.update { it.copy(mcpBrowser = true) }
        assertTrue(BrowserTools.all.all { it.need == Need.Browse && it.need.allowed })
        assertEquals(Mcp.tools.size, Mcp.tools.distinctBy { it.name }.size)
    }

    @Test
    fun onlyWebAddressesOpen() {
        listOf("file:///etc/passwd", "javascript:alert(1)", "notaurl:foo", "https://").forEach { address ->
            assertFailsWith<IllegalArgumentException>(address) { call("browser_open", "url" to address) }
        }
    }

    @Test
    fun aToolSaysWhatIsMissing() {
        assertTrue("browser_open" in assertFailsWith<IllegalArgumentException> { call("browser_read") }.message.orEmpty())
        assertTrue("ref" in assertFailsWith<IllegalArgumentException> { call("browser_click") }.message.orEmpty())
    }

    // The browser gives back the first statement only, so every script has to be one expression.
    @Test
    fun wordsFromAnAiAppStayInsideTheirScript() {
        val sly = "\"); alert(1); (\""
        assertFalse(sly in SiteScripts.press(null, null, sly))
        assertFalse(sly in SiteScripts.type(null, sly, sly, true))
        assertTrue(SiteScripts.own("const a = 1; return a", 1).startsWith("(async function () {"))
    }
}
