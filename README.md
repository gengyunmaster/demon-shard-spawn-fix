# Demon Shard Spawn Fix

Demon Shard Spawn Fix is a standalone Blood Magic–MineFactory Reloaded compatibility addon for Minecraft 1.7.10. It preserves the `dropCrystal` value stored in a reusable Safari Net when an MFR Auto-Spawner creates an exact copy of a supported Demon Grunt.

## Behavior

For all ten Demon Grunt, elemental Grunt, Grunt Guardian, and elemental Grunt Guardian classes:

- A captured `dropCrystal=false` remains `false` in Spawn Exact Copy mode, preserving Blood Magic's native Life Shard/Soul Shard drop eligibility.
- A captured `dropCrystal=true` remains `true`, preserving the native Demon Placer branch.
- The value comes from the individual Safari Net NBT, not from entity-origin heuristics or a class-wide drop policy.

Only Spawn Exact Copy mode is changed. Non-exact spawning, direct Safari Net release, natural portal spawning, drop probabilities, spawn costs, equipment handling, and upstream blacklists retain their upstream behavior. The addon does not create drops directly and adds no items, blocks, commands, GUI, configuration, or network protocol.

## Requirements

These versions are used for development and verification:

| Component | Version |
| --- | --- |
| Minecraft | 1.7.10 |
| Minecraft Forge | 10.13.4.1614 |
| Java runtime | Java 8 |
| Blood Magic | 1.4.6-LE, revision `e885b9c3feb5999c28ac5201c05ad16d8555df68` |
| MineFactory Reloaded | 1.7.10R2.8.2.2, revision `7f022ca8b34e07229fc030b9ba83bfd20c94cd0e` |
| CoFH Core | The version required by the selected MFR runtime build |

Other upstream builds require separate compatibility verification. Install the addon on both the client and dedicated server for normal modpack deployment.

## Installation

1. Install Java 8, Minecraft 1.7.10, and Forge 10.13.4.1614.
2. Install the matching Blood Magic, MFR, and CoFH Core versions.
3. Place `DemonShardSpawnFix-1.0.0.jar` in the `mods` directory.
4. Use a filled reusable Safari Net in an Auto-Spawner with Spawn Exact Copy enabled.

The JAR contains an FML loading plugin. Keep it in the `mods` directory and do not extract or relocate individual classes.

## Building from source

Install these toolchains:

- Temurin 8u514 for the addon and MFR reference build;
- Temurin 17.0.21.1 for the Blood Magic reference build.

Set `JAVA_HOME` to the JDK 8 installation and `BLOODMAGIC_JAVA_HOME` to the JDK 17 installation, then run:

```bash
./scripts/prepare-upstream.sh
./gradlew clean build
./scripts/verify-release.sh
```

The preparation script clones the exact upstream revisions into an ignored temporary work directory, applies only the recorded build-infrastructure adjustments, verifies manually downloaded dependencies, and creates:

```text
libs/BloodMagic-reference-dev.jar
libs/MineFactoryReloaded-reference-dev.jar
```

Valid development JARs are reused. Set `PREPARE_FORCE_REBUILD=1` to rebuild them, or `PREPARE_KEEP_SOURCES=1` to retain temporary upstream sources for build debugging. Revisions, artifact hashes, manual download hashes, and build JDK versions are recorded in `upstream.lock`.

Build outputs:

```text
build/libs/DemonShardSpawnFix-1.0.0.jar
build/libs/SHA256SUMS.txt
```

## Verification

Run the bytecode transformation checks:

```bash
./scripts/verify-transformer.sh
```

The verification harness transforms the pinned MFR class, checks both MCP and SRG method names, and rejects missing, duplicate, or unexpected call sites. It also invokes the runtime hook with both captured boolean values for all ten supported classes and checks missing-key behavior. Verification sources are separate from the release source set.

Run the complete two-directory reproducibility check:

```bash
./scripts/verify-reproducible.sh
```

The script validates both installable JARs, builds in different directories and time zones with the same locked inputs, and compares the artifacts byte for byte. Release checks also verify the coremod manifest, Java 8 class versions, metadata, absence of upstream classes, and SRG reobfuscation of the runtime hook.

See `DESIGN.md` for the strict behavior matrix, transformation boundary, runtime test procedure, and acceptance criteria.

## Continuous integration and releases

CI runs on every push and pull request. It prepares locked dependencies, verifies the transformer and reproducible build, and stores temporary artifacts. The Release workflow is manually triggered from `main`, requires a `MAJOR.MINOR.PATCH` version matching `build.gradle`, refuses to overwrite an existing release, and attaches the validated JAR and SHA-256 file.

## License

Copyright (c) 2026 gengyunmaster

This project is licensed under the [MIT License](LICENSE). Blood Magic, MFR, Forge, and CoFH Core are separate dependencies and are not included in the release JAR.
