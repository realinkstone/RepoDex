package com.repodex.engine.runtime

internal actual fun readEngineFile(name: String): String {
    val stream = EngineFiles::class.java.getResourceAsStream("/repodex-engine/$name")
        ?: error("The engine file $name is missing from the build")
    return stream.use { it.readBytes().decodeToString() }
}
