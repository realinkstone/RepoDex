package com.repodex.core

import kotlinx.serialization.json.JsonPrimitive

// The scripts SiteBrowser runs in a page. Each is one expression, as the browser helper gives back the first statement.
object SiteScripts {
    private fun q(text: String) = JsonPrimitive(text).toString()

    // What a person can use on the page, numbered. The numbers are kept in the page for the next click.
    private const val EYES = """
      var tidy = function (s) { return (s || '').replace(/\s+/g, ' ').trim(); };
      var seen = function (e) { var r = e.getBoundingClientRect(), s = getComputedStyle(e); return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && s.display !== 'none'; };
      var controls = 'a[href], button, input:not([type=hidden]), select, textarea, summary, [role=button], [role=tab], [role=link], [role=menuitem], [role=option], [contenteditable=true]';
      var name = function (e) { var i = e.querySelector && e.querySelector('img[alt]'); return tidy(e.getAttribute('aria-label') || e.innerText || e.getAttribute('placeholder') || e.title || (i && i.alt) || e.name || '').slice(0, 90); };
    """

    // Whether the page is done: how far it is, how much it holds, and whether a bot check is showing.
    fun state(check: String): String = """
      (function () { var c = false; try { c = $check; } catch (e) {}
        return JSON.stringify({ url: location.href, title: document.title || '', ready: document.readyState, size: document.getElementsByTagName('*').length, check: !!c }); })()
    """.trimIndent()

    // Room for every address of a page with many pictures, so the later ones are not left out.
    const val ROOM = "(function () { try { performance.setResourceTimingBufferSize(4000); } catch (e) {} return 1; })()"

    // A thing keeps its number for as long as the page stands. With fresh only what is new or reads differently since the last look is told.
    fun view(limit: Int, fresh: Boolean): String = """
      (function () { $EYES
        var refs = window.__rdRefs = window.__rdRefs || [], said = window.__rdSaid = window.__rdSaid || {}, lines = [], known = {}, more = 0, same = 0;
        document.querySelectorAll(controls).forEach(function (e) {
          if (!seen(e)) return;
          var tag = e.tagName.toLowerCase(), role = e.getAttribute('role'), n = name(e), to = '';
          if (tag === 'a') { try { var u = new URL(e.href, location.href); to = u.host !== location.host ? u.href : u.hash && u.pathname === location.pathname ? u.hash : u.pathname + u.search; } catch (x) { to = e.getAttribute('href'); } }
          if (!n && !to) return;
          // The same link again, and the fourth of the buttons that differ by a number, such as those of a slide show, say nothing new.
          var key = to ? n + '|' + to : 'button ' + n.replace(/\d+/g, '#'); known[key] = (known[key] || 0) + 1;
          if (known[key] > (to ? 1 : 3) && !/^(input|select|textarea)$/.test(tag)) { if (!to) more++; return; }
          var at = refs.indexOf(e); if (at < 0) at = refs.push(e) - 1;
          var kind = role === 'tab' ? 'tab' : tag === 'a' ? 'link' : /^(input|select|textarea)$/.test(tag) ? 'field' : 'button';
          var state = e.getAttribute('aria-selected') === 'true' || e.checked ? ' (on)' : '';
          if (kind === 'field' && e.type !== 'password' && e.value) state += ' = ' + JSON.stringify(String(e.value).slice(0, 60));
          var line = '[' + (at + 1) + '] ' + kind + ' ' + JSON.stringify(n) + (to ? ' ' + to.slice(0, 160) : '') + state;
          if ($fresh && said[at] === line) same++; else if (lines.length < $limit) lines.push(line); else more++;
          said[at] = line;
        });
        var heads = Array.from(document.querySelectorAll('h1, h2, h3')).map(function (h) { return tidy(h.textContent) && h.tagName.toLowerCase() + ' ' + tidy(h.textContent).slice(0, 100); }).filter(Boolean).slice(0, 14);
        if ($fresh && said.heads === heads.join()) heads = []; else said.heads = heads.join();
        return JSON.stringify({ heads: heads, controls: lines, more: more, same: same }); })()
    """.trimIndent()

