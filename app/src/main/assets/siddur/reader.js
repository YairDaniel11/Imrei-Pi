/* reader.js — the prayer reader shown inside the app's WebView.
 *
 * Builds one prayer with the siduron engine (calendar → services/assembler →
 * render), applies the display settings, and talks to the native app through
 * window.SiduriHost (an Android JavascriptInterface; absent in a desktop browser).
 *
 * Native → JS:  SiduriReader.open(params), .setDisplay(display), .page(dir),
 *               .scrollBy(px), .jump(anchor), .autoscroll(on), .setSpeed(level)
 * JS → native:  SiduriHost.onLoaded(title, navJson), .onError(msg),
 *               .onTapCenter(), .onAutoscroll(on)
 */
(function (global) {
  'use strict';

  var Host = global.SiduriHost || null;
  var doc = global.document;

  var SERVICES = {
    shacharit: { he: 'שחרית', template: function (n) { return 'shacharit_' + n; }, weekday: 'shacharit' },
    mincha: { he: 'מנחה', template: function () { return 'mincha'; }, weekday: 'mincha' },
    maariv: { he: 'מעריב', template: function (n) { return 'maariv_' + n; }, weekday: 'arvit' },
    omer: { he: 'ספירת העומר', template: function (n) { return 'sefirat_haomer_' + n; } },
    slichot: { he: 'סליחות' },
  };

  var state = {
    params: null,       // last open() params
    raw: '',            // engine HTML before display transforms
    display: {
      divineName: 'yy', nikud: true, teamim: true, align: 'right',
      fontSize: 22, lineHeight: 1.5, fontFamily: '', margin: 6,
      colors: null, speed: 3,
    },
    auto: false,
  };

  /* ────────────── helpers ────────────── */
  function parseDate(s) {
    var m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(s || '');
    if (!m) { var d = new Date(); return new Date(d.getFullYear(), d.getMonth(), d.getDate()); }
    return new Date(+m[1], +m[2] - 1, +m[3]);
  }
  function call(name) {
    if (!Host || typeof Host[name] !== 'function') return;
    try { Host[name].apply(Host, Array.prototype.slice.call(arguments, 1)); } catch (e) { /* ignore */ }
  }
  function esc(s) { return String(s == null ? '' : s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;'); }
  function content() { return doc.getElementById('content'); }
  function setState(kind, title, msg) {
    var R = global.SiduronRender;
    content().innerHTML = R && R.stateHtml ? R.stateHtml(kind, title, { message: msg })
      : '<div class="state">' + esc(title) + '</div>';
  }

  // Which Shabbat / Yom-Tov service applies (mirrors siduron js/app.js).
  function shabbatKey(id, flags) {
    var f = (flags && flags.flags) || [];
    return (id === 'shacharit' || id === 'mincha' || id === 'maariv') && f.indexOf('shabbat') >= 0 ? id : null;
  }
  function yomtovKey(id, flags) {
    var f = (flags && flags.flags) || [];
    function has(x) { return f.indexOf(x) >= 0; }
    var chm = has('chol_hamoed_pesach') || has('chol_hamoed_sukkot');
    var yt = (has('pesach') || has('shavuot') || has('sukkot') || has('shemini_atzeret') || has('simchat_torah')) && !chm;
    return yt && (id === 'shacharit' || id === 'mincha' || id === 'maariv') ? id : null;
  }
  function maariveNight(flags) {
    var f = (flags && flags.flags) || [];
    function has(x) { return f.indexOf(x) >= 0; }
    if (has('yom_kippur')) return 'ליל יום כיפור';
    if (has('rosh_hashanah')) return 'ליל ראש השנה';
    if (has('shabbat')) return 'ליל שבת';
    if (has('pesach') && !has('chol_hamoed_pesach')) return 'ליל פסח';
    if (has('shavuot')) return 'ליל שבועות';
    if (has('sukkot') && !has('chol_hamoed_sukkot')) return 'ליל סוכות';
    if (has('shemini_atzeret')) return 'ליל שמיני עצרת';
    if (has('simchat_torah')) return 'ליל שמחת תורה';
    if (has('motzaei_shabbat')) return 'מוצאי שבת';
    return '';
  }

  /* ────────────── building a prayer ────────────── */
  // Resolves to { html, nav, title }.
  function build(p) {
    var S = global.SiduronServices, E = global.SiduronExtras, C = global.SiduronCalendar;
    var nusach = p.nusach || 'edot_mizrach';
    var ctx = {
      nusach: nusach, gender: p.gender || 'male', isInIsrael: p.isInIsrael !== false,
      withMinyan: p.withMinyan !== false, purimDate: p.purimDate || 'fourteenth',
    };
    var flags = C.flagsFor(parseDate(p.date), ctx);

    if (p.extra) {
      var item = (E.list() || []).filter(function (x) { return x.id === p.extra; })[0];
      var ek = E.dataKey(p.extra, nusach);
      return loadKeys(ek ? [ek] : []).then(function () {
        var r = E.renderExtra(p.extra, nusach, flags);
        return { html: r.html, nav: r.nav || [], title: item ? item.title : '' };
      });
    }

    var id = p.service || 'shacharit', svc = SERVICES[id] || SERVICES.shacharit;
    var yt = yomtovKey(id, flags), sh = shabbatKey(id, flags);
    var keys = S.requiredData(nusach, id, flags, { weekday: svc.weekday || null, yomtov: yt, shabbat: sh });
    if (S.retainData) S.retainData(keys);
    return loadKeys(keys).then(function () {
      var result;
      if (id === 'slichot') {
        if (!S.hasSlichot(nusach, flags)) {
          return { html: global.SiduronRender.stateHtml('empty', 'אין סליחות היום בנוסח זה'), nav: [], title: svc.he };
        }
        result = S.renderSlichot(nusach, flags);
      } else if (yt && S.hasYomtov(nusach, yt)) {
        result = S.renderYomtov(nusach, yt, flags);
      } else if (sh && S.hasShabbat(nusach, sh)) {
        result = S.renderShabbat(nusach, sh, flags);
      } else if (svc.weekday && S.has(nusach, svc.weekday)) {
        result = S.render(nusach, svc.weekday, flags);
      } else {
        var segs = global.SiduronAssembler.assemble(svc.template(nusach), ctx, flags);
        result = global.SiduronRender.render(segs);
      }
      var night = id === 'maariv' ? maariveNight(flags) : '';
      return { html: result.html, nav: result.nav || [], title: night ? svc.he + ' · ' + night : svc.he };
    });
  }
  function loadKeys(keys) {
    var S = global.SiduronServices;
    return Promise.all((keys || []).filter(Boolean).map(function (k) { return S.loadData(k); }));
  }

  /* ────────────── display transforms ────────────── */
  var TEAMIM_RE = /[֑-֯]/g;
  var NIKUD_RE = /[ְ-ׇֽֿׁׂׅׄ]/g;
  function transform(html) {
    var d = state.display;
    html = global.SiduriDivineName.apply(html, d.divineName);
    if (!d.teamim || !d.nikud) html = html.replace(TEAMIM_RE, '');
    if (!d.nikud) html = html.replace(NIKUD_RE, '');
    return html;
  }
  function paint(keepScroll) {
    var sc = doc.scrollingElement || doc.documentElement;
    var ratio = keepScroll && sc.scrollHeight > 0 ? sc.scrollTop / sc.scrollHeight : 0;
    content().innerHTML = '<div class="prayer">' + transform(state.raw) + '</div>';
    if (keepScroll) sc.scrollTop = ratio * sc.scrollHeight;
  }
  function applyCss() {
    var d = state.display, r = doc.documentElement.style, c = d.colors || {};
    r.setProperty('--fs', d.fontSize + 'px');
    r.setProperty('--lh', String(d.lineHeight));
    r.setProperty('--pad', d.margin + 'px');
    r.setProperty('--ff', d.fontFamily ? '"' + d.fontFamily + '", serif' : 'serif');
    if (c.bg) r.setProperty('--bg', c.bg);
    if (c.text) r.setProperty('--text', c.text);
    if (c.instr) r.setProperty('--instr', c.instr);
    if (c.accent) r.setProperty('--accent', c.accent);
    if (c.subtle) r.setProperty('--subtle', c.subtle);
    doc.documentElement.setAttribute('data-align', d.align === 'justify' ? 'justify' : 'right');
    doc.documentElement.setAttribute('data-dark', c.dark ? '1' : '0');
  }

  /* ────────────── scrolling ────────────── */
  function scroller() { return doc.scrollingElement || doc.documentElement; }
  function page(dir) {
    var sc = scroller(), h = global.innerHeight;
    // keep one line of overlap so the reader doesn't lose their place
    var step = Math.max(40, h - state.display.fontSize * state.display.lineHeight * 1.2);
    sc.scrollTop += dir * step;
  }
  var autoLast = 0, autoAcc = 0, holdUntil = 0;
  function pxPerSec() {
    // level 1..10 → roughly 0.25..4 lines per second
    var line = state.display.fontSize * state.display.lineHeight;
    return line * 0.25 * Math.pow(1.36, (state.display.speed || 3) - 1);
  }
  function autoTick(ts) {
    if (!state.auto) return;
    if (autoLast && ts > holdUntil) {
      autoAcc += (ts - autoLast) / 1000 * pxPerSec();
      var whole = Math.floor(autoAcc);
      if (whole >= 1) {
        var sc = scroller(), before = sc.scrollTop;
        sc.scrollTop = before + whole;
        autoAcc -= whole;
        if (sc.scrollTop === before && before > 0) { setAuto(false); return; }  // reached the end
      }
    }
    autoLast = ts;
    global.requestAnimationFrame(autoTick);
  }
  function setAuto(on) {
    on = !!on;
    if (state.auto === on) return;
    state.auto = on; autoLast = 0; autoAcc = 0;
    if (on) global.requestAnimationFrame(autoTick);
    call('onAutoscroll', on);
  }

  /* ────────────── taps: top quarter = page back, bottom quarter = page on, middle = menu ────────────── */
  var touchStart = null;
  function onClick(e) {
    var t = e.target;
    if (t.closest && t.closest('summary, a, button, details > summary *')) return;
    var y = e.clientY, h = global.innerHeight;
    if (state.auto) { holdUntil = 0; call('onTapCenter'); return; }
    if (y < h * 0.22) page(-1);
    else if (y > h * 0.78) page(1);
    else call('onTapCenter');
  }

  /* ────────────── public API ────────────── */
  var openSeq = 0;
  var api = {
    open: function (p) {
      if (typeof p === 'string') p = JSON.parse(p);
      state.params = p;
      if (p.display) api.setDisplay(p.display, true);
      var seq = ++openSeq;
      setState('loading', 'טוען…');
      var run = function () {
        return build(p).then(function (r) {
          if (seq !== openSeq) return;
          state.raw = r.html;
          paint(false);
          scroller().scrollTop = 0;
          doc.title = r.title;
          call('onLoaded', r.title, JSON.stringify(r.nav.map(function (n) {
            return { label: global.SiduriDivineName.apply(n.label, state.display.divineName), anchor: n.anchor };
          })));
          if (p.autoscroll) setAuto(true);
        });
      };
      return run().catch(function (e) {
        if (seq !== openSeq) return;
        if (global.console) console.warn('[siduri] build failed', e);
        setState('error', 'לא ניתן היה להציג את התפילה', String(e && e.message || e));
        call('onError', String(e && e.message || e));
      });
    },
    setDisplay: function (d, silent) {
      if (typeof d === 'string') d = JSON.parse(d);
      var before = JSON.stringify([state.display.divineName, state.display.nikud, state.display.teamim]);
      Object.keys(d || {}).forEach(function (k) { state.display[k] = d[k]; });
      applyCss();
      var after = JSON.stringify([state.display.divineName, state.display.nikud, state.display.teamim]);
      if (!silent && state.raw && before !== after) paint(true);
    },
    page: page,
    scrollBy: function (px) { scroller().scrollTop += px; },
    jump: function (anchor) {
      var el = doc.getElementById(anchor);
      if (!el) return;
      var p = el.parentNode;
      while (p && p !== doc.body) { if (p.tagName === 'DETAILS') p.open = true; p = p.parentNode; }
      el.scrollIntoView({ block: 'start' });
    },
    autoscroll: function (on) { setAuto(on); },
    toggleAutoscroll: function () { setAuto(!state.auto); },
    setSpeed: function (level) { state.display.speed = Math.max(1, Math.min(10, +level || 3)); },
    // for tests
    _build: build, _transform: transform, _state: state,
  };
  global.SiduriReader = api;

  if (doc && doc.addEventListener) {
    doc.addEventListener('click', onClick);
    doc.addEventListener('touchstart', function () { if (state.auto) holdUntil = Infinity; }, { passive: true });
    doc.addEventListener('touchend', function () { if (state.auto) holdUntil = performance.now() + 600; }, { passive: true });
    doc.addEventListener('keydown', function (e) {
      if (e.key === 'PageDown' || e.key === ' ') { page(1); e.preventDefault(); }
      else if (e.key === 'PageUp') { page(-1); e.preventDefault(); }
    });
    doc.addEventListener('DOMContentLoaded', function () {
      applyCss();
      // Opened directly in a browser (tests / preview): read params from the hash.
      if (!Host && global.location && global.location.hash.length > 1) {
        try { api.open(JSON.parse(decodeURIComponent(global.location.hash.slice(1)))); } catch (e) { /* ignore */ }
      }
      call('onReady');
    });
  }
})(window);
