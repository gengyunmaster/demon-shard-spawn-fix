#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
if [[ -z "${JAVA_HOME:-}" || ! -x "$JAVA_HOME/bin/javac" ]]; then
    echo "JAVA_HOME must point to a complete JDK 8 installation" >&2
    exit 1
fi
EXPECTED_JAVAC_VERSION="${EXPECTED_JAVAC_VERSION:-1.8.0_514}"
if [[ "$("$JAVA_HOME/bin/javac" -version 2>&1)" != "javac $EXPECTED_JAVAC_VERSION" ]]; then
    echo "JDK $EXPECTED_JAVAC_VERSION is required for verification" >&2
    exit 1
fi

"$ROOT_DIR/scripts/prepare-upstream.sh"
cd "$ROOT_DIR"
./gradlew verifyTransformer --no-daemon
