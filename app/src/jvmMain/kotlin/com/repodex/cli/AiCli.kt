package com.repodex.cli

import com.repodex.cli.mcp.Guide
import com.repodex.cli.mcp.Mcp
import com.repodex.core.AiClient
import com.repodex.core.AiSetup
import java.io.File

// repodex ai and repodex guide: add RepoDex to AI apps and read what they read.
object AiCli {
    val help = """
        |  repodex ai list                            AI apps found here and whether RepoDex is added
        |  repodex ai add <app> [--file <config>]     add RepoDex to an AI app's MCP list, keeping a .bak
        |  repodex ai remove <app> [--file <config>]  take it out again
        |  repodex ai test                            start the MCP server and count its tools
        |  repodex ai tools                           every MCP tool and whether it is on
        |  repodex guide [topic]                      the guide AI tools read: workflow, format, api, example, checks, blocks
    """.trimMargin()

    fun guide(args: List<String>): Int {
        val topic = args.firstOrNull()
        if (topic == null) {
            Guide.topics.forEach { (name, about) -> println("${name.padEnd(8)} $about") }
            return 0
        }
        println(Guide.topic(topic))
        return 0
    }

    fun run(args: List<String>): Int {
        val file = args.indexOf("--file").takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }?.let(::File)
        val words = args.filterIndexed { i, a -> !a.startsWith("--") && args.getOrNull(i - 1) != "--file" }
        return when (words.firstOrNull()) {
            "list", null -> {
                AiClient.entries.forEach { c ->
                    val state = when {
                        runCatching { c.added() }.getOrDefault(false) -> if (runCatching { c.current() }.getOrDefault(false)) "added" else "old path"
                        c.installed() -> "found"
                        else -> "not found"
                    }
                    println("${c.id.padEnd(14)} ${state.padEnd(10)} ${c.file?.path ?: "claude mcp add"}")
                }
                0
            }
            "add" -> change(words, file) { c, f -> c.add(f ?: c.file) }
            "remove" -> change(words, file) { c, f -> c.remove(f ?: c.file) }
            "test" -> {
                println(AiSetup.test())
                0
            }
            "tools" -> {
                Mcp.tools.forEach { t -> println("${t.name.padEnd(20)} ${(if (t.need.allowed) "on" else "off").padEnd(4)} ${t.title}") }
                0
            }
            else -> throw IllegalArgumentException("Unknown ai command ${words.first()}. Run repodex help.")
        }
    }

    private fun change(words: List<String>, file: File?, work: (AiClient, File?) -> String): Int {
        val client = AiClient.of(words.getOrNull(1) ?: throw IllegalArgumentException("Name an app: ${AiClient.entries.joinToString { it.id }}"))
        return try {
            println(work(client, file))
            0
        } catch (error: IllegalStateException) {
            System.err.println(error.message)
            1
        }
    }
}
