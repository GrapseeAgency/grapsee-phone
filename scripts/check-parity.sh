#!/usr/bin/env bash
# Calls only the pure phone-number rules. No devices or OS handoffs.
set -euo pipefail
cd "$(dirname "$0")/.."
D=$(mktemp -d)
trap 'rm -rf "$D"' EXIT
SRC=android/app/src/main/java/com/grapsee/phone/DialRules.kt
if command -v kotlinc >/dev/null; then
  kotlinc "$SRC" tests/Parity.kt -include-runtime -d "$D/parity.jar"
  java -jar "$D/parity.jar" tests/dial-vectors.tsv
else
  : "${GRADLE_HOME:?Install kotlinc, or point GRADLE_HOME to Gradle 8.10.2}"
  G="$GRADLE_HOME/lib"
  java -cp "$G/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
    -classpath "$G/kotlin-stdlib-1.9.24.jar" -jvm-target 17 -d "$D/classes" "$SRC" tests/Parity.kt
  java -cp "$D/classes:$G/*" ParityKt tests/dial-vectors.tsv
fi
swiftc ios/GrapseePhone/Core/DialRules.swift tests/swift/main.swift -o "$D/swift-parity"
"$D/swift-parity" tests/dial-vectors.tsv
