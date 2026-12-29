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

    // A hosting firewall's page that looks the browser over and loads itself again, on any status, often a 200.
    private val waiting = listOf("<title>one moment, please", "request is being verified")

    internal fun isWaitingPage(body: String): Boolean = body.take(20_000).lowercase().let { text -> waiting.all { it in text } }

    // An expression that tells, in an open page, whether that page is a bot check.
    public val pageScript: String get() = ChallengeWaiter.CHECK

    public fun reason(status: Int, headers: Map<String, String>, body: String): String? {
        headers.entries.firstOrNull { it.key.equals("cf-mitigated", true) && it.value.lowercase().contains("challenge") }
            ?.let { return "cf-mitigated: ${it.value}" }
        val lower = body.take(20_000).lowercase()
        interstitial.firstOrNull { lower.contains(it) }?.let { return "status $status, \"$it\"" }
        if (status == 403 || status == 503) blockPage.firstOrNull { lower.contains(it) }?.let { return "status $status, \"$it\"" }
        if (isWaitingPage(lower)) return "status $status, a page that verifies the browser"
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

// How the window of a check ended: the site let the person in, they closed it, or a check that runs by itself never let go.
internal enum class PassEnd {
    Passed,
    Closed,
    Refused,
    ;

    fun words(site: String): String = when (this) {
        Passed -> "$site shows, so its window is done"
        Closed -> "the window for $site was closed"
        Refused -> "the check at $site runs by itself and did not let this browser in"
    }
}

internal object ChallengeWaiter {
    private val PollInterval = 250.milliseconds

    // A page that moves on can drop the answer to a script, so a window is asked again after this.
    private val AnswerLimit = 2.seconds

    // How many looks in a row must find the site before a window that has not clearly passed is done.
    private const val SiteLooks = 4

    // A check that runs by itself loads its page again every few seconds. One that still does after this will not let go.
    private val SelfRunLimit = 45.seconds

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

    // Waits until the window is done with. Unless the person closed it, it is still open and can be closed.
    suspend fun personDone(window: RenderPage, selfRunLimit: Duration = SelfRunLimit, closed: suspend () -> Unit): PassEnd = coroutineScope {
        val passed = async { awaitPassed(window, selfRunLimit) }
        val gone = async { closed() }
        val done = select {
            gone.onAwait { PassEnd.Closed }
            passed.onAwait { it }
        }
        coroutineContext.cancelChildren()
        done
    }

    // Waits until the site shows in the window. After a check its first answer is enough, so the rest of that page is not
    // waited for. One check can follow another, so a page that is neither a check nor clearly the site has to stay a moment.
    // A window that never showed a check is done once the site stays, and is left to the person while it is anything else.
    private suspend fun awaitPassed(window: RenderPage, selfRunLimit: Duration): PassEnd {
        var seen = false
        val checkTitles = mutableSetOf<String>()
        var titled = 0
        var quiet = 0
        var selfRun: TimeSource.Monotonic.ValueTimeMark? = null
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
            if (answer?.flag("passed") == true) return PassEnd.Passed
            val title = answer?.text("title").orEmpty()
            val site = answer?.flag("site") == true
            if (answer?.flag("check") == true) {
                seen = true
                checkTitles += title
                selfRun = if (answer.flag("self")) selfRun ?: TimeSource.Monotonic.markNow() else null
            } else if (seen && site) {
                return PassEnd.Passed
            }
            if (selfRun != null && selfRun.elapsedNow() >= selfRunLimit) return PassEnd.Refused
            quiet = if (site || (seen && answer?.flag("read") == true && !answer.flag("check"))) quiet + 1 else 0
            // The scripts of a site can hold its page blank for long. A title that is not the one of the check, and stays, is the site.
            titled = if (seen && title.isNotEmpty() && title !in checkTitles) titled + 1 else 0
            if (quiet >= SiteLooks || titled >= SiteLooks) return PassEnd.Passed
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

    // The page that verifies the browser and loads itself again, with no part for a person.
    private const val SELF_RUN = """(/^one moment, please/i.test(document.title || '')
            && /request is being verified/i.test((document.body && document.body.textContent || '').slice(0, 5000)))"""

    // Whether the page is a bot check. Goes by what the page holds and not by its address, which can keep the mark of a check
    // after it was passed. A site can give the check a title of its own, so its script counts too.
    internal const val CHECK = """(/^just a moment|^making sure you|^vercel security checkpoint|^ddos-guard/i.test(document.title || '')
            || !!window._cf_chl_opt
            || !!document.querySelector('script[src*="/orchestrate/chl_"], script[src*="challenge-assets/challenge.js"]')
            || !!document.querySelector('script[name^="aliyunwaf"], meta[name^="aliyun_waf"], #renderData')
            || $SELF_RUN)"""

    private const val STATE_SCRIPT = """
        (function () {
          var challenged = false;
          try { challenged = $CHECK; } catch (e) {}
          var payload = JSON.stringify({ challenged: challenged, complete: document.readyState === 'complete', url: location.href });
          return btoa(unescape(encodeURIComponent(payload)));
        })()
    """

    // A page still being read may not have come to its check yet. The site is known by its links to itself, which a check
    // page has next to none of, or by an answer that is no page at all. A box to tick inside the site is left to the person.
    // The check of Alibaba passes by itself, often before the first look, and leaves a cookie that tells.
    private const val WINDOW_SCRIPT = """
        (function () {
          var self = $SELF_RUN;
          var check = $CHECK || /^attention required! \| cloudflare/i.test(document.title || '');
          var read = document.readyState !== 'loading' && location.href !== 'about:blank';
          var own = Array.prototype.filter.call(document.links, function (a) { return a.host === location.host; }).length;
          var box = !!document.querySelector('.cf-turnstile, .h-captcha, .g-recaptcha, iframe[src*="challenges.cloudflare.com"], iframe[src*="hcaptcha.com"]');
          var site = read && !check && !box && (own >= 8 || !/html/i.test(document.contentType || 'html'));
          var passed = !check && !!document.title && /(^|; )acw_sc__v2=/.test(document.cookie);
          return btoa(unescape(encodeURIComponent(JSON.stringify({ check: check, self: self, read: read, site: site, passed: passed, title: document.title || '' }))));
        })()
    """
}
