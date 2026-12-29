package com.repodex.engine.check

import com.repodex.engine.browser.ChallengeCheck
import com.repodex.engine.net.Exchange
import com.repodex.engine.net.ExchangeKind

// Spots answers that are a bot check page instead of the real page.
public object BotCheck {
    public fun kindOf(exchange: Exchange): String? {
        if (exchange.kind != ExchangeKind.Network) return null
        val status = exchange.status ?: return null
        val head = exchange.responseBody?.take(4096)?.lowercase().orEmpty()
        if (exchange.responseHeaders["cf-mitigated"] == "challenge") return "Cloudflare"
        val cloudflare = listOf("just a moment", "cf-turnstile", "challenges.cloudflare.com").any { it in head }
        if ((status == 403 || status == 503) && cloudflare) return "Cloudflare"
        if ("browser verification" in head && ("challenge-assets" in head || "powblock" in head)) return "browser verification page"
        if (status == 403 && "bot challenge not passed" in head) return "bot check refusal"
        if ("ddos-guard" in head && status in 400..599) return "DDoS-Guard"
        if (status == 200 && listOf("making sure you", "not a bot", "within.website").all { it in head }) return "Anubis"
        if (exchange.responseBody?.let(ChallengeCheck::isWaitingPage) == true) return "\"One moment, please\" page"
        val vercel = exchange.responseHeaders["x-vercel-mitigated"] == "challenge" || "vercel security checkpoint" in head
        if ((status == 403 || status == 429) && vercel) return "Vercel checkpoint"
        return null
    }

    private val words = Regex("bot check|security check|cloudflare|challenge|captcha|turnstile|checkpoint|ddos-guard|just a moment|not a bot|anubis|one moment, please", RegexOption.IGNORE_CASE)

    // Whether a failure message reads like a bot check, for sources that throw their own words when they meet one.
    public fun inText(text: String): Boolean = words.containsMatchIn(text)
}

internal fun hostOf(url: String): String = url.substringAfter("://").substringBefore('/')
