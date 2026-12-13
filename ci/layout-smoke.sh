#!/usr/bin/env bash
set -euo pipefail
mkdir -p layout
tools="$ANDROID_HOME/cmdline-tools/latest/bin"
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$tools:$PATH"
sdkmanager "platform-tools" "emulator" "$IMAGE"
echo no | avdmanager create avd -n neko -k "$IMAGE" --force
# This job runs on a disposable GitHub-hosted Ubuntu VM.
if [[ ! -w /dev/kvm ]]; then
  if ! command -v setfacl >/dev/null; then sudo apt-get update -qq && sudo apt-get install -y acl; fi
  sudo setfacl -m "u:$USER:rw" /dev/kvm
fi
emulator -avd neko -no-window -gpu swiftshader_indirect -no-audio -no-snapshot -no-boot-anim -camera-back none -camera-front none >layout/emulator.log 2>&1 &
pid=$!
trap 'adb logcat -d -b crash > layout/crashes.txt || true; kill "$pid" || true' EXIT
timeout 240 adb wait-for-device
timeout 240 bash -c 'until adb shell getprop sys.boot_completed | grep -q 1; do sleep 2; done'
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb install -r apk/app-debug.apk
adb shell am start -W -n app.nekodrama/.MainActivity
capture() {
  local file="$1" label="$2"
  for attempt in {1..8}; do
    sleep 2
    adb shell uiautomator dump /sdcard/layout.xml >/dev/null || continue
    adb exec-out cat /sdcard/layout.xml >"layout/$file.xml"
    adb exec-out screencap -p >"layout/$file.png"
    if grep -q "$label" "layout/$file.xml"; then return 0; fi
  done
  cat "layout/$file.xml" || true
  return 1
}
capture home 'NekoDrama'
python3 - <<'PY'
from xml.etree import ElementTree as ET
import re,subprocess,os
root=ET.parse("layout/home.xml")
tabs=["Home","Discover","Search","Library","Extensions"]
def bounds(label):
    n=next(n for n in root.iter("node") if label in (n.get("text"),n.get("content-desc")))
    x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
    assert x<r and y<b
    return ((x+r)//2, (y+b)//2)
centres=[bounds(label) for label in tabs]
print("Navigation positions:",centres)
if os.environ["FORM"]=="tv":
    assert len(set(y for x,y in centres))==5
    for key in ["KEYCODE_DPAD_DOWN","KEYCODE_DPAD_CENTER"]:
        subprocess.run(["adb","shell","input","keyevent",key],check=True)
else:
    assert len(set(x for x,y in centres))==5
    subprocess.run(["adb","shell","input","tap",*map(str,centres[1])],check=True)
PY
capture discover 'All regions'
adb shell pidof app.nekodrama
