package com.repodex.core

import com.repodex.engine.runtime.EngineHost
import com.repodex.engine.runtime.LogLine
import com.repodex.engine.runtime.PageJob
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonPrimitive

// What every source gets from RepoDex: saved settings and state, and a console that the screens can show.
class RepoDexHost(private val console: ConsoleLog?) : EngineHost {
    // A multi select stays a JSON list, as the Inkstone app hands it over.
    override fun setting(sourceId: String, key: String): String? = SourceStore.setting(sourceId, key)

    override suspend fun store(sourceId: String, key: String, json: String) = SourceStore.store(sourceId, key, json)

    override suspend fun retrieve(sourceId: String, key: String): String? = SourceStore.stored(sourceId, key)

    override suspend fun runPage(sourceId: String, job: PageJob): Result<String> =
        Result.failure(UnsupportedOperationException("executeInWebView is not in RepoDex yet, so this part needs the app"))

    override fun log(line: LogLine) {
        console?.add(line)
    }
}
