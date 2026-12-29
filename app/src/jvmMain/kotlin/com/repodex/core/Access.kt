package com.repodex.core

import kotlinx.serialization.json.JsonPrimitive

// How an AI tool or a terminal starts this same RepoDex, as a packaged app or from a dev build.
object Access {
    private val self: String = ProcessHandle.current().info().command().orElse("repodex")
    private val dev: Boolean = self.substringAfterLast('\\').substringAfterLast('/').lowercase().removeSuffix(".exe") in setOf("java", "javaw")

    fun parts(vararg extra: String): List<String> {
        val base = if (dev) {
            val java = self.replace("javaw", "java")
            listOf(java, "-Xss8m", "--enable-native-access=ALL-UNNAMED", "-cp", System.getProperty("java.class.path"), "com.repodex.MainKt")
        } else {
            listOf(self)
        }
        return base + extra
    }

    fun shortCommand(args: String): String = if (dev) "java ... MainKt $args" else "${self.substringAfterLast('\\').substringAfterLast('/')} $args"

    fun fullCommand(): String = parts().joinToString(" ") { quote(it) }

    fun mcpConfig(): String {
        val all = parts("mcp")
        val args = all.drop(1).joinToString(", ") { JsonPrimitive(it).toString() }
        return "{\n  \"mcpServers\": {\n    \"repodex\": {\n      \"command\": ${JsonPrimitive(all.first())},\n      \"args\": [$args]\n    }\n  }\n}"
    }

    fun claudeCode(): String = "claude mcp add repodex -- " + parts("mcp").joinToString(" ") { quote(it) }

    private fun quote(s: String) = if (s.any { it == ' ' || it == ';' }) "\"$s\"" else s
}
