#!/bin/bash
set -eu
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
export ANDROID_AVD_HOME="$RUNNER_TEMP/avds"
mkdir -p captures "$ANDROID_AVD_HOME"
echo 'no' | avdmanager create avd --force -n dawn12 --path "$ANDROID_AVD_HOME/dawn12.avd" -k 'system-images;android-32;google_apis;x86_64' -d pixel_4
test -s "$ANDROID_AVD_HOME/dawn12.avd/config.ini"
printf 'avd.ini.encoding=UTF-8\npath=%s/dawn12.avd\ntarget=android-32\n' "$ANDROID_AVD_HOME" > "$ANDROID_AVD_HOME/dawn12.ini"
emulator -list-avds | grep -Fx dawn12
adb start-server
emulator @dawn12 -no-metrics -no-window -gpu swiftshader -noaudio -no-snapshot -no-boot-anim -memory 2048 >captures/boot.log 2>&1 &
emu=$!
trap 'timeout 6 adb logcat -d -b crash > captures/crash.log || true; tail -30 captures/boot.log; tail -30 captures/crash.log; kill "$emu" || true' EXIT
for i in $(seq 1 50);do
    kill -0 "$emu" || exit 1
    if timeout 2 adb wait-for-device; then break; fi
done
for i in $(seq 1 90); do
    if [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; then break; fi
    sleep 2
done
adb shell input keyevent 82
adb install releases/Drayven.apk
adb shell am start -W -n ir.irautox.clashofdrayven/.MainActivity
capture(){
    adb exec-out screencap -p > "captures/$1.png"
    python3 - "$1" <<'PYIMG'
import sys,io,base64
from PIL import Image
photo=Image.open('captures/'+sys.argv[1]+'.png').convert('RGB')
photo.thumbnail((680,380))
preview=io.BytesIO()
photo.save(preview,format="JPEG",quality=75)
for line in base64.encodebytes(preview.getvalue()).decode().splitlines():
    print('Preview-'+sys.argv[1]+' '+line)
PYIMG
    adb shell pidof ir.irautox.clashofdrayven
}
sleep 14
capture start
for i in $(seq 1 4);do
    timeout 15 adb shell uiautomator dump /sdcard/screen.xml >/dev/null 2>&1 || true
    adb exec-out cat /sdcard/screen.xml >screen.xml
    if grep -q 'آرتمیس' screen.xml; then break; fi
    sleep 2
done
capture tutorial
grep -q 'آرتمیس' screen.xml
for i in 1 2 3 4; do
    timeout 15 adb shell uiautomator dump /sdcard/screen.xml >/dev/null
    adb exec-out cat /sdcard/screen.xml >screen.xml
    coords=$(python3 - <<'PY'
import re,xml.etree.ElementTree as ET
for v in ET.parse("screen.xml").iter('node'):
    if v.get("class")=="android.widget.Button":
        a,b,c,d=map(int,re.findall('[0-9]+',v.get('bounds')))
        print((a+c)//2,(b+d)//2)
        break
PY
)
    adb shell input tap $coords
    sleep .5
done
sleep 2
capture invasion
sleep 5
capture revenge