    // Presses what a number, a selector or a text names, the way a mouse does. This window has no tabs, so a link that asks for a new one opens here.
    fun press(ref: Int?, css: String?, text: String?): String = """
      (function () { $EYES var e = ${target(ref, css, text)};
        if (!e) return JSON.stringify({ missing: true });
        e.scrollIntoView({ block: 'center' });
        var a = e.closest('a[target]'); if (a) a.target = '_self';
        var r = e.getBoundingClientRect(), at = { bubbles: true, cancelable: true, composed: true, view: window, button: 0, clientX: r.left + r.width / 2, clientY: r.top + r.height / 2 };
        ['pointerdown', 'mousedown', 'pointerup', 'mouseup'].forEach(function (n) { e.dispatchEvent(new (n.indexOf('pointer') === 0 && window.PointerEvent ? PointerEvent : MouseEvent)(n, at)); });
        var said = JSON.stringify({ name: name(e), tag: e.tagName.toLowerCase() });
        setTimeout(function () { if (e.click) e.click(); else e.dispatchEvent(new MouseEvent('click', at)); }, 0);
        return said; })()
    """.trimIndent()

    // Fills a field as typing does, so the scripts of the page notice. A password is never filled in.
    fun type(ref: Int?, css: String?, words: String, submit: Boolean): String = """
      (function () { $EYES var e = ${target(ref, css, null)};
        if (!e) return JSON.stringify({ missing: true });
        if (e.type === 'password') return JSON.stringify({ secret: true });
        e.scrollIntoView({ block: 'center' }); e.focus();
        if (e.isContentEditable) e.textContent = ${q(words)};
        else { var p = Object.getOwnPropertyDescriptor(Object.getPrototypeOf(e), 'value'); if (p && p.set) p.set.call(e, ${q(words)}); else e.value = ${q(words)}; }
        ['input', 'change'].forEach(function (n) { e.dispatchEvent(new Event(n, { bubbles: true })); });
        if ($submit) setTimeout(function () {
          var k = { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true };
          var free = e.dispatchEvent(new KeyboardEvent('keydown', k)); e.dispatchEvent(new KeyboardEvent('keyup', k));
          if (free && e.form) { if (e.form.requestSubmit) e.form.requestSubmit(); else e.form.submit(); }
        }, 0);
        return JSON.stringify({ name: name(e), tag: e.tagName.toLowerCase() }); })()
    """.trimIndent()

    private fun target(ref: Int?, css: String?, text: String?): String = when {
        ref != null -> "(function () { var x = (window.__rdRefs || [])[${ref - 1}]; return x && x.isConnected ? x : null; })()"
        css != null -> "(function () { var all = Array.from(document.querySelectorAll(${q(css)})); return all.filter(seen)[0] || all[0]; })()"
        else -> """(function () { var want = ${q(text.orEmpty().trim().lowercase())}, all = Array.from(document.querySelectorAll(controls)).filter(seen);
            return all.filter(function (x) { return name(x).toLowerCase() === want; })[0] || all.filter(function (x) { return name(x).toLowerCase().indexOf(want) >= 0; })[0]; })()"""
    }

    fun move(action: String): String = when (action) {
        "back" -> "(history.back(), 1)"
        "forward" -> "(history.forward(), 1)"
        "reload" -> "(location.reload(), 1)"
        "top" -> "(window.scrollTo(0, 0), 1)"
        "down" -> "(window.scrollBy(0, innerHeight * 0.9), 1)"
        // Pictures and lists that load as a person reads need every part of the page passed, not only its end.
        else -> "new Promise(function (done) { var n = 0; (function go() { window.scrollBy(0, innerHeight * 0.8); n++; if (n > 60 || scrollY + innerHeight >= document.documentElement.scrollHeight - 4) done(n); else setTimeout(go, 90); })(); })"
    }

    // The whole page, or the parts a selector finds.
    fun html(css: String?): String =
        if (css == null) "document.documentElement.outerHTML" else "Array.from(document.querySelectorAll(${q(css)})).slice(0, 40).map(function (e) { return e.outerHTML; }).join('\\n')"

    fun text(css: String?): String =
        if (css == null) "document.body ? document.body.innerText : ''" else "Array.from(document.querySelectorAll(${q(css)})).slice(0, 200).map(function (e) { return e.innerText || e.textContent; }).join('\\n')"

    // Data a site puts in its page for its own scripts and for search engines.
    const val DATA = """(function () { return JSON.stringify(Array.from(document.querySelectorAll('script[type="application/json"], script[type="application/ld+json"], script:not([src])')).map(function (s) {
        return { id: s.id || '', type: s.type || 'script', size: s.textContent.length, text: s.textContent.trim() }; }).filter(function (d) { return d.size > 60 && (d.type !== 'script' || /[=(]\s*[\[{"]/.test(d.text.slice(0, 400))); })
        .sort(function (a, b) { return (a.type === 'script') - (b.type === 'script') || b.size - a.size; }).slice(0, 12)); })()"""

