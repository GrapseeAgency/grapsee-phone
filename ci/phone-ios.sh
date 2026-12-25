#!/usr/bin/env bash
# Only our fresh simulator is touched. Never opens tel: or invokes a remote service.
set -euo pipefail
cd "$(dirname "$0")/.."
repo="$PWD"
work=$(mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/phone-ci.XXXXXX")
phone=""
cleanup() {
  if [[ -n "$phone" ]]; then
    xcrun simctl shutdown "$phone" >/dev/null 2>&1 || true
    xcrun simctl delete "$phone" >/dev/null 2>&1 || true
  fi
  # Keep result bundles until the temporary hosted runner is destroyed.
}
trap cleanup EXIT
xcodebuild -version
sdk=$(xcrun --sdk iphonesimulator --show-sdk-version)
selection=$(xcrun simctl list devices available --json | python3 ci/phone-simulator.py "$sdk")
read -r type runtime <<< "$selection"
phone=$(xcrun simctl create "Grapsee Phone CI" "$type" "$runtime")
[[ "$phone" =~ ^[A-Fa-f0-9]{8}-[A-Fa-f0-9]{4}-[A-Fa-f0-9]{4}-[A-Fa-f0-9]{4}-[A-Fa-f0-9]{12}$ ]]
xcrun simctl boot "$phone"
xcrun simctl bootstatus "$phone" -b
destination="platform=iOS Simulator,id=$phone"
xcodebuild -project ios/GrapseePhone.xcodeproj -scheme GrapseePhone \
  -configuration Debug -destination "$destination" -derivedDataPath "$work/app" \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO build
app="$work/app/Build/Products/Debug-iphonesimulator/GrapseePhone.app"
test -x "$app/GrapseePhone"
xcrun simctl install "$phone" "$app"
launch=$(xcrun simctl launch "$phone" com.grapsee.phone)
printf '%s\n' "$launch"
pid=$(printf '%s\n' "$launch" | sed -nE 's/^com\.grapsee\.phone: ([0-9]+)$/\1/p')
[[ "$pid" =~ ^[1-9][0-9]*$ ]]
sleep 3
# Simulator processes share the Darwin host PID namespace. Fail if the app exits immediately.
kill -0 "$pid"
xcrun simctl terminate "$phone" com.grapsee.phone

# Only a debug-simulator fake can acknowledge this synthetic UI suite.
xcodebuild -project ios/GrapseePhone.xcodeproj -scheme GrapseePhone \
  -configuration Debug -destination "$destination" -parallel-testing-enabled NO \
  -only-testing:GrapseePhoneUITests/HandoffReviewTests \
  -derivedDataPath "$work/app" -resultBundlePath "$work/PhoneUI.xcresult" \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO test
xcrun xcresulttool get test-results summary --path "$work/PhoneUI.xcresult" > "$work/ui-summary.json"
python3 ci/phone-ui-result.py "$work/ui-summary.json"
# The separate package suite tests the original PhoneCore rules.
# Give Xcode a package-only directory and a named library product for scheme discovery.
# The XCTest and production rules copied below are the actual unmodified app sources.
mkdir -p "$work/PhoneCore/GrapseePhone"
cp "$repo/ci/PhoneCore-Package.swift" "$work/PhoneCore/Package.swift"
cp -R "$repo/ios/GrapseePhone/Core" "$work/PhoneCore/GrapseePhone/"
cp -R "$repo/ios/Tests" "$work/PhoneCore/"
cd "$work/PhoneCore"
xcodebuild -list -json > "$work/schemes.json"
scheme=$(python3 - "$work/schemes.json" <<'PY'
import json, sys
root = json.load(open(sys.argv[1]))
schemes = set(s for group in root.values() if isinstance(group, dict) for s in group.get("schemes", []))
for name in ("PhoneCore-Package", "PhoneCore", "PhoneCoreTests"):
    if name in schemes:
        print(name)
        break
else:
    raise SystemExit(f"No PhoneCore package test scheme found: {sorted(schemes)}")
PY
)
xcodebuild -scheme "$scheme" -destination "$destination" -configuration Debug \
  -parallel-testing-enabled NO -derivedDataPath "$work/tests" \
  -resultBundlePath "$work/PhoneCore.xcresult" CODE_SIGNING_ALLOWED=NO \
  CODE_SIGNING_REQUIRED=NO test
xcrun xcresulttool get test-results summary --path "$work/PhoneCore.xcresult" > "$work/summary.json"
python3 - "$work/summary.json" <<'PY'
import json, sys
r = json.load(open(sys.argv[1]))
if r.get("passedTests", 0) < 4 or r.get("failedTests") != 0 or r.get("skippedTests") != 0:
    raise SystemExit(f"Expected four or more passing, unskipped PhoneCore tests: {r!r}")
print(f"Verified launch smoke and {r['passedTests']} iOS simulator tests.")
PY

# Optional capability-screen evidence on the same already-prepared disposable simulator.
# Keep this separate from the actual build and handoff/number tests.
visual="${RUNNER_TEMP:-$work}/phone-ios-visual"
mkdir -p "$visual"
printf 'NOT RUN: waiting for optional native screenshot capture\n' > "$visual/status.txt"
navigation_passed=0
if xcodebuild -project "$repo/ios/GrapseePhone.xcodeproj" -scheme GrapseePhone \
  -configuration Debug -destination "$destination" -parallel-testing-enabled NO \
  -only-testing:GrapseePhoneUITests/VisualReferenceTests \
  -derivedDataPath "$work/app" -resultBundlePath "$work/PhoneVisual.xcresult" \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO test >"$visual/test.log" 2>&1; then
  navigation_passed=1
fi
# A later failed route must not destroy already captured, explicitly named screenshots.
# Never report the suite as passed when navigation failed, even if all attachments exist.
raw_visual="$work/PhoneVisualAttachments"
if [[ -d "$work/PhoneVisual.xcresult" ]] &&
   xcrun xcresulttool export attachments --path "$work/PhoneVisual.xcresult" --output-path "$raw_visual" >>"$visual/test.log" 2>&1 &&
   count=$(python3 "$repo/ci/phone-ios-visual.py" "$raw_visual" "$visual/screenshots" "$navigation_passed" 2>>"$visual/test.log"); then
  if [[ "$navigation_passed" == 1 && "$count" == 35 ]]; then
    printf 'PASS: 35 allowlisted iPhone normal core and capability-screen attachments; system cellular call surfaces remain unavailable.\n' > "$visual/status.txt"
  elif [[ "$navigation_passed" == 0 ]]; then
    printf 'INCOMPLETE: native visual navigation failed; retained %s/35 non-failure named screenshots. See test.log and coverage.json.\n' "$count" > "$visual/status.txt"
  else
    printf 'INCOMPLETE: expected all 35 named native screenshots, retained %s. See coverage.json.\n' "$count" > "$visual/status.txt"
  fi
else
  printf 'INCOMPLETE: native visual attachment export unavailable; navigation_passed=%s. See test.log.\n' "$navigation_passed" > "$visual/status.txt"
fi
cat "$visual/status.txt"

# Verify the same account route on the disposable simulator in actual system
# dark appearance, with largest text requested by the isolated test. This is
# optional visual evidence only; no permission or real call changes.
printf 'NOT RUN: checking disposable simulator appearance
' > "$visual/dark-status.txt"
if xcrun simctl ui "$phone" appearance dark >/dev/null 2>&1 &&
   xcrun simctl ui "$phone" appearance | grep -qi dark; then
  if xcodebuild -project "$repo/ios/GrapseePhone.xcodeproj" -scheme GrapseePhone \
    -configuration Debug -destination "$destination" -parallel-testing-enabled NO \
    -only-testing:GrapseePhoneUITests/VisualReferenceTests/testAccountLargeDynamicTypeKeepsPrivacyReachable \
    -derivedDataPath "$work/app" -resultBundlePath "$work/PhoneDark.xcresult" \
    CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO test >"$visual/dark-test.log" 2>&1 &&
    xcrun xcresulttool export attachments --path "$work/PhoneDark.xcresult" --output-path "$visual/screenshots-dark" >>"$visual/dark-test.log" 2>&1 &&
    find "$visual/screenshots-dark" -type f -iname '*.png' | grep -q .; then
    printf 'PASS: system-dark simulator account navigation and screenshot.\n' > "$visual/dark-status.txt"
  else
    printf 'INCOMPLETE: dark account navigation or attachment capture did not pass.\n' > "$visual/dark-status.txt"
  fi
else
  printf 'SKIPPED: simulator system appearance control unavailable.\n' > "$visual/dark-status.txt"
fi
cat "$visual/dark-status.txt"
