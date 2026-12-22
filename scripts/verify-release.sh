#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PROJECT_VERSION="$(sed -n 's/^version = "\(.*\)"$/\1/p' "$ROOT_DIR/build.gradle" | head -n 1)"
VERSION="${1:-$PROJECT_VERSION}"

if [[ -z "$VERSION" ]]; then
    echo "Unable to determine the project version" >&2
    exit 1
fi
if [[ "$VERSION" != "$PROJECT_VERSION" ]]; then
    echo "Version $VERSION does not match build.gradle version $PROJECT_VERSION" >&2
    exit 1
fi
if [[ -z "${JAVA_HOME:-}" || ! -x "$JAVA_HOME/bin/javap" ]]; then
    echo "JAVA_HOME must point to a complete JDK 8 installation" >&2
    exit 1
fi

JAR_PATH="$ROOT_DIR/build/libs/DemonShardSpawnFix-$VERSION.jar"
if [[ ! -s "$JAR_PATH" ]]; then
    echo "$JAR_PATH does not exist" >&2
    exit 1
fi

export DEMON_SHARD_SPAWN_FIX_VERSION="$VERSION"
export DEMON_SHARD_SPAWN_FIX_JAR="$JAR_PATH"
python3 - <<'PY'
import json
import os
import struct
import zipfile

version = os.environ["DEMON_SHARD_SPAWN_FIX_VERSION"]
path = os.environ["DEMON_SHARD_SPAWN_FIX_JAR"]
required_classes = {
    "io/github/gengyunmaster/demonshardspawnfix/DemonShardSpawnFixMod.class",
    "io/github/gengyunmaster/demonshardspawnfix/asm/DemonShardSpawnFixCorePlugin.class",
    "io/github/gengyunmaster/demonshardspawnfix/asm/AutoSpawnerTransformer.class",
    "io/github/gengyunmaster/demonshardspawnfix/hook/AutoSpawnerHook.class",
}
forbidden_prefixes = (
    "WayofTime/",
    "powercrystals/",
    "cofh/",
    "net/minecraft/",
    "net/minecraftforge/",
    "cpw/mods/",
    "org/objectweb/asm/",
    "org/apache/logging/",
    "verification/",
)

with zipfile.ZipFile(path) as jar:
    names = set(jar.namelist())
    assert jar.namelist() == sorted(jar.namelist()), "JAR entries are not sorted"
    assert all(jar.getinfo(name).date_time == (1980, 1, 1, 0, 0, 0) for name in names), \
        "JAR entry timestamps are not normalized"
    missing = required_classes - names
    assert not missing, f"Missing classes: {sorted(missing)}"
    assert not any(name.startswith(forbidden_prefixes) for name in names), \
        "Upstream or verification classes must not be bundled"
    assert not any("TransformerVerification" in name for name in names), \
        "Verification code must not be bundled"
    assert not any(name.endswith((".jar", ".log", ".class.bytes")) for name in names), \
        "Development artifacts must not be bundled"

    addon_classes = [name for name in names if name.startswith(
        "io/github/gengyunmaster/demonshardspawnfix/") and name.endswith(".class")]
    assert set(addon_classes) == required_classes, f"Unexpected addon classes: {sorted(set(addon_classes) - required_classes)}"
    for name in addon_classes:
        data = jar.read(name)
        magic, _, major = struct.unpack(">IHH", data[:8])
        assert magic == 0xCAFEBABE and major == 52, f"Unexpected class version for {name}: {major}"

    with jar.open("mcmod.info") as source:
        metadata = json.load(source)[0]
    assert metadata["modid"] == "demonshardspawnfix"
    assert metadata["version"] == version
    assert metadata["license"] == "MIT"
    assert metadata["mcversion"] == "1.7.10"
    assert metadata["dependencies"] == ["Forge", "AWWayofTime", "MineFactoryReloaded"]
    assert jar.read("LICENSE").decode("utf-8").startswith(
        "MIT License\n\nCopyright (c) 2026 gengyunmaster\n")

    manifest_lines = jar.read("META-INF/MANIFEST.MF").decode("utf-8").replace("\r\n", "\n").splitlines()
    unfolded = []
    for line in manifest_lines:
        if line.startswith(" ") and unfolded:
            unfolded[-1] += line[1:]
        else:
            unfolded.append(line)
    manifest = "\n".join(unfolded) + "\n"
    assert "FMLCorePlugin: io.github.gengyunmaster.demonshardspawnfix.asm.DemonShardSpawnFixCorePlugin\n" in manifest
    assert "FMLCorePluginContainsFMLMod: true\n" in manifest
    assert "Implementation-Title: DemonShardSpawnFix\n" in manifest
    assert f"Implementation-Version: {version}\n" in manifest

print(f"Verified {os.path.basename(path)}")
PY

HOOK_JAVAP="$("$JAVA_HOME/bin/javap" -classpath "$JAR_PATH" -c -p io.github.gengyunmaster.demonshardspawnfix.hook.AutoSpawnerHook)"
if ! grep -F 'EntityLivingBase.func_70037_a' <<<"$HOOK_JAVAP" >/dev/null; then
    echo "The released hook does not reference SRG func_70037_a" >&2
    exit 1
fi

(
    cd "$ROOT_DIR/build/libs"
    sha256sum "DemonShardSpawnFix-$VERSION.jar" > SHA256SUMS.txt
)