    // Keeps what the page asks for from now on: how, what it sent and what came back. It is only put in once the page stands and shows no bot check.
    const val RECORD = """
      (function () { if (window.__rdNet) return 1; var list = window.__rdNet = [];
        var keep = function (r) { list.push(r); if (list.length > 300) list.shift(); return r; };
        var whole = function (u) { try { return new URL(u, location.href).href; } catch (e) { return String(u); } };
        // What a person signs in with is never kept.
        var words = function (b) { return plain(b).replace(/(pass(?:word|wd|code|phrase)?|pwd|otp|secret)("?\s*[:=]\s*)("(?:[^"\\]|\\.)*"|[^&,}\s]*)/gi, '${'$'}1${'$'}2***'); };
        var plain = function (b) { try { if (b === undefined || b === null) return ''; if (typeof b === 'string') return b.slice(0, 6000); if (b instanceof URLSearchParams) return String(b).slice(0, 6000);
          if (b instanceof FormData) return Array.from(b.entries()).map(function (p) { return p[0] + '=' + (typeof p[1] === 'string' ? p[1] : '(file)'); }).join('&').slice(0, 6000); } catch (e) {} return '(data)'; };
        var F = window.fetch;
        if (F) window.fetch = function (i, o) {
          var r = keep({ method: String((o && o.method) || (i && i.method) || 'GET').toUpperCase(), url: whole((i && i.url) || i), sent: words(o && o.body), at: performance.now() });
          return F.apply(this, arguments).then(function (a) {
            r.status = a.status; r.kind = a.headers.get('content-type') || '';
            if (/json|text|xml|javascript|graphql/i.test(r.kind)) try { a.clone().text().then(function (t) { r.size = t.length; r.answer = t.slice(0, 120000); }, function () {}); } catch (e) {}
            return a; }, function (e) { r.error = String((e && e.message) || e); throw e; });
        };
        var X = XMLHttpRequest.prototype, open = X.open, send = X.send;
        X.open = function (m, u) { this.__rd = { method: String(m).toUpperCase(), url: whole(u) }; return open.apply(this, arguments); };
        X.send = function (b) { var x = this, r = x.__rd; if (r) { r.sent = words(b); r.at = performance.now(); keep(r);
          x.addEventListener('loadend', function () { r.status = x.status; try { r.kind = x.getResponseHeader('content-type') || ''; var t = x.responseType === '' || x.responseType === 'text' ? x.responseText : x.responseType === 'json' ? JSON.stringify(x.response) : ''; r.size = t.length; r.answer = t.slice(0, 120000); } catch (e) {} }); }
          return send.apply(this, arguments); };
        return 1; })()"""

    // Every address the page asked for, oldest first. The browser itself keeps the list, and what was recorded adds the details.
    fun requests(filter: String, all: Boolean, answers: Boolean): String = """
      (function () { var want = ${q(filter.lowercase())}, got = {}, out = [];
        (window.__rdNet || []).forEach(function (r) { got[r.url] = 1; out.push({ how: r.method, url: r.url, status: r.status, kind: r.kind, size: r.size, sent: r.sent, at: r.at, error: r.error, answer: $answers ? r.answer : undefined }); });
        performance.getEntriesByType('resource').forEach(function (e) { var data = /^(fetch|xmlhttprequest|beacon)$/.test(e.initiatorType);
          if (got[e.name] || !($all || data)) return; got[e.name] = 1;
          out.push({ how: data ? 'request' : e.initiatorType, url: e.name, status: e.responseStatus || undefined, size: e.decodedBodySize || undefined, at: e.startTime }); });
        out = out.filter(function (r) { return !want || r.url.toLowerCase().indexOf(want) >= 0; }).sort(function (a, b) { return a.at - b.at; });
        return JSON.stringify($answers ? out.slice(-1) : out.map(function (r) { delete r.at; return r; })); })()
    """.trimIndent()

    // Tells whether the page came to run the script with this mark. One with a mistake in how it is written never does.
    fun ran(mark: Int): String = "window.__rdRan === $mark"

    // Runs what an AI app wrote and gives its value as text, or the words of its error.
    fun own(script: String, mark: Int): String {
        val body = script.trim().trimEnd(';')
        val value = if (Regex("(^|[;{\\s])return\\b").containsMatchIn(body)) "(async function () { $body\n })()" else "($body\n)"
        return "(async function () { window.__rdRan = $mark; try { var v = await $value; return typeof v === 'string' ? v : v === undefined ? 'undefined' : JSON.stringify(v); } catch (e) { return 'Error: ' + ((e && e.message) || e); } })()"
    }
}
