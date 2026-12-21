#!/usr/bin/env bash
# Runs the release APK on an Android 4.4 emulator: opens the app, a prayer, and the
# assistant's request, and prints the crashes and the log. Used by CI only.
set -u
APK="${1:-app/build/outputs/apk/release/app-release.apk}"
OUT=device-out; mkdir -p "$OUT"
A="adb"
$A wait-for-device
$A shell getprop ro.build.version.release
$A logcat -c
$A install -r "$APK" || exit 1
shot() { $A shell screencap -p /sdcard/s.png && $A pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; }
alive() { $A shell ps | grep -c com.siduri.app; }
mem() { $A shell dumpsys meminfo com.siduri.app | grep -E "TOTAL|Dalvik Heap|Native Heap" | head -4; }
echo "== launch"; T0=$(date +%s)
$A shell am start -W -n com.siduri.app/.MainActivity
sleep 15; echo "alive: $(alive)"; mem; shot 1-home
echo "== keys"; for k in 20 20 20 19 19; do $A shell input keyevent $k; sleep 1; done; shot 2-keys
echo "== open maariv from the assistant"
$A shell am start -W -a il.ozerishi.action.OPEN_ITEM --es id "prayer=maariv" --es text "תפילת ערבית" -n com.siduri.app/.MainActivity
for i in 1 2 3 4 5 6; do sleep 10; echo "t=$((i*10))s alive: $(alive)"; done; mem; shot 3-maariv
$A shell input keyevent 20; $A shell input keyevent 20; sleep 2; shot 4-scroll
echo "== aleinu"
$A shell am start -W -a il.ozerishi.action.OPEN_ITEM --es id "section=עלינו לשבח" -n com.siduri.app/.MainActivity
sleep 45; echo "alive: $(alive)"; mem; shot 5-aleinu
echo "== back"; for k in 4 4; do $A shell input keyevent $k; sleep 3; done; shot 6-back
echo "== settings and zmanim via menu"; $A shell am start -n com.siduri.app/.MainActivity; sleep 5
$A shell input keyevent 82; sleep 3; shot 7-menu
echo "== crashes"
$A logcat -d -v time | grep -E -A40 "FATAL EXCEPTION|AndroidRuntime|ANR in|Fatal signal|lowmemorykiller|am_proc_died|Out of memory|OutOfMemory" | head -400
echo "== app log"
$A logcat -d -v time | grep -iE "siduri|chromium|Console|WebView|ImreiPi" | tail -300
echo "== elapsed $(( $(date +%s) - T0 ))s"
$A logcat -d -v time > "$OUT/logcat.txt"
exit 0
