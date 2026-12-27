#!/usr/bin/env bash
set -euo pipefail
mkdir -p store-screenshots
adb shell wm size 1080x1920
adb shell wm density 420
adb shell settings put system screen_off_timeout 2147483647
adb root || true
adb wait-for-device
adb shell cmd connectivity airplane-mode enable || true
adb shell svc wifi disable
adb shell svc data disable
adb shell iptables -I OUTPUT 1 '!' -o lo -j REJECT || true
adb shell ip6tables -I OUTPUT 1 '!' -o lo -j REJECT || true
sleep 3
adb shell dumpsys connectivity | grep -E 'Active default network|Current Networks:' || true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb install -r exact-build/apk/debug/app-debug.apk
adb shell dumpsys package com.interhost.sizefit | grep -E 'versionCode=4|minSdk|versionName=1.0.3' | tee store-screenshots/version.txt
grep -q 'versionCode=4 ' store-screenshots/version.txt
grep -q 'versionName=1.0.3' store-screenshots/version.txt
adb shell am force-stop com.google.android.apps.nexuslauncher || true
adb shell am start -W -n com.interhost.sizefit/.MainActivity
sleep 12
trap 'adb exec-out screencap -p > store-screenshots/diagnostic.png; adb shell uiautomator dump /sdcard/diagnostic.xml; adb pull /sdcard/diagnostic.xml store-screenshots/diagnostic.xml || true; adb logcat -d -s AndroidRuntime ActivityTaskManager > store-screenshots/diagnostic.log || true' ERR
dump() {
  for k in $(seq 1 4); do
    if adb shell uiautomator dump /sdcard/sizefit-window.xml && adb pull /sdcard/sizefit-window.xml /tmp/sizefit-window.xml >/dev/null 2>&1; then return 0; fi
    sleep 2
  done
  return 1
}
taptext() {
  local name="$1" pos
  for i in $(seq 1 6); do
    dump
    pos="$(python3 - "$name" <<'PY'
import re,sys,xml.etree.ElementTree as ET
for n in ET.parse('/tmp/sizefit-window.xml').iter('node'):
    if n.attrib.get('text') == sys.argv[1] or n.attrib.get('content-desc') == sys.argv[1]:
        b=list(map(int,re.findall(r'\d+',n.attrib['bounds'])))
        if len(b)==4 and b[2]>b[0] and b[3]>b[1]:
            print((b[0]+b[2])//2,(b[1]+b[3])//2); break
PY
)"
    if [ -n "$pos" ]; then adb shell input tap $pos; sleep 2; return 0; fi
    sleep 1
  done
  echo "Missing UI element: $name"; cat /tmp/sizefit-window.xml; return 1
}
capture() {
  local output="$1" expected="$2"
  adb exec-out screencap -p > "store-screenshots/$output.png"
  dump
  cp /tmp/sizefit-window.xml "store-screenshots/$output.xml"
  if ! grep -Fq "$expected" /tmp/sizefit-window.xml; then cat /tmp/sizefit-window.xml; return 1; fi
  python3 - "$output" <<'PY'
import sys, struct
from pathlib import Path
p=Path('store-screenshots',sys.argv[1]+'.png')
b=p.read_bytes()
assert b[:8] == b'\x89PNG\r\n\x1a\n', p
w,h=struct.unpack('>II',b[16:24])
assert (w,h)==(1080,1920) and len(b)<8_000_000, (p,w,h,len(b))
print(p,w,h,len(b))
PY
}
dump
if grep -Fq "Pixel Launcher isn't responding" /tmp/sizefit-window.xml; then
  taptext 'Close app'
  adb shell am force-stop com.google.android.apps.nexuslauncher || true
  adb shell am start -W -n com.interhost.sizefit/.MainActivity
  sleep 6
fi
capture 01-home 'Compress Image'
taptext 'Compress Image'
capture 02-compress-image 'Select Photos'
adb shell input keyevent 4
sleep 2
taptext 'Images to PDF'
capture 03-images-to-pdf 'Select Photos'
adb shell input keyevent 4
sleep 2
taptext 'Settings'
capture 04-settings 'Privacy policy'
