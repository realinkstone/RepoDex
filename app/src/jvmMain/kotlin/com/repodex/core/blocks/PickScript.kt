package com.repodex.core.blocks

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray

// The script put into a picked page. With a server it talks to RepoDex over the local address, without one the site window reads its queue.
object PickScript {
    // The theme of the app when a page opens. The screen sets it, and tells open pages about a change.
    @Volatile
    var dark: Boolean = true

    fun make(
        server: String?,
        version: Int,
        seq: Int,
        reveal: List<String> = emptyList(),
        ask: String = "",
        bar: Boolean = true,
        dark: Boolean = this.dark,
    ): String = Body
        .replace("SHOWBAR", bar.toString())
        .replace("ISDARK", dark.toString())
        .replace("VERSION", version.toString())
        .replace("SEQ", seq.toString())
        .replace("SERVER", server?.let { JsonPrimitive(it).toString() } ?: "null")
        .replace("REVEALS", buildJsonArray { reveal.forEach { add(JsonPrimitive(it)) } }.toString())
        .replace("FIRSTASK", JsonPrimitive(ask).toString())

    // A bar at the bottom says what RepoDex wants next. A click answers it, a right click opens every choice for the part.
    // Every style is set from the script, as a site can forbid style sheets that are not its own.
    private const val Body = """
(function () {
  if (window.__tsPickOn) return; window.__tsPickOn = true; window.__tsPicks = window.__tsPicks || [];
  var server = SERVER, V = VERSION, S = SEQ, R = REVEALS, ASK = FIRSTASK, BAR = SHOWBAR;
  var paper = { tile: '#FFFCF4', soft: '#EDE4D0', line: '#D9D1BF', text: '#1A1712', text2: '#5B5447', text3: '#756C5A', seal: '#B5342A', wash: 'rgba(181,52,42,.13)', onSeal: '#FFF8EC', ok: '#18794E', bad: '#B8272C', shade: 'rgba(26,23,18,.28)' };
  var ink = { tile: '#18150F', soft: '#2A251C', line: '#3A342A', text: '#F3ECDC', text2: '#B3A995', text3: '#8C8372', seal: '#E0503F', wash: 'rgba(224,80,63,.18)', onSeal: '#100E0B', ok: '#4CC38A', bad: '#F66F81', shade: 'rgba(0,0,0,.5)' };
  var C = ISDARK ? ink : paper, waiting = false, sayOk = true;
  var font = 'font:500 13px/19px Inter,-apple-system,Segoe UI,system-ui,sans-serif;letter-spacing:0;text-transform:none;text-align:left;box-sizing:border-box;';
  function make(tag, id) { var e = document.createElement(tag); if (id) e.id = id; return e; }
  function send(o) { if (server) { var x = new XMLHttpRequest(); x.open('POST', server + '/event'); x.send(JSON.stringify(o)); } else window.__tsPicks.push(o); }
  function mine(t) { return t && t.closest && t.closest('#__ts_menu, #__ts_bar, #__ts_say'); }
  var box = make('div', '__ts_box'), bar = make('div', '__ts_bar'), dot = make('span'), askText = make('div'), say = make('div', '__ts_say');
  box.style.display = 'none'; say.style.display = 'none';
  function button(label, act) {
    var b = make('button'); b.textContent = label;
    b.onclick = function (e) { e.preventDefault(); e.stopPropagation(); act(b); };
    b.onmouseenter = function () { b.style.background = C.soft; }; b.onmouseleave = function () { b.style.background = 'transparent'; };
    return b;
  }
  var skip = button('Skip', function () { send({ skip: true }); });
  var buttons = [skip];
  bar.appendChild(dot); bar.appendChild(askText); bar.appendChild(skip);
  if (server) { buttons.push(button('Show hidden parts', function (b) { revealAll(); b.textContent = 'Hidden parts shown'; })); bar.appendChild(buttons[1]); }
  function outline(ok) { box.style.borderColor = ok ? C.ok : C.seal; }
  function paint() {
    var shown = box.style.display, said = say.style.display, skipped = skip.style.display;
    var at = ['left', 'top', 'width', 'height'].map(function (k) { return box.style[k]; });
    box.style.cssText = 'position:fixed;pointer-events:none;z-index:2147483646;box-sizing:border-box;border:2px solid ' + C.seal + ';background:' + C.wash + ';border-radius:5px;transition:left .09s,top .09s,width .09s,height .09s';
    ['left', 'top', 'width', 'height'].forEach(function (k, i) { box.style[k] = at[i]; }); box.style.display = shown;
    var card = 'position:fixed;left:50%;transform:translateX(-50%);max-width:92vw;z-index:2147483647;background:' + C.tile + ';color:' + C.text + ';' + font + 'border:1px solid ' + C.line + ';border-radius:16px;box-shadow:0 14px 34px ' + C.shade + ';';
    bar.style.cssText = card + 'bottom:16px;display:flex;align-items:center;gap:10px;padding:9px 10px 9px 16px';
    dot.style.cssText = 'flex:none;width:8px;height:8px;border-radius:50%;background:' + C.seal;
    askText.style.cssText = font + 'color:' + C.text;
    buttons.forEach(function (b) {
      b.style.cssText = 'flex:none;margin:0;background:transparent;color:' + C.text + ';border:1px solid ' + C.line + ';border-radius:99px;padding:4px 13px;height:auto;width:auto;box-shadow:none;' + font + 'cursor:pointer;white-space:nowrap';
    });
    skip.style.display = skipped;
    say.style.cssText = card + 'bottom:' + (BAR ? 74 : 16) + 'px;padding:9px 16px';
    say.style.color = sayOk ? C.ok : C.bad; say.style.borderColor = sayOk ? C.ok : C.bad; say.style.display = said;
  }
  function setAsk(text) {
    ASK = text || '';
    askText.textContent = ASK ? ASK : 'Done here. Right-click any part to see every choice for it.';
    skip.style.display = ASK ? '' : 'none';
  }
  var sayTimer = null;
  function setSay(text, ok) {
    sayOk = ok; say.textContent = text; say.style.display = 'block'; paint();
    clearTimeout(sayTimer); sayTimer = setTimeout(function () { say.style.display = 'none'; }, 5000);
  }
  function unhide(el) {
    for (var x = el; x && x !== document.documentElement; x = x.parentElement) {
      var s = getComputedStyle(x);
      if (s.display === 'none') x.style.setProperty('display', x.tagName === 'LI' ? 'list-item' : (/^(A|SPAN|IMG|B|I|EM|STRONG)$/.test(x.tagName) ? 'inline-block' : 'block'), 'important');
      if (s.visibility === 'hidden') x.style.setProperty('visibility', 'visible', 'important');
      if (s.opacity === '0') x.style.setProperty('opacity', '1', 'important');
    }
  }
  function reveal() { R.forEach(function (css) { try { var l = document.querySelectorAll(css); for (var k = 0; k < l.length && k < 300; k++) unhide(l[k]); } catch (e) {} }); }
  function revealAll() {
    var skipCss = 'nav,header,form,[role=dialog],.modal,[class*=modal],[class*=popup],[class*=menu],[class*=drawer],script,style,template,noscript,svg,#__ts_box,#__ts_menu,#__ts_bar,#__ts_say';
    var all = document.body.querySelectorAll('*'), n = 0;
    for (var k = 0; k < all.length && n < 400; k++) {
      var el = all[k];
      if (getComputedStyle(el).display !== 'none' || el.closest(skipCss)) continue;
      if (el.querySelector('img') || (el.textContent || '').trim().length >= 20) { unhide(el); n++; }
    }
  }
  function add() {
    if (!document.body) { setTimeout(add, 100); return; }
    document.body.appendChild(box); if (BAR) document.body.appendChild(bar); document.body.appendChild(say);
    paint(); setAsk(ASK);
    if (server) reveal();
  }
  add();
  function place(t) {
    var r = t.getBoundingClientRect();
    box.style.display = 'block'; box.style.left = (r.left - 2) + 'px'; box.style.top = (r.top - 2) + 'px'; box.style.width = (r.width + 4) + 'px'; box.style.height = (r.height + 4) + 'px';
  }
  var over = null;
  document.addEventListener('mouseover', function (e) {
    if (mine(e.target)) { over = null; box.style.display = 'none'; return; }
    over = e.target; outline(false); place(over);
  }, true);
  document.addEventListener('scroll', function () { if (over) place(over); }, true);
  document.addEventListener('mouseleave', function () { over = null; box.style.display = 'none'; });
  function print(t, menu) {
    var a = t.closest('a'), img = t.tagName === 'IMG' ? t : (t.querySelector && !t.innerText ? t.querySelector('img') : null);
    return { tag: t.tagName.toLowerCase(), id: t.id || '', cls: typeof t.className === 'string' ? t.className : '',
      text: ((t.innerText || '').trim() || (t.textContent || '').replace(/\s+/g, ' ').trim()).slice(0, 200), href: (a && a.href) || '', menu: menu,
      src: img ? (img.getAttribute('data-ts-src') || img.getAttribute('data-src') || img.getAttribute('data-lazy-src') || img.currentSrc || img.src || '') : '' };
  }
  function closeMenu() { var m = document.getElementById('__ts_menu'); if (m) m.remove(); }
  function grab(e, menu) {
    if (mine(e.target)) return;
    e.preventDefault(); e.stopPropagation();
    window.__tsX = e.clientX; window.__tsY = e.clientY; waiting = true;
    send(print(e.target, menu));
    outline(true); closeMenu();
  }
  document.addEventListener('click', function (e) { grab(e, !ASK); }, true);
  document.addEventListener('contextmenu', function (e) { grab(e, true); }, true);
  document.addEventListener('submit', function (e) { e.preventDefault(); }, true);
  document.addEventListener('keydown', function (e) { if (e.key === 'Escape') closeMenu(); }, true);
  // The pop-up opens only on the page that was clicked, as the same page can be open in two places.
  function showMenu(list, note) {
    if (!waiting) return; waiting = false;
    outline(false); closeMenu();
    var room = document.documentElement.clientWidth || innerWidth, m = make('div', '__ts_menu'), wide = Math.min(360, room - 16);
    m.style.cssText = 'position:fixed;z-index:2147483647;left:0;top:0;width:' + wide + 'px;max-height:60vh;overflow:auto;background:' + C.tile + ';color:' + C.text + ';' + font + 'border:1px solid ' + C.line + ';border-radius:16px;box-shadow:0 18px 44px ' + C.shade + ';padding:6px';
    var head = make('div'); head.style.cssText = font + 'padding:7px 11px 6px;color:' + C.text3 + ';font-size:12px';
    head.textContent = note || (list.length ? 'Pick what this part is' : 'Nothing fits this part here'); m.appendChild(head);
    list.forEach(function (s, i) {
      var row = make('div'); row.style.cssText = 'padding:8px 11px;border-radius:10px;cursor:pointer';
      row.onmouseenter = function () { row.style.background = C.wash; }; row.onmouseleave = function () { row.style.background = 'transparent'; };
      var t = make('div'); t.textContent = s.title; t.style.cssText = font + 'font-weight:600;color:' + C.text;
      var d = make('div'); d.textContent = s.sample; d.style.cssText = font + 'font-size:12px;font-weight:400;color:' + C.text2 + ';margin-top:1px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis';
      row.appendChild(t); if (s.sample) row.appendChild(d);
      row.addEventListener('click', function (e) { e.preventDefault(); e.stopPropagation(); send({ choose: i }); closeMenu(); });
      m.appendChild(row);
    });
    document.body.appendChild(m);
    var tall = m.offsetHeight, x = Math.max(8, Math.min(window.__tsX, room - wide - 8)), y = window.__tsY + 12;
    if (y + tall > innerHeight - 8) y = Math.max(8, window.__tsY - tall - 12);
    m.style.left = x + 'px'; m.style.top = y + 'px';
  }
  window.__tsUpdate = function (m) {
    if ('dark' in m) { C = m.dark ? ink : paper; closeMenu(); paint(); }
    if ('ask' in m) setAsk(m.ask);
    if (m.say) { outline(false); waiting = false; setSay(m.say, m.ok); }
    if (m.list) showMenu(m.list, m.note);
    if (m.revealAll) revealAll();
  };
  if (server) {
    setInterval(function () {
      var x = new XMLHttpRequest(); x.open('GET', server + '/menu?v=' + V + '&s=' + S);
      x.onload = function () { try { var m = JSON.parse(x.responseText); if (m.reload) { location.reload(); return; } if (m.seq > S) { S = m.seq; window.__tsUpdate(m); } } catch (e) {} };
      x.send();
    }, 350);
  }
})()
"""
}
