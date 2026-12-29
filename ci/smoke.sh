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
adb shell "setprop persist.sys.locale de-CH; setprop ctl.restart zygote"; sleep 25; adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done; sleep 10
adb shell settings put global time_zone_auto 0; adb shell cmd alarm set-timezone Europe/Zurich
adb shell settings put system time_12_24 24
note "country $(adb shell getprop gsm.operator.iso-country)"; adb shell pm list packages | grep -iE "wellbeing|deskclock|weather|quicksearch" >> out/notes.txt
adb install -r apks/debug.apk; adb logcat -c
adb shell cmd role add-role-holder --user 0 android.app.role.HOME $P
U=$(adb shell pm create-user --profileOf 0 --managed Arbeit | grep -oE '[0-9]+$' | tr -d '\r')
adb shell am start-user "$U"; sleep 8
for a in com.android.chrome com.google.android.gm com.google.android.calendar; do adb shell pm install-existing --user "$U" $a >/dev/null 2>&1; done
grant() { for p in ACCESS_COARSE_LOCATION READ_CALENDAR READ_CONTACTS; do adb shell pm grant $1 android.permission.$p; done; adb shell appops set $1 android:get_usage_stats allow; }
grant $P
adb emu geo fix 7.45 46.95; adb shell cmd location set-location-enabled true
CAL='content://com.android.calendar/calendars?caller_is_syncadapter=true\&account_name=test\&account_type=LOCAL'
adb shell "content insert --uri $CAL --bind account_name:s:test --bind account_type:s:LOCAL --bind name:s:test --bind calendar_displayName:s:test --bind calendar_access_level:i:700 --bind visible:i:1 --bind sync_events:i:1 --bind ownerAccount:s:test"
C=$(adb shell content query --uri content://com.android.calendar/calendars --projection _id | grep -oE '[0-9]+$' | tail -1 | tr -d '\r')
event() { local b=$(( ($(date +%s)+$2*60)*1000 )); adb shell content insert --uri content://com.android.calendar/events --bind calendar_id:i:$C --bind title:s:$1 --bind dtstart:l:$b --bind dtend:l:$((b+3600000)) --bind eventTimezone:s:Europe/Zurich; }
event Abendessen 300
home; sleep 3
# writes settings directly: setprefs package type:key:value...
setprefs() { local K=$1 F=/data/data/$1/shared_prefs/app.olauncher.xml; shift; adb shell am force-stop $K; adb pull $F /tmp/p.xml >/dev/null; python3 - "$@" <<'PY'
import re,sys
s=open('/tmp/p.xml').read()
for a in sys.argv[1:]:
    t,k,v=a.split(':',2)
    s=re.sub(r'\s*<string name="%s">.*?</string>|\s*<(int|long|float|boolean) name="%s".*?/>'%(k,k),'',s)
    x='<string name="%s">%s</string>'%(k,v) if t=='string' else '<%s name="%s" value="%s" />'%(t,k,v)
    s=s.replace('</map>','    '+x+'\n</map>')
open('/tmp/p.xml','w').write(s)
PY
O=$(adb shell stat -c %U:%G $(dirname $F) | tr -d '\r'); adb push /tmp/p.xml $F >/dev/null; adb shell "chown $O $F; chmod 660 $F; restorecon $F"; home; sleep 4; }
A=(); i=0; for a in "Kontakte com.google.android.contacts" "Chrome com.android.chrome" "Telefon com.google.android.dialer" "Maps com.google.android.apps.maps" "Gmail com.google.android.gm" "Kalender com.google.android.calendar" "Fotos com.google.android.apps.photos" "Uhr com.google.android.deskclock"; do i=$((i+1)); set -- $a; c=$(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $2 | tail -1 | tr -d '\r'); c=${c#*/}; [ "${c:0:1}" = . ] && c="$2$c"; A+=("string:APP_NAME_$i:$1" "string:APP_PACKAGE_$i:$2" "string:APP_USER_$i:UserHandle{0}" "string:APP_ACTIVITY_CLASS_NAME_$i:$c"); done
A+=("string:APP_NAME_25:Gmail" "string:APP_PACKAGE_25:com.google.android.gm" "string:APP_USER_25:UserHandle{$U}")
A+=(int:HOME_APPS_NUM:8 boolean:FIRST_SETTINGS_OPEN:false boolean:AUTO_SHOW_KEYBOARD:false boolean:SHOW_STATUS_BAR:true boolean:SHOW_NEXT_EVENT:true boolean:WEATHER_AT_LOCATION:true "string:SECOND_CLOCK_PLACE:Bern" string:SECOND_CLOCK_ZONE:Europe/Zurich string:SECOND_CLOCK_COUNTRY:CH string:SECOND_CLOCK_LATITUDE:46.95 string:SECOND_CLOCK_LONGITUDE:7.45 "string:SECOND_CLOCK_PLACE_2:Rio de Janeiro" string:SECOND_CLOCK_ZONE_2:America/Sao_Paulo string:SECOND_CLOCK_COUNTRY_2:BR string:SECOND_CLOCK_LATITUDE_2:-22.91 string:SECOND_CLOCK_LONGITUDE_2:-43.17)
setprefs $P "${A[@]}"
grep -E "ACTIVITY_CLASS|SHOW_NEXT" /tmp/p.xml >> out/notes.txt
shot anderswo-schweiz 8
# first change to the work list right after a start, once by touch and once with a swipe
adb shell am force-stop $P; home; up 1; tap profileWork; shot erster-wechsel-tippen 1
home; adb shell am force-stop $P; home; up 1; adb shell input swipe 850 1400 200 1400 200; shot erster-wechsel-wischen 1
adb shell input swipe 200 1400 850 1400 200; shot zurueck-privat 1
home
# a nearer event has to show up after a return
event Zahnarzt 60; sleep 2; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 2; home; shot naeherer-termin 2; note "event $(text_of nextEvent)"
adb shell content delete --uri content://com.android.calendar/events --where "title=\'Zahnarzt\'"; sleep 2; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 2; home; sleep 1; note "event after delete $(text_of nextEvent)"
tap placeClock; shot weltuhr 4; note "world clock: $(top_app)"; home
tap placeWeather; shot wetter-anderer-ort 6; note "place weather: $(top_app)"; home
tap 'id/weather$|id/weather"' 1; note "weather: $(top_app)"; home
# hidden home apps
setprefs $P boolean:HIDE_HOME_APPS:true; up; shot liste-ohne-startapps 1; adb shell input tap 400 250; adb shell input text foto; sleep 3; shot suche-versteckte 1; note "search foto: $(top_app)"; home
setprefs $P boolean:HIDE_HOME_APPS:false
up; tap openSettings; shot einstellungen 2; adb shell input swipe 540 1900 540 500 300; sleep 1; tap 'id/advanced'; adb shell input swipe 540 1900 540 300 300; shot einstellungen-erweitert 2; home
# screen time in milliseconds
F=/data/data/$P/shared_prefs/app.olauncher.xml
total() { local v; v=$(adb shell grep -oE "'SCREEN_TIME_TOTAL\" value=\"[0-9]+'" $F | grep -oE '[0-9]+$'); echo "${v:-0}"; }
step() { local a b; a=$T; home; sleep 3; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 1; home; sleep 3; T=$(total); note "screen time $1: +$(( (T-a)/1000 )) s, shown $(text_of tvScreenTime)"; }
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 65; home; sleep 3; T=$(total); note "screen time start $((T/1000)) s"
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 90; step "90 s private app"
adb shell am start --user "$U" -n com.android.chrome/com.google.android.apps.chrome.Main >/dev/null; sleep 4; note "work app: $(top_app)"; sleep 86; step "90 s work app"
sleep 80; step "80 s launcher"
adb shell input keyevent KEYCODE_SLEEP; sleep 80; adb shell input keyevent KEYCODE_WAKEUP; sleep 1; adb shell wm dismiss-keyguard; sleep 1; step "80 s screen off"
adb shell am start --user "$U" -n com.android.chrome/com.google.android.apps.chrome.Main >/dev/null; sleep 30; adb shell input keyevent KEYCODE_SLEEP; sleep 40; adb shell input keyevent KEYCODE_WAKEUP; sleep 1; adb shell wm dismiss-keyguard; sleep 30; step "work app 30 s, off 40 s, on 30 s"
shot bildschirmzeit 1
adb shell dumpsys usagestats | sed -n '/user=0/,/user=1/p' | grep -E 'type="?(ACTIVITY_RESUMED|ACTIVITY_PAUSED|SCREEN|KEYGUARD|DEVICE)' | tail -60 > out/events.txt
# pause and resume work
up; tap profileWork; tap profilePause; sleep 5; home; shot arbeit-pausiert 1; up; tap profileWork; tap profilePause; sleep 6; home; shot arbeit-wieder-an 2
# at one of the places: without a network the time zone decides
adb shell cmd connectivity airplane-mode enable; adb shell svc wifi enable; sleep 12; home; adb shell am force-stop $P; home; shot in-der-schweiz 10; note "country in flight mode '$(adb shell getprop gsm.operator.iso-country)'"
adb shell cmd alarm set-timezone America/Sao_Paulo; adb emu geo fix -43.17 -22.91; setprefs $P long:LOCATION_UPDATED:0 long:WEATHER_LAST_UPDATED:0; shot in-brasilien 10
adb shell cmd alarm set-timezone Europe/Zurich; adb emu geo fix 7.45 46.95; adb shell cmd connectivity airplane-mode disable; sleep 5
adb logcat -d > /tmp/l.txt; grep -A25 "FATAL EXCEPTION" /tmp/l.txt > out/crashes.txt; grep " W System.err" /tmp/l.txt | grep -v "	at " | tail -40 > out/errors.txt
# compare with the older version: work on returning to the home screen
adb shell cmd role remove-role-holder --user 0 android.app.role.HOME $P; adb uninstall $P >/dev/null
cpu() { adb shell "cat /proc/$1/stat" | awk '{print ($14+$15)*10}'; }
bench() { adb uninstall $R >/dev/null 2>&1; adb install apks/$1.apk >/dev/null; adb shell cmd package compile -m speed-profile -f $R >/dev/null; adb shell cmd role add-role-holder --user 0 android.app.role.HOME $R; grant $R; home; sleep 4; setprefs $R "${A[@]}"; sleep 6
  local i; for i in 1 2 3; do adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 1; home; done; [ "$2" = 1 ] && shot "bench-$1" 1
  local p; p=$(adb shell pidof $R | tr -d '\r'); adb shell dumpsys gfxinfo $R reset >/dev/null; local a; a=$(cpu $p)
  for i in $(seq 25); do adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 0.8; adb shell input keyevent KEYCODE_HOME; sleep 1; done
  local b; b=$(cpu $p); local f; f=$(adb shell dumpsys gfxinfo $R | grep -m1 "Total frames" | grep -oE '[0-9]+')
  local c; c=$(cpu $p); for i in $(seq 25); do adb shell input swipe 540 2100 540 1200 100; sleep 0.8; adb shell input keyevent KEYCODE_HOME; sleep 0.8; done; local d; d=$(cpu $p)
  note "$1: 25x return $((b-a)) ms cpu, $f frames; 25x list $((d-c)) ms cpu; memory $(adb shell dumpsys meminfo $R | grep -m1 'TOTAL PSS' | awk '{print $3}') kB"; }
adb logcat -c
bench old 1; bench new 1; bench old; bench new; bench old; bench new
adb logcat -d | grep -A25 "FATAL EXCEPTION" > out/crashes-release.txt
exit 0
