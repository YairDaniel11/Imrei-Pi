#!/usr/bin/env bash
# Downloads the prayer engine and texts from Y-PLONI/siduron_plugin (pinned
# commit) into app/build/engine/siddur, which Gradle merges into the APK assets.
# The texts are not stored in this repository; see README for licensing notes.
set -euo pipefail
COMMIT="${SIDURON_COMMIT:-d2ddf318dc21d5ebb2b42c411dabcdbc753141ba}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/app/build/engine/siddur"
STAMP="$ROOT/app/build/engine/.commit"
patch_engine() {
  # ואתה קדוש (and the rest of the מוצאי שבת block) was shown in every ערבית.
  # Said on מוצאי שבת, unless a יום טוב falls in the coming week, and also on
  # the night of פורים and of תשעה באב (yomtov_in_week is added by reader.js).
  local f="$OUT/js/services.js"
  local orig="case 'kadosh': case 'em_kadosh': return true;"
  local fixed="case 'kadosh': case 'em_kadosh': return (has('motzaei_shabbat') \&\& !has('yomtov_in_week')) || has('purim') || has('tisha_beav');"
  if grep -qF "$orig" "$f"; then
    sed -i "s/$orig/$fixed/" "$f"
  fi
  grep -qF "has('yomtov_in_week')" "$f" || { echo "engine patch (kadosh) did not apply" >&2; exit 1; }
}
# Android 4.4's WebView (Chrome 30) runs only ES5: compile the engine with Babel and add polyfills.
legacy_js() {
  local L="$ROOT/tools/legacy"
  if [ ! -d "$L/node_modules/@babel/preset-env" ]; then
    (cd "$L" && npm ci --silent --no-audit --no-fund)
  fi
  node "$L/es5.js" "$OUT" "$ROOT/app/src/main/assets/siddur"
  touch "$OUT/.legacy"
}
# Ezra SIL (SIL Open Font License), a font Tefilon users know. Not stored in git; if the
# download fails the build goes on without it (the font list then shows it without a preview).
EZRA_URL="https://software.sil.org/downloads/r/ezra/EzraSIL-2.51.zip"
fetch_fonts() {
  local dir="$ROOT/app/build/engine/siddur/fonts"
  [ -f "$dir/EzraSIL.ttf" ] && return 0
  mkdir -p "$dir"
  local t; t="$(mktemp -d)"
  if curl -fsSL --retry 3 -o "$t/ezra.zip" "$EZRA_URL" && unzip -q -o "$t/ezra.zip" -d "$t/x"; then
    local f; f="$(find "$t/x" -iname 'SILEOT.ttf' | head -1)"
    [ -n "$f" ] && cp "$f" "$dir/EzraSIL.ttf"
    find "$t/x" -iname 'OFL.txt' -exec cp {} "$dir/EzraSIL-OFL.txt" \; -quit
  fi
  rm -rf "$t"
  [ -f "$dir/EzraSIL.ttf" ] && echo "font: Ezra SIL" || echo "warning: Ezra SIL font not downloaded" >&2
  return 0
}
if [ -f "$STAMP" ] && [ "$(cat "$STAMP")" = "$COMMIT" ] && [ -f "$OUT/js/services.js" ]; then
  fetch_fonts
  if [ -f "$OUT/.legacy" ] && [ -f "$OUT/vendor/polyfills.js" ]; then exit 0; fi
  patch_engine
  legacy_js
  exit 0
fi
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
git -c init.defaultBranch=main init -q "$TMP/src"
git -C "$TMP/src" fetch -q --depth 1 https://github.com/Y-PLONI/siduron_plugin "$COMMIT"
git -C "$TMP/src" -c advice.detachedHead=false checkout -q FETCH_HEAD
rm -rf "$OUT"
mkdir -p "$OUT/js" "$OUT/vendor" "$OUT/data"
cp "$TMP/src/vendor/hebcal.js" "$OUT/vendor/"
for f in data-loader calendar assembler render services extras; do
  cp "$TMP/src/js/$f.js" "$OUT/js/"
done
cp "$TMP/src/data/catalog.js" "$OUT/data/"
cp -r "$TMP/src/data/chunks" "$OUT/data/"
patch_engine
legacy_js
fetch_fonts
echo "$COMMIT" > "$STAMP"
echo "engine $COMMIT -> $OUT"
