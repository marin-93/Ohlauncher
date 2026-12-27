#!/bin/bash
P=io.github.marin93.ohlauncher.debug
mkdir -p out; N=0
shot() { N=$((N+1)); sleep "${2:-2}"; adb exec-out screencap -p > "out/$(printf %02d $N)-$1.png"; }
find_xy() { local i c; for i in 1 2 3; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; c=$(adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -E "(text|resource-id)=\"[^\"]*$1[^\"]*\"" | sed -n "${2:-1}p" | grep -oE 'bounds="[^"]+"' | grep -oE '[0-9]+' | tr '\n' ' '); [ -n "$c" ] && break; sleep 1; done; [ -z "$c" ] && { echo "not found: $1" >> out/notes.txt; return 1; }; set -- $c; X=$((($1+$3)/2)); Y=$((($2+$4)/2)); }
tap() { find_xy "$1" "$2" && adb shell input tap $X $Y; sleep 1.5; }
hold() { find_xy "$1" "$2" && adb shell input swipe $X $Y $X $Y 1300; sleep 2; }
up() { adb shell input swipe 540 2100 540 1200 150; sleep 2; }
home() { adb shell input keyevent KEYCODE_HOME; sleep 1.5; }
adb root; sleep 3; adb wait-for-device
adb shell settings put system screen_off_timeout 1800000
adb shell "setprop persist.sys.locale de-CH; setprop ctl.restart zygote"; sleep 25; adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done; sleep 10
adb shell settings put global time_zone_auto 0; adb shell cmd alarm set-timezone America/Sao_Paulo
adb install -r app/build/outputs/apk/debug/app-debug.apk; adb logcat -c
adb shell cmd role add-role-holder --user 0 android.app.role.HOME $P
U=$(adb shell pm create-user --profileOf 0 --managed Arbeit | grep -oE '[0-9]+$' | tr -d '\r')
adb shell am start-user "$U"; sleep 8
for a in com.android.chrome com.google.android.gm com.google.android.calendar; do adb shell pm install-existing --user "$U" $a >/dev/null 2>&1; done
adb shell pm grant $P android.permission.ACCESS_COARSE_LOCATION
adb emu geo fix -49.27 -25.43; adb shell cmd location set-location-enabled true
home; sleep 3; adb shell am force-stop $P
F=/data/data/$P/shared_prefs/app.olauncher.xml
setprefs() { adb shell am force-stop $P; adb pull $F out/p.xml >/dev/null; python3 - "$@" <<'PY'
import re,sys
s=open('out/p.xml').read()
for a in sys.argv[1:]:
    t,k,v=a.split(':',2)
    s=re.sub(r'\s*<string name="%s">.*?</string>|\s*<(int|long|float|boolean) name="%s".*?/>'%(k,k),'',s)
    x='<string name="%s">%s</string>'%(k,v) if t=='string' else '<%s name="%s" value="%s" />'%(t,k,v)
    s=s.replace('</map>','    '+x+'\n</map>')
open('out/p.xml','w').write(s)
PY
O=$(adb shell stat -c %U:%G $(dirname $F) | tr -d '\r'); adb push out/p.xml $F >/dev/null; adb shell "chown $O $F; chmod 660 $F; restorecon $F"; home; sleep 6; }
A=(); i=0; for a in "Kontakte com.google.android.contacts" "Chrome com.android.chrome" "Telefon com.google.android.dialer" "Maps com.google.android.apps.maps" "Gmail com.google.android.gm" "Kalender com.google.android.calendar" "Fotos com.google.android.apps.photos" "Uhr com.google.android.deskclock"; do i=$((i+1)); set -- $a; A+=("string:APP_NAME_$i:$1" "string:APP_PACKAGE_$i:$2" "string:APP_USER_$i:UserHandle{0}"); done
setprefs "${A[@]}" int:HOME_APPS_NUM:8 boolean:FIRST_SETTINGS_OPEN:false boolean:AUTO_SHOW_KEYBOARD:false boolean:WEATHER_AT_LOCATION:true "string:SECOND_CLOCK_PLACE:Bern" string:SECOND_CLOCK_ZONE:Europe/Zurich string:SECOND_CLOCK_COUNTRY:CH "string:SECOND_CLOCK_PLACE_2:Curitiba" string:SECOND_CLOCK_ZONE_2:America/Sao_Paulo string:SECOND_CLOCK_COUNTRY_2:BR
shot brasilien-mit-plus 8
hold Chrome; shot platz-belegt; tap addPairApp; shot daneben-auswahl; tap "Neuer Tab"; shot chrome-paar 3
home; tap '\+' 1; tap profileWork; shot rechts-arbeit-auswahl; tap Gmail; shot rechts-gmail 3
hold Maps; tap addPairApp; tap Einstellungen; home; shot zwei-paare 2
adb shell am start -n $P/app.olauncher.MainActivity >/dev/null; adb shell input swipe 900 2150 900 2150 1400; sleep 2; shot einstellungen
find_xy weatherPlace && adb shell input tap $X $Y; shot wetter-dialog; adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
home; adb shell input swipe 900 2150 900 2150 1400; sleep 2; tap secondClockPlace 1; shot uhr-menue; adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input swipe 540 1900 540 900 300; sleep 1; tap addShortcut; shot verknuepfungen; adb shell input swipe 540 1900 540 700 300; shot verknuepfungen-unten; adb shell input swipe 540 700 540 1500 300; sleep 1
tap "Eigener Link"; shot link-dialog; tap linkName; adb shell input text Fahrplan; tap linkAddress; adb shell input text sbb.ch; adb shell input keyevent KEYCODE_BACK; sleep 1; tap tvAction; shot link-angelegt 3
home; adb shell input swipe 900 2150 900 2150 1400; sleep 2; adb shell input swipe 540 1900 540 900 300; sleep 1; tap addShortcut; tap "Einstellungsverkn"; shot einrichten 3; tap "Akku|WLAN|Internet|Display" 1; shot auf-startbildschirm 3; tap tvAction; shot verknuepfung-auf-home 3
up; tap profileWork; tap profilePause; sleep 6; home; shot arbeit-pausiert 2
adb shell cmd alarm set-timezone Europe/Zurich; adb emu geo fix 7.45 46.95; sleep 3; setprefs long:WEATHER_LAST_UPDATED:0; shot schweiz 8
tap 'id/weather$|id/weather' 1; shot wetter-antippen 6; home
adb logcat -d > out/l.txt; grep -A25 "FATAL EXCEPTION" out/l.txt > out/crashes.txt; grep " W System.err" out/l.txt | grep -v "json" | grep -v "	at " | tail -40 > out/errors.txt; rm out/l.txt
keytool -genkeypair -keystore /tmp/t.jks -storepass android -keypass android -alias t -keyalg RSA -validity 100 -dname CN=t 2>/dev/null
BT=$(ls -d $ANDROID_HOME/build-tools/* | sort -V | tail -1)
$BT/apksigner sign --ks /tmp/t.jks --ks-pass pass:android --out /tmp/r.apk app/build/outputs/apk/release/app-release-unsigned.apk
adb install -r /tmp/r.apk; adb logcat -c; R=io.github.marin93.ohlauncher
adb shell cmd role add-role-holder --user 0 android.app.role.HOME $R; home; sleep 3; home; shot release-start 4; up; shot release-liste; home
adb shell input swipe 900 2150 900 2150 1400; shot release-einstellungen 3
adb logcat -d | grep -A25 "FATAL EXCEPTION" > out/crashes-release.txt
exit 0
