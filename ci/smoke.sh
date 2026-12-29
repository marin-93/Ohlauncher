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
out_in() { adb shell am start -a android.settings.SETTINGS >/dev/null; sleep 2; home; sleep 3; }
note "Zurich: $(text_of nextEvent)"; adb shell cmd alarm set-timezone America/Sao_Paulo; out_in; note "Sao Paulo: $(text_of nextEvent)"; shot nach-reise 1
adb shell cmd alarm set-timezone Asia/Tokyo; out_in; note "Tokyo: $(text_of nextEvent)"; adb shell cmd alarm set-timezone Europe/Zurich; out_in; note "Zurich again: $(text_of nextEvent)"
adb logcat -d | grep -A25 "FATAL EXCEPTION" > out/crashes.txt
adb shell cmd role remove-role-holder --user 0 android.app.role.HOME $P; adb uninstall $P >/dev/null; adb logcat -c
adb install apks/release.apk >/dev/null; adb shell cmd role add-role-holder --user 0 android.app.role.HOME $R; grant $R; home; sleep 4; setprefs $R "${A[@]}"; sleep 6; shot release 2
up; tap profileWork; shot release-liste-arbeit 1; tap openSettings; tap Okay; shot release-einstellungen 1; home; note "release: $(top_app) $(text_of nextEvent) $(text_of tvScreenTime)"
adb logcat -d | grep -A25 "FATAL EXCEPTION" > out/crashes-release.txt
exit 0
