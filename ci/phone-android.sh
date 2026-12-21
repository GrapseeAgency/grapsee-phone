#!/usr/bin/env bash
# Build the real debug application and require actual test cases, not NO-SOURCE.
set -euo pipefail
cd "$(dirname "$0")/../android"
export JAVA_HOME="${JAVA_HOME_17_X64:-${JAVA_HOME:-}}"
: "${JAVA_HOME:?A JDK 17 installation is required}"
export PATH="$JAVA_HOME/bin:$PATH"
javac -version 2>&1 | grep -Eq '^javac 17([.]|$)'
: "${ANDROID_HOME:?An installed Android SDK is required}"
test -f "$ANDROID_HOME/platforms/android-35/android.jar" || { echo 'API 35 is not installed' >&2; exit 1; }
test -d "$ANDROID_HOME/build-tools/35.0.0" || { echo 'Build Tools 35.0.0 are not installed' >&2; exit 1; }
./gradlew --no-daemon --console=plain -Pandroid.builder.sdkDownload=false \
  :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
python3 ../ci/phone-results.py android "$PWD/app/build"
