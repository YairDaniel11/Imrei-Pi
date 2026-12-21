/* divine-name.js — how the Tetragrammaton is displayed (יְיָ / יְדֹוָד / ה׳ / as written).
 * Copied from Y-PLONI/siduron_plugin js/app.js (applyDivineName and helpers),
 * with the mode read from SiduriDivineName.mode instead of the plugin's STATE. */
(function (global) {
  'use strict';
  var STATE = { divineName: 'yy' };
  // combining marks spelled out: Android 4.4's WebView has no \p{Mn} regex escapes
  var TETRA_RE = /י[\u0300-\u036F\u0591-\u05BD\u05BF\u05C1\u05C2\u05C4\u05C5\u05C7\uFB1E]*ה[\u0300-\u036F\u0591-\u05BD\u05BF\u05C1\u05C2\u05C4\u05C5\u05C7\uFB1E]*ו[\u0300-\u036F\u0591-\u05BD\u05BF\u05C1\u05C2\u05C4\u05C5\u05C7\uFB1E]*ה[\u0300-\u036F\u0591-\u05BD\u05BF\u05C1\u05C2\u05C4\u05C5\u05C7\uFB1E]*/g;
  var MARK_RE = /[\u0300-\u036F\u0591-\u05BD\u05BF\u05C1\u05C2\u05C4\u05C5\u05C7\uFB1E]/;          // a single combining (nikud/te'amim) mark
  var HEB_LETTER_RE = /[א-ת]/;
  // Otzaria's guard (_hasThreeContiguousHebrewLettersBeforeMatch): a skeleton
  // match is the Name only when it is NOT buried inside a longer word — i.e.
  // fewer than 3 contiguous Hebrew letters precede it (marks skipped). This
  // still lets 1–2 letter prefixes through (לה׳, כה׳, ובה׳) while sparing words
  // like "וַיַּגְבִּיהוּהוּ" where יהוה appears mid-word.
  function hasThreeLettersBefore(text, start) {
    var n = 0;
    for (var i = start - 1; i >= 0; i--) {
      var ch = text.charAt(i);
      if (MARK_RE.test(ch)) { continue; }          // skip nikud/te'amim
      if (HEB_LETTER_RE.test(ch)) { if (++n >= 3) { return true; } continue; }
      break;                                        // space/tag/punctuation → word boundary
    }
    return false;
  }
  // How the Name is displayed. Siddurim rarely print ה׳ — they print two yods
  // (יְיָ) or ידוד, vocalised — so those are offered too, and the vowels/te'amim
  // of the source are carried over letter by letter instead of being dropped:
  //   יְהֹוָה → יְיָ   (yod keeps the שוא, the second yod takes the ו's קמץ)
  //   יְהֹוָה → יְדֹוָד (each ה becomes ד, keeping its own marks)
  var DIVINE_NAMES = [
    ['yy', 'יְיָ'], ['yedovid', 'יְדֹוָד'], ['hashem', 'ה׳'], ['source', 'יהוה'],
  ];
  // Split a Tetragrammaton match into letter+marks groups.
  function letterGroups(m) { return m.match(/[א-ת][\u0300-\u036F\u0591-\u05BD\u05BF\u05C1\u05C2\u05C4\u05C5\u05C7\uFB1E]*/g) || []; }
  function marksOf(group) { return group ? group.slice(1) : ''; }
  function renderDivineName(m, mode) {
    var g = letterGroups(m);
    if (g.length < 4) return 'ה׳';            // defensive: unexpected shape
    if (mode === 'yedovid') return g[0] + 'ד' + marksOf(g[1]) + g[2] + 'ד' + marksOf(g[3]);
    if (mode === 'yy') return g[0] + 'י' + marksOf(g[2]);
    return 'ה׳';
  }
  // Much of the corpus (esp. the Shabbat texts from seforim.db) already writes the
  // Name abbreviated as a plain ה׳ / ה' instead of the full skeleton, which the
  // regex above never sees — so in every non-"source" mode it used to stay ה'.
  // Convert those too, but only when it is clearly the Name: not a number/letter
  // ("פרק ה'", "יום ה'", "אות ה'") and not part of a letter list ("ד' ה' ו'").
  var ABBR_RE = /(^|[^א-ת֑-ׇ])([ובלכמש]{0,2})ה([׳'])(?![א-ת])/g;
  var NOT_NAME_BEFORE = { 'פרק': 1, 'יום': 1, 'אות': 1, 'סימן': 1, 'סעיף': 1, 'שער': 1, 'חלק': 1,
    'פסוק': 1, 'מזמור': 1, 'דף': 1, 'עמוד': 1, 'מספר': 1, 'כרך': 1, 'הלכה': 1, 'אותיות': 1,
    // "ליל ה'" (ליל חמישי) וציטוטי מקרא "תהלים ה'", "שמות כד, ה'".
    'ליל': 1, 'לילות': 1, 'תהלים': 1, 'תהילים': 1, 'בראשית': 1, 'שמות': 1, 'ויקרא': 1, 'במדבר': 1,
    'דברים': 1, 'יהושע': 1, 'שופטים': 1, 'שמואל': 1, 'מלכים': 1, 'ישעיה': 1, 'ישעיהו': 1,
    'ירמיה': 1, 'ירמיהו': 1, 'יחזקאל': 1, 'יואל': 1, 'עמוס': 1, 'עובדיה': 1, 'יונה': 1,
    'מיכה': 1, 'נחום': 1, 'חבקוק': 1, 'צפניה': 1, 'זכריה': 1, 'מלאכי': 1, 'משלי': 1,
    'איוב': 1, 'איכה': 1, 'קהלת': 1, 'אסתר': 1, 'דניאל': 1, 'נחמיה': 1 };
  // "ה' בדים", "ה' פעמים" — a count of things, not the Name.
  var COUNT_NOUN_AFTER = /^\s*(?:בדים|בדי|פעמים|ימים|ימי|שנים|שעות|דקות|ספרים|חומשי|מינים|ברכות|פסוקים|קולות|הקפות|תעניות|עינויים|אצבעות|עולמות|דברים|אותיות|תיבות|גבורות|סעיפים|פרקים|מזמורים|הושענות|ערבות)(?![א-ת])/;
  var HEB_MONTH_AFTER = /^\s*ב(?:ניסן|אייר|איר|סיון|סיוון|תמוז|אב|אלול|תשרי|חשון|חשוון|מרחשון|כסלו|טבת|שבט|אדר)(?![א-ת])/;
  // Is `w` a Hebrew numeral written in letters ("כד", "קיט", "ה")? Non-increasing values.
  function isNumeralWord(w) {
    if (!w || w.length > 4) return false;
    var vals = { 'א': 1, 'ב': 2, 'ג': 3, 'ד': 4, 'ה': 5, 'ו': 6, 'ז': 7, 'ח': 8, 'ט': 9, 'י': 10,
      'כ': 20, 'ל': 30, 'מ': 40, 'נ': 50, 'ס': 60, 'ע': 70, 'פ': 80, 'צ': 90, 'ק': 100, 'ר': 200,
      'ש': 300, 'ת': 400 };
    var prev = 1e9;
    for (var i = 0; i < w.length; i++) {
      var v = vals[w.charAt(i)];
      if (!v || v > prev) return false;
      prev = v;
    }
    return true;
  }
  function isNotNameWord(w) {
    return !!(NOT_NAME_BEFORE[w] || NOT_NAME_BEFORE[w.replace(/^[ובלכמש]/, '')]);
  }
  function abbrIsNumeral(str, offset) {
    var before = str.slice(Math.max(0, offset - 40), offset).replace(/<[^>]*>/g, ' ');
    var after = str.slice(offset + 2, offset + 60).replace(/<[^>]*>/g, ' ').replace(/[֑-ׇ]/g, '');
    if (/[א-ת][׳']\s*$/.test(before)) return true;                  // "ד' ה'" — a letter list
    if (/\($/.test(before) && /^\s*\)/.test(after)) return true;    // "(ה')" — a bare letter in parens
    if (HEB_MONTH_AFTER.test(after)) return true;                   // "ה' באייר" — a date
    if (COUNT_NOUN_AFTER.test(after)) return true;                  // "ה' בדים" — five of something
    // Verse citation "שמות כד, ה'" / "תהלים קיט, ה'": [book/section] [numeral][,:] ה'
    var cm = /([א-ת֑-ׇ]+)\s+([א-ת֑-ׇ]{1,4})\s*[,:]\s*$/.exec(before);
    if (cm) {
      var book = cm[1].replace(/[֑-ׇ]/g, ''), num = cm[2].replace(/[֑-ׇ]/g, '');
      if (isNotNameWord(book) && isNumeralWord(num)) return true;
    }
    if (/\d\s*[,:]\s*$/.test(before)) return true;                  // "24, ה'"
    var m = /([א-ת֑-ׇ]+)\s*$/.exec(before);
    if (!m) return false;
    return isNotNameWord(m[1].replace(/[֑-ׇ]/g, ''));
  }
  function renderAbbrName(mode, pointed) {
    if (mode === 'yy') return pointed ? 'יְיָ' : 'יי';
    if (mode === 'yedovid') return pointed ? 'יְדֹוָד' : 'ידוד';
    return 'ה׳';
  }
  function applyDivineName(html) {
    var mode = STATE.divineName;
    if (mode === 'source' || !html) return html;
    html = html.replace(TETRA_RE, function (m, offset, str) {
      return hasThreeLettersBefore(str, offset) ? m : renderDivineName(m, mode);
    });
    return html.replace(ABBR_RE, function (m, pre, prefix, _ap, offset, str) {
      var at = offset + pre.length;
      if (abbrIsNumeral(str, at + prefix.length)) return m;
      // Vocalised surroundings → give the pointed form; unvocalised → plain letters.
      var ctx = str.slice(Math.max(0, offset - 14), offset + m.length + 14).replace(/<[^>]*>/g, '');
      return pre + prefix + renderAbbrName(mode, MARK_RE.test(ctx));
    });
  }
  // Plain-text variant for UI strings built outside the prayer HTML (nav list,
  // titles, extras menu).
  global.SiduriDivineName = {
    apply: function (html, mode) { STATE.divineName = mode || 'yy'; return applyDivineName(html); },
  };
})(window);
