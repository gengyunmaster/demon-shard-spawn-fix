#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PROJECT_VERSION="$(sed -n 's/^version = "\(.*\)"$/\1/p' "$ROOT_DIR/build.gradle" | head -n 1)"
VERSION="${1:-$PROJECT_VERSION}"
WORK_DIR="${REPRODUCIBILITY_WORK_DIR:-${TMPDIR:-/tmp}/demon-shard-spawn-fix-reproducibility}"

if [[ -z "${JAVA_HOME:-}" || ! -x "$JAVA_HOME/bin/javac" ]]; then
    echo "JAVA_HOME must point to a complete JDK 8 installation" >&2
    exit 1
fi
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.gradle}"
"$ROOT_DIR/scripts/prepare-upstream.sh"

cd "$ROOT_DIR"
./gradlew clean build verifyTransformer --no-daemon
./scripts/verify-release.sh "$VERSION"

rm -rf "$WORK_DIR"
mkdir -p "$WORK_DIR/source/libs"
cp "$ROOT_DIR/build/libs/DemonShardSpawnFix-$VERSION.jar" "$WORK_DIR/first.jar"
tar -C "$ROOT_DIR" \
    --exclude=.git \
    --exclude=.gradle \
    --exclude=.toolchain \
    --exclude=build \
    --exclude=run \
    --exclude='libs/*.jar' \
    -cf - . | tar -C "$WORK_DIR/source" -xf -
cp "$ROOT_DIR/libs/BloodMagic-reference-dev.jar" "$WORK_DIR/source/libs/"
cp "$ROOT_DIR/libs/MineFactoryReloaded-reference-dev.jar" "$WORK_DIR/source/libs/"

(
    export TZ="${REPRODUCIBILITY_ALT_TZ:-Pacific/Honolulu}"
    cd "$WORK_DIR/source"
    ./gradlew clean build verifyTransformer --no-daemon
    ./scripts/verify-release.sh "$VERSION"
)

FIRST_SHA="$(sha256sum "$WORK_DIR/first.jar" | cut -d ' ' -f 1)"
SECOND_SHA="$(sha256sum "$WORK_DIR/source/build/libs/DemonShardSpawnFix-$VERSION.jar" | cut -d ' ' -f 1)"
if [[ "$FIRST_SHA" != "$SECOND_SHA" ]]; then
    echo "Reproducible build failed: $FIRST_SHA != $SECOND_SHA" >&2
    exit 1
fi

echo "Reproducible build verified: $FIRST_SHA"
