#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=../upstream.lock
source "$ROOT_DIR/upstream.lock"
"$ROOT_DIR/scripts/prepare-bloodmagic.sh"

WORK_DIR="${UPSTREAM_WORK_DIR:-$ROOT_DIR/build/upstream}"
SOURCE_DIR="$WORK_DIR/MineFactoryReloaded"
OUTPUT_JAR="$ROOT_DIR/libs/MineFactoryReloaded-reference-dev.jar"

if [[ -z "${JAVA_HOME:-}" ]]; then
    echo "JAVA_HOME must point to a JDK 8 installation" >&2
    exit 1
fi
if [[ ! -x "$JAVA_HOME/bin/java" || ! -x "$JAVA_HOME/bin/javac" || ! -x "$JAVA_HOME/bin/jar" ]]; then
    echo "JAVA_HOME does not contain a complete JDK" >&2
    exit 1
fi
EXPECTED_JAVAC_VERSION="${EXPECTED_JAVAC_VERSION:-$MFR_BUILD_JAVAC}"
if [[ "$("$JAVA_HOME/bin/javac" -version 2>&1)" != "javac $EXPECTED_JAVAC_VERSION" ]]; then
    echo "JDK $EXPECTED_JAVAC_VERSION is required for reproducible builds" >&2
    exit 1
fi

checksum() {
    sha256sum "$1" | cut -d ' ' -f 1
}

require_class() {
    local jar_path="$1"
    local class_path="$2"
    if ! "$JAVA_HOME/bin/jar" tf "$jar_path" | grep -F "$class_path" >/dev/null; then
        echo "$class_path is missing from $jar_path" >&2
        exit 1
    fi
}

if [[ -s "$OUTPUT_JAR" && "${PREPARE_FORCE_REBUILD:-0}" != "1" ]]; then
    if [[ "$(checksum "$OUTPUT_JAR")" == "$MFR_DEV_SHA256" ]]; then
        require_class "$OUTPUT_JAR" "powercrystals/minefactoryreloaded/tile/machine/TileEntityAutoSpawner.class"
        echo "Using existing $OUTPUT_JAR"
        exit 0
    fi
fi

mkdir -p "$WORK_DIR" "$ROOT_DIR/libs"
if [[ ! -d "$SOURCE_DIR/.git" ]]; then
    rm -rf "$SOURCE_DIR"
    git clone "$MFR_REPOSITORY" "$SOURCE_DIR"
fi
if ! git -C "$SOURCE_DIR" cat-file -e "$MFR_REVISION^{commit}" 2>/dev/null; then
    git -C "$SOURCE_DIR" fetch origin "$MFR_REVISION"
fi
git -C "$SOURCE_DIR" checkout --detach "$MFR_REVISION"
git -C "$SOURCE_DIR" reset --hard "$MFR_REVISION"
if [[ "$(git -C "$SOURCE_DIR" rev-parse HEAD)" != "$MFR_REVISION" ]]; then
    echo "Failed to check out the MFR reference revision" >&2
    exit 1
fi

sed -i "s|classpath 'net.minecraftforge.gradle:ForgeGradle:1.2-SNAPSHOT'|classpath 'com.anatawa12.forge:ForgeGradle:1.2-1.0.12'|" "$SOURCE_DIR/build.gradle"
if ! grep -F "com.anatawa12.forge:ForgeGradle:1.2-1.0.12" "$SOURCE_DIR/build.gradle" >/dev/null; then
    echo "Failed to pin the MFR ForgeGradle version" >&2
    exit 1
fi
printf 'rootProject.name = "MineFactoryReloaded"\n' > "$SOURCE_DIR/settings.gradle"

