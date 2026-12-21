// Makes the prayer engine run in old WebViews (Android 4.4 = Chrome 30–33):
//  1. every .js under <engine dir> that is not plain ES5 is compiled to ES5 with Babel
//     (classes, arrows, const/let, spread, \p{…} regex escapes …);
//  2. writes vendor/polyfills.js: core-js (Promise, Map, WeakMap, Symbol, Object.assign …)
//     plus a minimal Intl shim; reader.html loads it only when the WebView lacks these;
//  3. checks that every script the page loads (engine + the app's own reader files) is ES5.
// Usage: node tools/legacy/es5.js <engine siddur dir> <app assets siddur dir>
'use strict';
const fs = require('fs'), path = require('path');
const babel = require('@babel/core');
const acorn = require('acorn');

const [engineDir, assetsDir] = process.argv.slice(2);
if (!engineDir || !assetsDir) { console.error('usage: es5.js <engine dir> <assets dir>'); process.exit(2); }

function walk(dir, out = []) {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) walk(p, out); else if (e.name.endsWith('.js')) out.push(p);
  }
  return out;
}
function isEs5(src) {
  try { acorn.parse(src, { ecmaVersion: 5, sourceType: 'script' }); return true; } catch (e) { return e; }
}

// Babel can turn a block-scoped `let e` that shadows an outer `e` (minified bundles are full of them)
// into a plain `var e` without renaming it, which overwrites the outer one (hebcal broke that way).
// So first give every shadowing let/const/class a unique name, in a pass of its own.
function unshadow() {
  return {
    visitor: {
      'VariableDeclaration|ClassDeclaration'(path) {
        if (path.isVariableDeclaration() && path.node.kind === 'var') return;
        for (const name of Object.keys(path.getBindingIdentifiers())) {
          const binding = path.scope.getBinding(name);
          if (!binding) continue;
          for (let s = binding.scope.parent; s; s = s.parent) {
            if (s.hasOwnBinding(name) || s.hasGlobal && s.hasGlobal(name)) {
              binding.scope.rename(name, binding.scope.generateUid(name));
              break;
            }
          }
        }
      },
    },
  };
}

let compiled = 0;
for (const f of walk(engineDir)) {
  if (path.basename(f) === 'polyfills.js') continue;
  const src = fs.readFileSync(f, 'utf8');
  if (isEs5(src) === true) continue;
  const renamed = babel.transformSync(src, {
    filename: f, babelrc: false, configFile: false, sourceType: 'script', compact: false, comments: false,
    plugins: [unshadow],
  }).code;
  const out = babel.transformSync(renamed, {
    filename: f,
    babelrc: false, configFile: false,
    sourceType: 'script',
    compact: src.length > 100000,
    comments: false,
    presets: [[require.resolve('@babel/preset-env'), { targets: { chrome: '30' }, modules: false, bugfixes: true }]],
  }).code;
  fs.writeFileSync(f, out);
  compiled++;
}

// Intl: Chrome 30 on Android may not have it; hebcal reads Intl.DateTimeFormat when it loads.
const intlShim = `
;(function (g) {
  if (g.Intl && g.Intl.DateTimeFormat) return;
  function pad(n) { return (n < 10 ? '0' : '') + n; }
  function DTF(locale, opts) { this.opts = opts || {}; }
  DTF.prototype.resolvedOptions = function () { return { locale: 'en-US', timeZone: this.opts.timeZone || 'UTC', calendar: 'gregory', numberingSystem: 'latn' }; };
  DTF.prototype.formatToParts = function (d) {
    d = d instanceof Date ? d : new Date(d);
    var p = [];
    function add(t, v) { if (p.length) p.push({ type: 'literal', value: t === 'hour' ? ', ' : (t === 'minute' || t === 'second' ? ':' : '/') }); p.push({ type: t, value: v }); }
    add('month', pad(d.getMonth() + 1)); add('day', pad(d.getDate())); add('year', String(d.getFullYear()));
    add('hour', pad(d.getHours())); add('minute', pad(d.getMinutes())); add('second', pad(d.getSeconds()));
    return p;
  };
  DTF.prototype.format = function (d) { return this.formatToParts(d).map(function (x) { return x.value; }).join(''); };
  DTF.supportedLocalesOf = function () { return ['en-US']; };
  g.Intl = g.Intl || {};
  g.Intl.DateTimeFormat = DTF;
})(typeof window !== 'undefined' ? window : this);
`;
// String.prototype.normalize is missing in Chrome 30 and core-js has none. hebcal only calls it on
// text that is already composed (Hebrew with nikud, Latin), so returning the string as it is is enough.
const normalizeShim = `
;if (!String.prototype.normalize) {
  Object.defineProperty(String.prototype, 'normalize', { configurable: true, writable: true,
    value: function normalize() { if (this == null) throw new TypeError('normalize'); return String(this); } });
}
`;
const corejs = fs.readFileSync(require.resolve('core-js-bundle/minified.js'), 'utf8').replace(/\/\/# sourceMappingURL=.*$/m, '');
fs.mkdirSync(path.join(engineDir, 'vendor'), { recursive: true });
fs.writeFileSync(path.join(engineDir, 'vendor', 'polyfills.js'), corejs + '\n' + intlShim + normalizeShim);

// everything the reader page runs must be ES5
const bad = [];
for (const f of walk(engineDir).concat(walk(assetsDir))) {
  if (path.basename(f) === 'polyfills.js') continue;
  const r = isEs5(fs.readFileSync(f, 'utf8'));
  if (r !== true) bad.push(path.relative(process.cwd(), f) + ': ' + r.message);
}
if (bad.length) { console.error('not ES5 (would fail on Android 4.4):\n  ' + bad.join('\n  ')); process.exit(1); }
console.log(`legacy js: ${compiled} files compiled to ES5, polyfills written, all scripts are ES5`);
