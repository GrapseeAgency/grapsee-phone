#!/usr/bin/env bash
# Capture authentic native empty/capability states on a compatible, disposable
# hosted emulator. No SDK downloads/licenses, sudo, real device or calling actions.
set -euo pipefail
repo="$(cd "$(dirname "$0")/.." && pwd)"
out="${RUNNER_TEMP:?}/phone-visual"
mkdir -p "$out"
printf 'NOT RUN: checking already-installed emulator prerequisites\n' > "$out/status.txt"
skip() { printf 'SKIPPED: %s\n' "$*" | tee "$out/status.txt"; exit 0; }
sdk="${ANDROID_HOME:-}"
[[ -n "$sdk" ]] || skip "Android SDK is not installed"
[[ -x "$sdk/emulator/emulator" && -x "$sdk/platform-tools/adb" ]] || skip "No preinstalled Android emulator and adb"
[[ -r /dev/kvm && -w /dev/kvm ]] || skip "Existing runner has no accessible hardware virtualization"
"$sdk/emulator/emulator" -accel-check >/dev/null 2>&1 || skip "Hardware virtualization unavailable"
manager="$sdk/cmdline-tools/latest/bin/avdmanager"
[[ -x "$manager" ]] || skip "No preinstalled avdmanager"
image=""
for candidate in 'system-images;android-35;google_apis;x86_64' 'system-images;android-35;default;x86_64' 'system-images;android-34;google_apis;x86_64' 'system-images;android-34;default;x86_64'; do
  path="${candidate//;/\/}"
  if [[ -f "$sdk/$path/package.xml" && -f "$sdk/$path/system.img" ]]; then image="$candidate"; break; fi
done
[[ -n "$image" ]] || skip "No compatible preinstalled system image; no license or download attempted"
export ANDROID_AVD_HOME="$RUNNER_TEMP/phone-visual-avd"
mkdir -p "$ANDROID_AVD_HOME"
adb="$sdk/platform-tools/adb"
serial="emulator-5580"
emulator_pid=""
done_status=0
cleanup() {
  if [[ -n "$emulator_pid" ]]; then
    "$adb" -s "$serial" emu kill >/dev/null 2>&1 || kill "$emulator_pid" 2>/dev/null || true
  fi
  if [[ "$done_status" != 1 ]]; then printf 'FAILED: native visual capture did not complete; see emulator/test logs.\n' > "$out/status.txt"; fi
}
trap cleanup EXIT
printf 'no\n' | "$manager" create avd --name grapsee-phone-reference --package "$image" --path "$ANDROID_AVD_HOME/reference.avd"
"$sdk/emulator/emulator" -avd grapsee-phone-reference -port 5580 -no-window -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect -accel on >"$out/emulator.log" 2>&1 &
emulator_pid=$!
timeout 75 "$adb" -s "$serial" wait-for-device
booted=0
for attempt in $(seq 1 35); do
  if [[ "$("$adb" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then booted=1; break; fi
  sleep 3
done
[[ "$booted" == 1 ]]
# Explicit emulator serial, never a connected user's device.
"$adb" -s "$serial" shell wm size 1080x2340
"$adb" -s "$serial" shell wm density 443
"$adb" -s "$serial" shell settings put system font_scale 1.0
"$adb" -s "$serial" shell cmd uimode night no
"$adb" -s "$serial" shell input keyevent 82
"$adb" -s "$serial" install "$repo/android/app/build/outputs/apk/debug/app-debug.apk"
"$adb" -s "$serial" install "$repo/android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
timeout 120 "$adb" -s "$serial" shell am instrument -w -e class com.grapsee.phone.PhoneVisualReferenceTest com.grapsee.phone.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/instrumentation.txt"
grep -q 'OK (1 test)' "$out/instrumentation.txt"
for capture in 01-home-empty 02-voicemail-inbox-empty 03-voicemail-detail-unavailable 04-calling-lines-empty 05-blocked-numbers-unavailable 06-caller-safety-empty 07-phone-settings 08-call-recordings 09-forwarding 10-quick-responses 11-sounds 12-accessibility 13-wifi-calling 14-spam-settings 15-settings-blocked 16-sim-network 17-advanced-settings 18-sip-settings 19-about-phone 20-account-light 21-account-dark 22-account-dark-large-text 23-local-my-card 24-phone-permissions 25-phone-privacy 26-phone-menu; do
  "$adb" -s "$serial" exec-out run-as com.grapsee.phone cat "cache/phone-visual/$capture.png" > "$out/$capture.png"
  [[ -s "$out/$capture.png" ]]
done
# Normal, unmodified MainActivity journey. The emulator is fresh and the test
# only navigates read-only pages; no fake handoffs, grants, calls or saves.
for appearance in normal-light normal-dark-large; do
  if [[ "$appearance" == normal-dark-large ]]; then
    "$adb" -s "$serial" shell cmd uimode night yes
    "$adb" -s "$serial" shell settings put system font_scale 1.6
  fi
  timeout 230 "$adb" -s "$serial" shell am instrument -w -e class com.grapsee.phone.PhoneNormalVisualAcceptanceTest -e capturePrefix "$appearance" com.grapsee.phone.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/$appearance-navigation.txt"
  grep -q 'OK (1 test)' "$out/$appearance-navigation.txt"
  for page in home permissions contacts keypad favorites recents search account menu settings my-card reply-editor; do
    "$adb" -s "$serial" exec-out run-as com.grapsee.phone cat "cache/phone-visual/$appearance-$page.png" > "$out/$appearance-$page.png"
    [[ -s "$out/$appearance-$page.png" ]]
  done
done
python3 - "$out" <<'PY'
import pathlib,struct,sys
p=pathlib.Path(sys.argv[1])
files=list(p.glob('*.png'))
assert len(files)==50
for f in files:
  b=f.read_bytes(); assert b[:8]==b'\x89PNG\r\n\x1a\n' and len(b)>10000
  w,h=struct.unpack('>II',b[16:24]);assert w>=360 and h>=640
  print(f.name,w,h)
PY
printf 'PASS: 26 native Android controlled empty/capability screenshots plus 24 normal launcher core/account/menu/settings/editor captures in light and dark large text; no live Telecom states or physical-device audit.\n' | tee "$out/status.txt"
done_status=1
