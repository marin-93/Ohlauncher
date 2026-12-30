#!/bin/bash
P=io.github.marin93.ohlauncher.debug
R=io.github.marin93.ohlauncher
N=0
note() { echo "$(date +%T) $*" >> out/notes.txt; }
shot() { N=$((N+1)); sleep "${2:-2}"; adb exec-out screencap -p > "out/$(printf %02d $N)-$1.png"; }
find_xy() { local i c; for i in 1 2 3; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; c=$(adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -E "(text|resource-id)=\"[^\"]*$1[^\"]*\"" | sed -n "${2:-1}p" | grep -oE 'bounds="[^"]+"' | grep -oE '[0-9]+' | tr '\n' ' '); [ -n "$c" ] && break; sleep 1; done; [ -z "$c" ] && { note "not found: $1"; return 1; }; set -- $c; X=$((($1+$3)/2)); Y=$((($2+$4)/2)); }
text_of() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | tr '>' '\n' | grep "id/$1\"" | head -1 | grep -oE ' text="[^"]*"' | head -1; }
top_app() { adb shell dumpsys activity activities | grep -m1 -E "topResumedActivity|ResumedActivity" | tr -d '\r' | sed 's/^ *//'; }
tap() { find_xy "$1" "$2" && adb shell input tap $X $Y; sleep 1.5; }
up() { adb shell input swipe 540 2100 540 1200 150; sleep "${1:-2}"; }
home() { adb shell input keyevent KEYCODE_HOME; sleep 1.5; }
adb root; sleep 3; adb wait-for-device
adb shell settings put system screen_off_timeout 1800000
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done; sleep 10
adb shell settings put global time_zone_auto 0; adb shell cmd alarm set-timezone Europe/Zurich
adb shell settings put system time_12_24 24
note "country $(adb shell getprop gsm.operator.iso-country)"; adb shell pm list packages | grep -iE "wellbeing|deskclock|weather|quicksearch" >> out/notes.txt

adb install apks/old.apk; adb logcat -c
adb shell cmd role add-role-holder --user 0 android.app.role.HOME $P
U=$(adb shell pm create-user --profileOf 0 --managed Arbeit | grep -oE '[0-9]+$' | tr -d '\r'); adb shell am start-user "$U"; sleep 8
adb shell pm install-existing --user "$U" com.android.chrome >/dev/null
adb shell appops set $P android:get_usage_stats allow
app() { adb shell am start -a android.settings.SETTINGS >/dev/null; }
shown() { app; sleep 1; home; sleep 3; note "$1 -> $(text_of tvScreenTime)"; }
wake() { adb shell input keyevent KEYCODE_WAKEUP; sleep 1; adb shell wm dismiss-keyguard; sleep 2; home; sleep 62; }
home; sleep 65; shown "1.7 start"
app; sleep 125; home; sleep 2; shown "1.7 after 2 min private app"
adb shell input keyevent KEYCODE_SLEEP; sleep 20; adb shell cmd uimode night yes; sleep 160; wake; shown "1.7 after 3 min screen off with a change to dark mode"
adb shell input keyevent KEYCODE_SLEEP; sleep 20; adb shell am kill $P; adb shell am force-stop $P; sleep 160; wake; shown "1.7 after 3 min screen off with a restart of the launcher"
adb shell input keyevent KEYCODE_SLEEP; sleep 5; adb shell cmd dream start-dreaming; adb shell am start -n com.android.systemui/.Somnambulator; sleep 170; wake; shown "1.7 after 3 min screensaver"
adb shell am start --user "$U" -n com.android.chrome/com.google.android.apps.chrome.Main >/dev/null; sleep 125; home; sleep 2; shown "1.7 after 2 min work app"
adb install -r apks/new.apk; home; sleep 6; shown "1.8 with the same log"; shot neu 1
app; sleep 125; home; sleep 2; shown "1.8 after 2 min private app"
adb shell input keyevent KEYCODE_SLEEP; sleep 20; adb shell cmd uimode night no; sleep 160; wake; shown "1.8 after 3 min screen off with a change to light mode"
adb shell am start -n com.google.android.apps.wellbeing/.settings.TopLevelSettingsActivity >/dev/null; shot digital-wellbeing 12; home
adb shell dumpsys usagestats | sed -n '/user=0/,/user=1/p' | grep -E 'type="?(ACTIVITY_RESUMED|ACTIVITY_PAUSED|ACTIVITY_STOPPED|SCREEN|KEYGUARD|DEVICE)' | sed -E 's/ *time="([^"]+)" type=([A-Z_]+) package=([^ ]+)( class=([^ ]+))?.*/\1 \2 \3 \5/' | uniq | tail -200 > out/events.txt
adb logcat -d | grep -A25 "FATAL EXCEPTION" > out/crashes.txt
exit 0