mkdir -p "$SOURCE_DIR/libs"
download_dependency() {
    local path="$1"
    local url="$2"
    local expected="$3"
    if [[ ! -s "$SOURCE_DIR/libs/$path" ]]; then
        curl -fL --retry 3 --connect-timeout 20 --max-time 300 "$url" -o "$SOURCE_DIR/libs/$path.part"
        mv "$SOURCE_DIR/libs/$path.part" "$SOURCE_DIR/libs/$path"
    fi
    local actual="$(checksum "$SOURCE_DIR/libs/$path")"
    if [[ "$actual" != "$expected" ]]; then
        echo "Checksum mismatch for $path: expected $expected, got $actual" >&2
        exit 1
    fi
}

download_dependency "industrialcraft-2-2.2.828-experimental-dev.jar" "$MFR_IC2_URL" "$MFR_IC2_SHA256"
download_dependency "forestry_1.7.10-4.2.9.57-dev.jar" "$MFR_FORESTRY_URL" "$MFR_FORESTRY_SHA256"
download_dependency "buildcraft-7.1.23-dev.jar" "$MFR_BUILDCRAFT_URL" "$MFR_BUILDCRAFT_SHA256"
download_dependency "appliedenergistics2-rv3-beta-22-dev.jar" "$MFR_AE2_URL" "$MFR_AE2_SHA256"

sed -i \
    -e 's|compile "net.industrial-craft:industrialcraft-2:2.2.828-experimental:dev"|compile files("libs/industrialcraft-2-2.2.828-experimental-dev.jar")|' \
    -e 's|compile "net.sengir.forestry:forestry_1.7.10:4.2.9.57:dev"|compile files("libs/forestry_1.7.10-4.2.9.57-dev.jar")|' \
    -e 's|compile "com.mod-buildcraft:buildcraft:7.1.23:dev"|compile files("libs/buildcraft-7.1.23-dev.jar")|' \
    -e 's|compile ("appeng:appliedenergistics2:rv3-beta-22:dev") {transitive = false}|compile files("libs/appliedenergistics2-rv3-beta-22-dev.jar")|' \
    "$SOURCE_DIR/build.gradle"
for dependency in industrialcraft-2 forestry_1.7.10 buildcraft-7.1.23 appliedenergistics2-rv3-beta-22; do
    if ! grep -F "$dependency" "$SOURCE_DIR/build.gradle" >/dev/null; then
        echo "Failed to configure MFR dependency $dependency" >&2
        exit 1
    fi
done

(
    cd "$SOURCE_DIR"
    "$ROOT_DIR/gradlew" setupDecompWorkspace build --no-daemon
)
printf 'Manifest-Version: 1.0\nFMLAT: MFR_at.cfg\n\n' > "$SOURCE_DIR/build/dev-manifest.mf"
python3 "$ROOT_DIR/scripts/package-dev-jar.py" \
    --classes "$SOURCE_DIR/build/classes/java/main" \
    --resources "$SOURCE_DIR/build/resources/main" \
    --manifest "$SOURCE_DIR/build/dev-manifest.mf" \
    --output "$OUTPUT_JAR"

for required_class in \
    powercrystals/minefactoryreloaded/MFRRegistry.class \
    powercrystals/minefactoryreloaded/api/IMobSpawnHandler.class \
    powercrystals/minefactoryreloaded/tile/machine/TileEntityAutoSpawner.class; do
    require_class "$OUTPUT_JAR" "$required_class"
done
"$JAVA_HOME/bin/javap" -classpath "$OUTPUT_JAR" -p powercrystals.minefactoryreloaded.tile.machine.TileEntityAutoSpawner \
    | grep -F 'activateMachine()' >/dev/null

actual="$(checksum "$OUTPUT_JAR")"
if [[ "$actual" != "$MFR_DEV_SHA256" ]]; then
    echo "MFR development JAR checksum mismatch: expected $MFR_DEV_SHA256, got $actual" >&2
    exit 1
fi
if [[ "${PREPARE_KEEP_SOURCES:-0}" != "1" ]]; then
    rm -rf "$SOURCE_DIR"
fi
echo "Created $OUTPUT_JAR"
