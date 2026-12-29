package com.repodex.core

import java.io.File

// Where RepoDex keeps its settings, run history and logs on this computer.
object AppPaths {
    val root: File by lazy {
        val os = System.getProperty("os.name").lowercase()
        val home = System.getProperty("user.home")
        val base = when {
            "win" in os -> System.getenv("APPDATA")?.let { File(it, "RepoDex") } ?: File(home, "AppData/Roaming/RepoDex")
            "mac" in os -> File(home, "Library/Application Support/RepoDex")
            else -> File(System.getenv("XDG_CONFIG_HOME") ?: "$home/.config", "repodex")
        }
        base.apply { mkdirs() }
    }

    val prefs: File get() = File(root, "prefs.json")
    val runs: File get() = File(root, "runs").apply { mkdirs() }
    val sourceData: File get() = File(root, "sources").apply { mkdirs() }
    val toolUse: File get() = File(root, "tool-use.log")
}
