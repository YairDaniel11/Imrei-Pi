#!/usr/bin/env bash
# Runs the release APK on an Android 4.4 emulator: opens the app, a prayer, and the
# assistant's request, and prints the crashes and the log. Used by CI only.
set -u
APK="${1:-app/build/outputs/apk/release/app-release.apk}"
OUT=device-out; mkdir -p "$OUT"
A="timeout 120 adb"
$A wait-for-device
$A shell getprop ro.build.version.release
$A logcat -c
$A install -r "$APK" || exit 1
shot() { $A shell screencap -p /data/local/tmp/s.png && $A pull /data/local/tmp/s.png "$OUT/$1.png" >/dev/null 2>&1; }
alive() { $A shell ps | grep -c com.siduri.app; }
pid() { $A shell ps | grep com.siduri.app | head -1 | awk '{print $2}'; }
# the main thread's stack (and the others): shows where the app is stuck
stacks() { local p; p=$(pid); [ -n "$p" ] || { echo "no process"; return; }
  $A shell rm -f /data/anr/traces.txt; $A shell kill -3 "$p"; sleep 3
  $A shell cat /data/anr/traces.txt | tr -d '\r' | awk '/^"main"/,/^$/' | head -60
  $A shell cat /data/anr/traces.txt | tr -d '\r' | grep -A25 '^"' | grep -v '^"main"' | head -120; }
mem() { $A shell dumpsys meminfo com.siduri.app | grep -E "TOTAL|Dalvik Heap|Native Heap" | head -4; }
# what is on screen: the focused control and the first texts (uiautomator exists on 4.4)
screen() { $A shell uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1
  $A shell cat /data/local/tmp/u.xml | tr '>' '\n' | grep -o 'text="[^"]*"[^/]*focused="true"\|focused="true"' | head -3 | sed 's/^/  focus: /'
  $A shell cat /data/local/tmp/u.xml | tr '>' '\n' | grep -o 'text="[^"]\+"' | head -8 | tr '\n' ' '; echo; }
echo "== launch"; T0=$(date +%s)
$A shell am start -n com.siduri.app/.MainActivity
sleep 20; echo "alive: $(alive)"; mem; shot 1-home; screen
echo "== stacks after launch"; stacks
$A logcat -d -v time | grep -E "Displayed com.siduri|CONSOLE|E/AndroidRuntime|FATAL" | tail -40
echo "== keys"; for k in 20 20 20 19 19; do $A shell input keyevent $k; sleep 1; done; shot 2-keys; screen
echo "== open maariv from the assistant"
$A shell am start -a il.ozerishi.action.OPEN_ITEM --es id prayer=maariv --es source test -n com.siduri.app/.MainActivity
for i in 1 2 3 4 5 6; do sleep 10; echo "t=$((i*10))s alive: $(alive)"; done; mem; shot 3-maariv; screen
echo "== stacks after maariv"; stacks
$A shell input keyevent 20; $A shell input keyevent 20; sleep 2; shot 4-scroll
echo "== aleinu"
$A shell am start -a il.ozerishi.action.OPEN_ITEM --es id "'section=עלינו לשבח'" -n com.siduri.app/.MainActivity
sleep 45; echo "alive: $(alive)"; mem; shot 5-aleinu
echo "== back"; for k in 4 4; do $A shell input keyevent $k; sleep 3; done; shot 6-back; screen
echo "== settings and zmanim via menu"; $A shell am start -n com.siduri.app/.MainActivity; sleep 5
$A shell input keyevent 82; sleep 3; shot 7-menu; screen
echo "== crashes"
$A logcat -d -v time | grep -E -A40 "FATAL EXCEPTION|AndroidRuntime|ANR in|Fatal signal|lowmemorykiller|am_proc_died|Out of memory|OutOfMemory" | head -400
echo "== app log"
$A logcat -d -v time | grep -E "CONSOLE|siduri\]|FATAL|E/AndroidRuntime|Choreographer.*siduri" | tail -120
echo "== elapsed $(( $(date +%s) - T0 ))s"
$A logcat -d -v time > "$OUT/logcat.txt"
exit 0
