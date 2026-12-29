package com.repodex.engine.net

import com.repodex.engine.nowMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Spaces requests out so they never come faster than a rate limit allows.
public class Pacer(private val gapMillis: Long) {
    private val lock = Mutex()
    private var nextAt = 0L

    public suspend fun await() {
        if (gapMillis <= 0) return
        val wait = lock.withLock {
            val now = nowMillis()
            val at = maxOf(now, nextAt)
            nextAt = at + gapMillis
            at - now
        }
        if (wait > 0) delay(wait)
    }
}
