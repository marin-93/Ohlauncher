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
# writes settings directly: setprefs package type:key:value... The launcher restarts by itself with the old ones, so check and repeat
setprefs() { local K=$1 F=/data/data/$1/shared_prefs/app.olauncher.xml t l; shift; l="${@: -1}"; l=$(echo "$l" | cut -d: -f2)
for t in 1 2 3 4; do adb shell am force-stop $K; adb pull $F /tmp/p.xml >/dev/null; python3 - "$@" <<'PY'
import re,sys
s=open('/tmp/p.xml').read()
for a in sys.argv[1:]:
    t,k,v=a.split(':',2)
    s=re.sub(r'\s*<string name="%s">.*?</string>|\s*<(int|long|float|boolean) name="%s".*?/>'%(k,k),'',s)
    x='<string name="%s">%s</string>'%(k,v) if t=='string' else '<%s name="%s" value="%s" />'%(t,k,v)
    s=s.replace('</map>','    '+x+'\n</map>')
open('/tmp/p.xml','w').write(s)
PY
O=$(adb shell stat -c %U:%G $(dirname $F) | tr -d '\r'); adb push /tmp/p.xml $F >/dev/null; adb shell "chown $O $F; chmod 660 $F; restorecon $F; rm -f $F.bak; am force-stop $K"; home; sleep 4
adb shell "grep -c \"$l\" $F" | grep -q '^[1-9]' && return; note "settings not taken over ($t)"; done; }
A=(); i=0; for a in "Kontakte com.google.android.contacts" "Chrome com.android.chrome" "Telefon com.google.android.dialer" "Maps com.google.android.apps.maps" "Gmail com.google.android.gm" "Kalender com.google.android.calendar" "Fotos com.google.android.apps.photos" "Uhr com.google.android.deskclock"; do i=$((i+1)); set -- $a; c=$(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $2 | tail -1 | tr -d '\r'); c=${c#*/}; [ "${c:0:1}" = . ] && c="$2$c"; A+=("string:APP_NAME_$i:$1" "string:APP_PACKAGE_$i:$2" "string:APP_USER_$i:UserHandle{0}" "string:APP_ACTIVITY_CLASS_NAME_$i:$c"); done
A+=("string:APP_NAME_25:Gmail" "string:APP_PACKAGE_25:com.google.android.gm" "string:APP_USER_25:UserHandle{$U}")
A+=(int:HOME_APPS_NUM:8 boolean:FIRST_SETTINGS_OPEN:false boolean:AUTO_SHOW_KEYBOARD:false boolean:SHOW_STATUS_BAR:true boolean:SHOW_NEXT_EVENT:true boolean:WEATHER_AT_LOCATION:true "string:SECOND_CLOCK_PLACE:Bern" string:SECOND_CLOCK_ZONE:Europe/Zurich string:SECOND_CLOCK_COUNTRY:CH string:SECOND_CLOCK_LATITUDE:46.95 string:SECOND_CLOCK_LONGITUDE:7.45 "string:SECOND_CLOCK_PLACE_2:Rio de Janeiro" string:SECOND_CLOCK_ZONE_2:America/Sao_Paulo string:SECOND_CLOCK_COUNTRY_2:BR string:SECOND_CLOCK_LATITUDE_2:-22.91 string:SECOND_CLOCK_LONGITUDE_2:-43.17)
setprefs $P "${A[@]}"
adb emu geo fix 7.45 46.95; sleep 3; shot anderswo-schweiz 8
up; tap openSettings; tap Okay; home
# first change to the work list right after a start, once by touch and once with a swipe
adb shell am force-stop $P; home; sleep 5; up 1; tap profileWork; shot erster-wechsel-tippen 1
home; adb shell am force-stop $P; home; sleep 5; up 1; adb shell input swipe 850 1400 200 1400 200; shot erster-wechsel-wischen 1
adb shell input swipe 200 1400 850 1400 200; shot zurueck-privat 1
home
# a nearer event has to show up after a return
event Zahnarzt 60; sleep 2; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 2; home; shot naeherer-termin 2; note "event $(text_of nextEvent)"
adb shell content delete --uri content://com.android.calendar/events --where "title=\'Zahnarzt\'"; sleep 2; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 2; home; sleep 1; note "event after delete $(text_of nextEvent)"
tap placeClock; shot weltuhr 4; note "world clock: $(top_app)"; home
tap placeWeather; shot wetter-anderer-ort 6; note "place weather: $(top_app)"; home
tap 'id/weather' 1; note "weather: $(top_app)"; home
# hidden home apps
setprefs $P boolean:HIDE_HOME_APPS:true; up; shot liste-ohne-startapps 1; adb shell input tap 400 250; adb shell input text foto; sleep 3; shot suche-versteckte 1; note "search foto: $(top_app)"; home
setprefs $P boolean:HIDE_HOME_APPS:false
up; tap openSettings; shot einstellungen 2; adb shell input swipe 540 1900 540 500 300; sleep 1; adb shell input swipe 540 1900 540 500 300; sleep 1; tap 'id/advanced'; adb shell input swipe 540 1900 540 300 300; shot einstellungen-erweitert 2; home
# screen time in milliseconds
F=/data/data/$P/shared_prefs/app.olauncher.xml
total() { local v; v=$(adb shell grep -oE "'SCREEN_TIME_TOTAL\" value=\"[0-9]+'" $F | grep -oE '[0-9]+$'); echo "${v:-0}"; }
step() { local a b; a=$T; home; sleep 3; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 1; home; sleep 3; T=$(total); note "screen time $1: +$(( (T-a)/1000 )) s, shown $(text_of tvScreenTime)"; }
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 65; home; sleep 3; T=$(total); note "screen time start $((T/1000)) s"
adb shell am start --user "$U" -n com.android.chrome/com.google.android.apps.chrome.Main >/dev/null; sleep 65; step "65 s work app"
adb shell dumpsys package com.google.android.apps.wellbeing | grep -E "Provider|permission=|uthorit" | sort -u | head -60 > out/wellbeing.txt
adb shell am start -n com.google.android.apps.wellbeing/.settings.TopLevelSettingsActivity >/dev/null; shot digital-wellbeing 12; home; sleep 2; note "ours next to it: $(( $(total)/1000 )) s"
# pause and resume work
up; tap profileWork; tap profilePause; sleep 5; home; shot arbeit-pausiert 1; up; tap profileWork; tap profilePause; sleep 6; home; shot arbeit-wieder-an 2
# at one of the places: without a network the time zone decides
adb shell cmd connectivity airplane-mode enable; adb shell svc wifi enable; sleep 12; home; adb shell am force-stop $P; home; shot in-der-schweiz 10; note "country in flight mode '$(adb shell getprop gsm.operator.iso-country)'"
adb shell cmd alarm set-timezone America/Sao_Paulo; adb emu geo fix -43.17 -22.91; setprefs $P long:LOCATION_UPDATED:0 long:WEATHER_LAST_UPDATED:0; shot in-brasilien 10
adb shell cmd connectivity airplane-mode disable; sleep 3
adb logcat -d > /tmp/l.txt; grep -A25 "FATAL EXCEPTION" /tmp/l.txt > out/crashes.txt; grep " W System.err" /tmp/l.txt | grep -v "	at " | tail -40 > out/errors.txt
# midnight: a time zone in which the next full hour is the end of the day
M=$((10#$(date -u +%M))); H=$((10#$(date -u +%H))); if [ $M -ge 35 ] && [ $M -le 58 ]; then
O=$(( (24-(H+1)%24)%24 )); [ $O -gt 14 ] && O=$((O-24)); if [ $O -ge 0 ]; then Z="Etc/GMT-$O"; else Z="Etc/GMT+$((-O))"; fi
adb shell cmd alarm set-timezone $Z; home; adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 2; home; sleep 4; note "$Z $(adb shell date) before midnight: $(( $(total)/1000 )) s, shown $(text_of tvScreenTime)"
adb shell input keyevent KEYCODE_WAKEUP; while [ $((10#$(date -u +%M))) -ge 35 ] && [ $((10#$(date -u +%M%S))) -lt 5900 ]; do sleep 5; done
adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 130; home; shot nach-mitternacht 3; note "$(adb shell date) app open from $(date -u +%M%S) minus 135 s: $(( $(total)/1000 )) s, shown $(text_of tvScreenTime)"; else note "no midnight at $H:$M"; fi
adb logcat -d | grep -A25 "FATAL EXCEPTION" >> out/crashes.txt
exit 0
