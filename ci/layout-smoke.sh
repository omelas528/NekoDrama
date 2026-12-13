#!/usr/bin/env bash
set -euo pipefail
mkdir -p layout
sudo apt-get update -qq
sudo apt-get install -y --no-install-recommends acl ffmpeg libpulse0 libx11-6 libnss3 libxcomposite1 libxcursor1 libxi6 libxtst6 libxrandr2 libxkbcommon0 libxkbcommon-x11-0 libgl1 libegl1 libasound2t64
tools="$ANDROID_HOME/cmdline-tools/latest/bin"
export PATH="$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$tools:$PATH"
timeout 240 sdkmanager "platform-tools" "emulator" "$IMAGE" </dev/null
export ANDROID_USER_HOME="$HOME/.android"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd -n neko -k "$IMAGE" -p "$ANDROID_AVD_HOME/neko.avd" --force
# Command-line tools and emulator releases can use different default homes.
if [[ ! -f "$ANDROID_AVD_HOME/neko.ini" ]]; then
  test -f "$ANDROID_AVD_HOME/neko.avd/config.ini"
  printf 'avd.ini.encoding=UTF-8\npath=%s/neko.avd\ntarget=android-%s\n' "$ANDROID_AVD_HOME" "$(cut -d';' -f2 <<<"$IMAGE" | cut -d- -f2)" > "$ANDROID_AVD_HOME/neko.ini"
fi
if [[ "$FORM" == tv ]]; then
  width=1920; height=1080; density=320
else
  width=1080; height=2340; density=420
fi
config="$ANDROID_AVD_HOME/neko.avd/config.ini"
sed -i -E '/^hw.lcd.(width|height|density)[[:space:]]*=/d' "$config"
printf '\nhw.lcd.width=%s\nhw.lcd.height=%s\nhw.lcd.density=%s\n' "$width" "$height" "$density" >> "$config"
emulator -list-avds | grep -Fx neko
# This job runs on a disposable GitHub-hosted Ubuntu VM.
if [[ ! -w /dev/kvm ]]; then
  sudo setfacl -m "u:$USER:rw" /dev/kvm
fi
adb start-server
emulator -version
emulator -accel-check
emulator -avd neko -no-window -gpu swiftshader -no-audio -no-snapshot -no-boot-anim -camera-back none -camera-front none >layout/emulator.log 2>&1 &
pid=$!
cleanup() {
  timeout 8 adb logcat -d -b crash > layout/crashes.txt || true
  tail -50 layout/emulator.log
  tail -40 layout/crashes.txt
  kill "$pid" || true
}
trap cleanup EXIT
deadline=$((SECONDS+210))
until timeout 5 adb shell getprop sys.boot_completed 2>/dev/null | grep -q 1; do
  kill -0 "$pid" || exit 1
  if ((SECONDS >= deadline)); then echo "Emulator failed to boot"; exit 1; fi
  sleep 3
done
echo "Android booted"
adb devices
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb install -r "apk/app-$FLAVOR-debug.apk"
if [[ "$FORM" == phone ]]; then
  ffmpeg -loglevel error -f lavfi -i color=c=purple:s=320x180:r=12 -t 60 -c:v libx264 -pix_fmt yuv420p fixture.mp4
fi
python3 ci/migration.py seed
adb shell am start -W -n app.nekodrama/.MainActivity
capture() {
  local file="$1" label="$2"
  for attempt in {1..8}; do
    sleep 2
    timeout 12 adb shell uiautomator dump /sdcard/layout.xml >/dev/null || continue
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
tabs=["Home","Search","Library","Profile"]
def bounds(label):
    n=next(n for n in root.iter("node") if label in (n.get("text"),n.get("content-desc")))
    x,y,r,b=map(int,re.findall(r"\d+",n.get("bounds")))
    assert x<r and y<b
    return ((x+r)//2, (y+b)//2)
centres=[bounds(label) for label in tabs]
print("Navigation positions:",centres)
if os.environ["FORM"]=="tv":
    assert len(set(y for x,y in centres))==4
    for key in ["KEYCODE_DPAD_DOWN","KEYCODE_DPAD_CENTER"]:
        subprocess.run(["adb","shell","input","keyevent",key],check=True)
else:
    assert len(set(x for x,y in centres))==4
    subprocess.run(["adb","shell","input","tap",*map(str,centres[1])],check=True)
PY
capture search "Filters"
tap_label() {
  python3 - "$1" "$2" <<'END'
from xml.etree import ElementTree as ET
import re, subprocess, sys
nodes = ET.parse("layout/" + sys.argv[1] + ".xml").iter("node")
node = next(n for n in nodes if n.get("text","").startswith(sys.argv[2]))
x,y,r,b = map(int,re.findall(r"\d+",node.get("bounds")))
subprocess.run(["adb","shell","input","tap",str((x+r)//2),str((y+b)//2)],check=True)
END
}
if [[ "$FORM" == phone ]]; then
  tap_label search Filters
  capture filters Regions
  tap_label filters Profile
  capture profile "Choose picture"
  tap_label profile Settings
  capture settings Extensions
  tap_label settings Appearance
  capture appearance Palette
  tap_label appearance "‹"
  capture settings Extensions
  tap_label settings Subtitles
  capture subtitles "Prefer English captions"
  tap_label subtitles "‹"
  capture settings Extensions
  tap_label settings Extensions
  capture extensions "Personal streams"
  tap_label extensions Library
  capture library Downloads
  tap_label library Downloads
  capture downloads "Play offline"
  tap_label downloads "▶"
  sleep 12
  adb shell input keyevent KEYCODE_HOME
  sleep 3
else
  adb shell input keyevent KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_CENTER
  capture profile "Choose picture"
fi
adb shell pidof app.nekodrama
python3 ci/migration.py verify
