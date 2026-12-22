#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=../upstream.lock
source "$ROOT_DIR/upstream.lock"

WORK_DIR="${UPSTREAM_WORK_DIR:-$ROOT_DIR/build/upstream}"
SOURCE_DIR="$WORK_DIR/BloodMagic"
OUTPUT_JAR="$ROOT_DIR/libs/BloodMagic-reference-dev.jar"
BUILD_JAVA_HOME="${BLOODMAGIC_JAVA_HOME:-}"

checksum() {
    sha256sum "$1" | cut -d ' ' -f 1
}

if [[ -s "$OUTPUT_JAR" && "${PREPARE_FORCE_REBUILD:-0}" != "1" ]]; then
    if [[ "$(checksum "$OUTPUT_JAR")" == "$BM_DEV_SHA256" ]]; then
        echo "Using existing $OUTPUT_JAR"
        exit 0
    fi
fi

if [[ -z "$BUILD_JAVA_HOME" ]]; then
    echo "BLOODMAGIC_JAVA_HOME must point to the pinned JDK 17 installation" >&2
    exit 1
fi
if [[ ! -x "$BUILD_JAVA_HOME/bin/java" || ! -x "$BUILD_JAVA_HOME/bin/javac" || ! -x "$BUILD_JAVA_HOME/bin/jar" ]]; then
    echo "BLOODMAGIC_JAVA_HOME does not contain a complete JDK" >&2
    exit 1
fi
EXPECTED_JAVAC_VERSION="${EXPECTED_BLOODMAGIC_JAVAC_VERSION:-$BM_BUILD_JAVAC}"
if [[ "$("$BUILD_JAVA_HOME/bin/javac" -version 2>&1)" != "javac $EXPECTED_JAVAC_VERSION" ]]; then
    echo "JDK $EXPECTED_JAVAC_VERSION is required for the Blood Magic reference build" >&2
    exit 1
fi

mkdir -p "$WORK_DIR" "$ROOT_DIR/libs"
if [[ ! -d "$SOURCE_DIR/.git" ]]; then
    rm -rf "$SOURCE_DIR"
    git clone "$BM_REPOSITORY" "$SOURCE_DIR"
fi
if ! git -C "$SOURCE_DIR" cat-file -e "$BM_REVISION^{commit}" 2>/dev/null; then
    git -C "$SOURCE_DIR" fetch origin "$BM_REVISION"
fi
git -C "$SOURCE_DIR" checkout --detach "$BM_REVISION"
git -C "$SOURCE_DIR" reset --hard "$BM_REVISION"
if [[ "$(git -C "$SOURCE_DIR" rev-parse HEAD)" != "$BM_REVISION" ]]; then
    echo "Failed to check out the Blood Magic reference revision" >&2
    exit 1
fi

(
    cd "$SOURCE_DIR"
    export JAVA_HOME="$BUILD_JAVA_HOME"
    export PATH="$JAVA_HOME/bin:$PATH"
    bash ./gradlew classes --no-daemon
)
printf 'Manifest-Version: 1.0\nFMLAT: NEI_at.cfg\n\n' > "$SOURCE_DIR/build/dev-manifest.mf"
python3 "$ROOT_DIR/scripts/package-dev-jar.py" \
    --classes "$SOURCE_DIR/build/classes/java/main" \
    --resources "$SOURCE_DIR/build/resources/main" \
    --manifest "$SOURCE_DIR/build/dev-manifest.mf" \
    --output "$OUTPUT_JAR"

for required_class in \
    WayofTime/alchemicalWizardry/common/IDemon.class \
    WayofTime/alchemicalWizardry/common/entity/mob/EntityDemon.class \
    WayofTime/alchemicalWizardry/common/demonVillage/demonHoard/demon/EntityMinorDemonGrunt.class \
    WayofTime/alchemicalWizardry/common/demonVillage/demonHoard/demon/EntityMinorDemonGruntGuardianEarth.class; do
    if ! "$BUILD_JAVA_HOME/bin/jar" tf "$OUTPUT_JAR" | grep -F "$required_class" >/dev/null; then
        echo "$required_class is missing from $OUTPUT_JAR" >&2
        exit 1
    fi
done
"$BUILD_JAVA_HOME/bin/javap" -classpath "$OUTPUT_JAR" WayofTime.alchemicalWizardry.common.IDemon \
    | grep -F 'setDropCrystal(boolean)' >/dev/null

actual="$(checksum "$OUTPUT_JAR")"
if [[ "$actual" != "$BM_DEV_SHA256" ]]; then
    echo "Blood Magic development JAR checksum mismatch: expected $BM_DEV_SHA256, got $actual" >&2
    exit 1
fi
if [[ "${PREPARE_KEEP_SOURCES:-0}" != "1" ]]; then
    rm -rf "$SOURCE_DIR"
fi
echo "Created $OUTPUT_JAR"
