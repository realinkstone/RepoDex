package com.repodex.engine.browser

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

// How long a bot check is given to pass on its own.
public val ChallengeSettleBudget: Duration = 15.seconds

// A bot check is still showing after the browser was given time to pass it.
public class ChallengeStillShowing(public val url: String) : Exception("A bot check is still showing at $url")

// Opens the site in a window a person can see, so a check the hidden browser could not pass can be passed by hand.
// The window closes by itself once the check is passed, and solve returns then, or when the person closes it.
public fun interface ChallengeSolver {
    public suspend fun solve(url: String)
}

// Tells a bot check page, such as Cloudflare, from the page that was asked for.
public object ChallengeCheck {
    // Found on a challenge page only, whatever its status.
    private val interstitial = listOf("_cf_chl_opt", "<title>just a moment", "challenge-platform/h/", "cf-browser-verification")

    // Wording of older challenge and block pages, only trusted on an error status.
    private val blockPage = listOf(
        "attention required! | cloudflare",
        "enable javascript and cookies to continue",
        "checking your browser before accessing",
    )

    // Checks the Inkstone app also passes in its web view: a proof of work page (MangaDex's own, Anubis) on a 200,
    // and Vercel's firewall on a 403 or 429. Each needs all its markers, so an ordinary page never matches.
    private val proofOfWork = listOf("browser verification", "challenge-assets/challenge.js")
    private val anubis = listOf("making sure you", "not a bot", "within.website")

    public fun reason(status: Int, headers: Map<String, String>, body: String): String? {
        headers.entries.firstOrNull { it.key.equals("cf-mitigated", true) && it.value.lowercase().contains("challenge") }
            ?.let { return "cf-mitigated: ${it.value}" }
        val lower = body.take(20_000).lowercase()
        interstitial.firstOrNull { lower.contains(it) }?.let { return "status $status, \"$it\"" }
        if (status == 403 || status == 503) blockPage.firstOrNull { lower.contains(it) }?.let { return "status $status, \"$it\"" }
        val head = lower.take(4096)
        if (status == 200 && proofOfWork.all { it in head }) return "status 200, proof of work page"
        if (status == 200 && anubis.all { it in head }) return "status 200, Anubis"
        if (status == 403 || status == 429) {
            val vercel = headers.entries.firstOrNull { it.key.equals("x-vercel-mitigated", true) }?.value?.lowercase() == "challenge"
            if (vercel || "vercel security checkpoint" in head) return "status $status, Vercel checkpoint"
        }
        return null
    }
}

internal class ChallengeState(val challenged: Boolean, val complete: Boolean, val url: String) {
    val cleared: Boolean get() = !challenged && complete

    companion object {
        // A page in the middle of moving cannot answer, which means a check is moving on.
        val Navigating = ChallengeState(challenged = true, complete = false, url = "")
    }
}

internal object ChallengeWaiter {
    private val PollInterval = 250.milliseconds

    // A page that moves on can drop the answer to a script, so a window is asked again after this.
    private val AnswerLimit = 2.seconds

    // How many looks in a row must find the title of the site on a page still being read.
    private const val SiteLooks = 4

    // Waits while the page shows a bot check, up to the budget.
    suspend fun settle(page: RenderPage, budget: Duration = ChallengeSettleBudget) {
        val clock = TimeSource.Monotonic.markNow()
        var seen = false
        while (true) {
            val state = read(page)
            if (state.challenged && !seen) {
                seen = true
                BrowserLog.say("a bot check is showing at ${siteOf(state.url)}, waiting for it to clear")
            }
            if (state.cleared) {
                if (seen) BrowserLog.say("the bot check cleared after ${clock.elapsedNow().inWholeMilliseconds} ms")
                return
            }
            if (clock.elapsedNow() >= budget) {
                BrowserLog.say("gave up on the bot check after ${budget.inWholeSeconds} s")
                if (state.challenged) throw ChallengeStillShowing(state.url)
                return
            }
            delay(PollInterval)
        }
    }

    // Waits until the person is done with the window. True when they passed its check and it can be closed, false when they closed it.
    suspend fun personDone(window: RenderPage, closed: suspend () -> Unit): Boolean = coroutineScope {
        val passed = async { awaitPassed(window) }
        val gone = async { closed() }
        val done = select {
            gone.onAwait { false }
            passed.onAwait { true }
        }
        coroutineContext.cancelChildren()
        done
    }

    // Waits until a check that showed in the window gave way to the page behind it. The pass comes with the first answer of
    // the site, so the rest of that page is not waited for. A window that never showed a check stays for the person to close.
    private suspend fun awaitPassed(window: RenderPage) {
        var seen = false
        val checkTitles = mutableSetOf<String>()
        var looks = 0
        while (true) {
            val answer = withTimeoutOrNull(AnswerLimit) {
                try {
                    decodePageAnswer(window.eval(WINDOW_SCRIPT))
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
            }
            if (answer?.flag("passed") == true) return
            val title = answer?.text("title").orEmpty()
            if (answer?.flag("check") == true) {
                seen = true
                checkTitles += title
            } else if (seen && answer?.flag("read") == true) {
                return
            }
            // The scripts of a site can hold its page blank for long. A title that is not the one of the check, and stays, is the site.
            looks = if (seen && title.isNotEmpty() && title !in checkTitles) looks + 1 else 0
            if (looks >= SiteLooks) return
            delay(PollInterval)
        }
    }

    private suspend fun read(page: RenderPage): ChallengeState = try {
        val json = decodePageAnswer(page.eval(STATE_SCRIPT))
        ChallengeState(json.flag("challenged"), json.flag("complete"), json.text("url").orEmpty())
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        ChallengeState.Navigating
    }

    private const val STATE_SCRIPT = """
        (function () {
          var challenged = false;
          try {
            challenged = /^just a moment|^making sure you|^vercel security checkpoint/i.test(document.title || '')
              || location.href.indexOf('__cf_chl_') !== -1
              || !!document.querySelector('script[src*="challenge-platform/h/"]');
          } catch (e) {}
          var payload = JSON.stringify({ challenged: challenged, complete: document.readyState === 'complete', url: location.href });
          return btoa(unescape(encodeURIComponent(payload)));
        })()
    """

    // Goes by what the page holds and not by its address, which can keep the mark of a check after it was passed. A site can
    // give the check a title of its own, so its script counts too, and a page still being read may not have come to it yet.
    // The check of Alibaba passes by itself, often before the first look, and leaves a cookie that tells.
    private const val WINDOW_SCRIPT = """
        (function () {
          var check = /^just a moment|^making sure you|^vercel security checkpoint|^attention required! \| cloudflare|^ddos-guard/i.test(document.title || '')
            || !!window._cf_chl_opt
            || !!document.querySelector('script[src*="/orchestrate/chl_"], script[src*="challenge-assets/challenge.js"]')
            || !!document.querySelector('script[name^="aliyunwaf"], meta[name^="aliyun_waf"], #renderData');
          var read = document.readyState !== 'loading' && location.href !== 'about:blank';
          var passed = !check && !!document.title && /(^|; )acw_sc__v2=/.test(document.cookie);
          return btoa(unescape(encodeURIComponent(JSON.stringify({ check: check, read: read, passed: passed, title: document.title || '' }))));
        })()
    """
}
