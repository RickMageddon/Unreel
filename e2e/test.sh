#!/usr/bin/env bash
# Runs Unreel against the stand-in apps on a rooted emulator (1080x2340, Android 14).
# Usage: e2e/test.sh <Unreel.apk> <folder with stand-in apks> <folder for screenshots>
set -u
unreel=$1 standins=$2 out=$3
mkdir -p "$out"
failures=0
service=com.unreel.app/com.unreel.app.ReelsBlockerService
prefs=/data/data/com.unreel.app/shared_prefs/unreel.xml

sh() { adb shell "$@" </dev/null; }
shot() { adb exec-out screencap -p >"$out/$1.png"; }
top() { sh dumpsys activity activities | grep -m1 topResumedActivity; }
screen() { sh logcat -d -s StandIn:I | grep -o 'screen=[a-z]*' | tail -1; }
check() { # name, expected substring, actual
  if [[ "$3" == *"$2"* ]]; then echo "ok    $1"; else echo "FAIL  $1: expected '$2', got '$3'"; failures=$((failures + 1)); shot "FAIL-${1// /-}"; fi
}
# Replaces Unreel's settings and restarts its service. Arguments are <boolean>, <int>... tags.
settings() {
  sh am force-stop com.unreel.app
  local owner; owner=$(sh stat -c %U /data/data/com.unreel.app | tr -d '\r')
  printf '<map>\n<boolean name="setup_done" value="true" />\n%s\n</map>\n' "$(printf '%s\n' "$@")" >/tmp/unreel.xml
  sh mkdir -p "$(dirname $prefs)"
  adb push /tmp/unreel.xml $prefs >/dev/null
  sh "chown -R $owner:$owner $(dirname $prefs); restorecon -R $(dirname $prefs)"
  sh settings put secure enabled_accessibility_services none
  sleep 1
  sh settings put secure enabled_accessibility_services $service
  sh settings put secure accessibility_enabled 1
  sleep 4
}
open_app() { sh input keyevent HOME; sleep 1; sh am force-stop "$1"; sh am start -W -n "$1/com.unreel.standin.MainActivity" >/dev/null; sleep "${2:-4}"; }
flag() { echo "<boolean name=\"$1\" value=\"$2\" />"; }
int() { echo "<int name=\"$1\" value=\"$2\" />"; }
long() { echo "<long name=\"$1\" value=\"$2\" />"; }

adb root >/dev/null; adb wait-for-device; sleep 2
sh cmd uimode night yes >/dev/null
sh settings put system screen_off_timeout 1800000
sh svc power stayon true
adb install -r "$unreel" >/dev/null
find "$standins" -name '*.apk' -exec adb install -r {} \; >/dev/null
IG=com.instagram.android TT=com.zhiliaoapp.musically OTHER=com.example.other

echo "== Setup"
sh am start -W -n com.unreel.app/.MainActivity >/dev/null; sleep 3
check "first start opens setup" SetupActivity "$(top)"; shot setup-1
for step in 1 2 3; do
  sh am force-stop com.unreel.app; sh am start -W -n com.unreel.app/.SetupActivity --ei step $step >/dev/null; sleep 2; shot setup-$((step + 1))
done

echo "== Reels"
settings
open_app $IG; shot reels-covered
sh input tap 540 2120; sleep 2
check "covered Reels button does nothing" screen=feed "$(screen)"
sh input tap 540 1300; sleep 3
check "Reel from the feed closes" screen=feed "$(screen)"
check "the Reel had opened" screen=viewer "$(sh logcat -d -s StandIn:I)"
sh input tap 540 400; sleep 2
check "chat opens" screen=chat "$(screen)"
sh input tap 540 1300; sleep 4
check "Reel sent in a chat stays open" screen=viewer "$(screen)"
sh input swipe 540 1500 540 400 200; sleep 4
check "swiping on closes it" screen=chat "$(screen)"
settings "$(flag allow_sent false)"
open_app $IG; sh input tap 540 400; sleep 2; sh input tap 540 1300; sleep 3
check "Reel from a chat closes when not allowed" screen=chat "$(screen)"
settings "$(flag hide_tab false)" "$(flag block_viewer false)"
open_app $IG; sh input tap 540 2120; sleep 3
check "Reels work when switched off" screen=viewer "$(screen)"

echo "== Locked apps"
settings
open_app $TT; check "TikTok is blocked" BlockActivity "$(top)"; shot locked-app
sh input keyevent BACK; sleep 2; check "back goes to the home screen" auncher "$(top)"
settings "$(flag whole_instagram true)"
open_app $IG; check "Instagram blocked as a whole" BlockActivity "$(top)"; shot locked-instagram
now=$(date +%s)
settings "$(flag whole_instagram true)" "$(long post_instagram $(((now + 25) * 1000)))"
open_app $IG 3; check "Post Mode unlocks" $IG "$(top)"
sh input tap 540 2120; sleep 2; check "Post Mode shows Reels" screen=viewer "$(screen)"
sleep 25; check "Post Mode locks again by itself" BlockActivity "$(top)"
today=$(sh date +%F | tr -d '\r')
settings "$(int allowance_instagram 1)" "$(long "usage|$today|instagram" 45000)"
open_app $IG 2; check "time left" $IG "$(top)"
sleep 25; check "locks when the time is up" BlockActivity "$(top)"; shot locked-limit

echo "== Sleep Mode"
minute=$((10#$(sh date +%H | tr -d '\r') * 60 + 10#$(sh date +%M | tr -d '\r')))
at() { echo $(((minute + $1 + 1440) % 1440)); }
night=("$(flag sleep_on true)" "$(int sleep_bedtime "$(at -60)")" "$(int sleep_wake "$(at 60)")")
settings "${night[@]}"
open_app $OTHER; check "other apps lock overnight" BlockActivity "$(top)"; shot locked-sleep
sh input keyevent HOME; sleep 2; check "home screen stays usable" auncher "$(top)"
sh am start -W -a android.intent.action.DIAL >/dev/null; sleep 4; check "phone stays usable" dialer "$(top)"
sh am start -W -a android.settings.SETTINGS >/dev/null; sleep 4; check "settings stay usable" settings "$(top)"
settings "${night[@]}" "<set name=\"sleep_essentials\"><string>$OTHER</string></set>"
open_app $OTHER; check "essential apps stay usable" $OTHER "$(top)"
winding=("$(flag sleep_on true)" "$(int sleep_bedtime "$(at 30)")" "$(int sleep_wake "$(at 300)")" "$(int sleep_wind_down 60)")
settings "${winding[@]}"
open_app $OTHER; check "wind-down leaves other apps" $OTHER "$(top)"
open_app $IG; check "wind-down locks social apps" BlockActivity "$(top)"

echo "== Unreel's own versions"
settings
for app in youtube instagram; do
  sh am start -W -n com.unreel.app/.BrowserActivity -d unreel:$app >/dev/null; sleep 25
  check "$app opens in Unreel" BrowserActivity "$(top)"; shot web-$app
  check "and is really $app" "opening $app" "$(sh logcat -d -s Unreel:I | tail -1)"
done
sh am force-stop com.unreel.app
settings "$(int allowance_youtube 1)" "$(long "usage|$today|youtube" 60000)"
sh am start -W -n com.unreel.app/.BrowserActivity -d unreel:youtube >/dev/null; sleep 4
check "own version respects the allowance" BlockActivity "$(top)"

echo "== Screens"
settings "$(int allowance_instagram 30)" "$(long "usage|$today|instagram" 754000)" "$(long "usage|$today|youtube" 4000000)"
sh am start -W -n com.unreel.app/.MainActivity >/dev/null; sleep 3; shot home
sh input tap 540 2160; sleep 2; shot sleep
sh input tap 900 2160; sleep 2; shot settings
sh am start -W -n com.unreel.app/.AppActivity --es app instagram >/dev/null; sleep 2; shot app
sh cmd locale set-app-locales com.unreel.app --locales nl-NL; sh cmd uimode night no >/dev/null; sleep 2
sh am force-stop com.unreel.app
sh am start -W -n com.unreel.app/.MainActivity >/dev/null; sleep 3; shot home-nl-light
sh am start -W -n com.unreel.app/.AppActivity --es app instagram >/dev/null; sleep 2; shot app-nl-light

crashes=$(sh logcat -d -b crash | grep -A12 'Process: com.unreel.app')
check "no crashes" none "${crashes:-none}"
echo "failures: $failures"
exit $((failures > 0))
