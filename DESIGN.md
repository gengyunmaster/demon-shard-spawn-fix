# Demon Shard Spawn Fix

## 1. Purpose

Demon Shard Spawn Fix is a standalone compatibility addon for Minecraft 1.7.10. It repairs one specific interaction between Blood Magic and MineFactory Reloaded (MFR): an MFR Auto-Spawner operating in **Spawn Exact Copy** mode must preserve the `dropCrystal` boolean stored in the input Safari Net.

The required behavior is deliberately strict:

- If a supported Demon Grunt has `dropCrystal=false` when it is captured, every exact copy created from that Safari Net must also have `dropCrystal=false`.
- If a supported Demon Grunt has `dropCrystal=true` when it is captured, every exact copy created from that Safari Net must also have `dropCrystal=true`.
- The addon must obtain this state from the captured NBT. It must not infer it from the entity class, portal coordinates, ownership, anger, dimension, nearby blocks, or drop history.
- The restoration applies only to MFR Auto-Spawner exact copies. Non-exact spawning retains its upstream behavior.

For the supported grunt family, `dropCrystal=false` enables Blood Magic's native Life Shard/Soul Shard drop branch. Preserving the boolean therefore preserves the captured entity's drop eligibility without reimplementing any drop logic.

The implementation uses a narrow coremod transformation because MFR's public spawn-handler callback does not expose the Safari Net NBT. A handler that unconditionally assigns `false` would violate the strict requirement and is not an acceptable fallback.

This document defines the runtime behavior, transformation boundary, project conventions, build process, verification plan, and release requirements for the first version.

## 2. Fixed reference environment

Development and the first release target the following source revisions. Other builds require a new compatibility review and runtime verification.

### 2.1 Game and toolchain

| Component | Reference value |
|---|---|
| Minecraft | 1.7.10 |
| Minecraft Forge | 10.13.4.1614 |
| MFR runtime library | CoFH Core 1.7.10R3.1.4-329 |
| Java runtime | Java 8 |
| Reproducible build JDK | Temurin 8u514, `javac 1.8.0_514` |
| Java bytecode | Class-file major version 52 |
| Gradle wrapper | 6.9.1 |
| ForgeGradle | `com.anatawa12.forge:ForgeGradle:1.2-1.0.12` |
| MCP environment | The 1.7.10 environment supplied by the pinned ForgeGradle setup |

An upstream project may require a different JDK for its own build. The addon's reproducible build JDK requirement does not require every upstream source tree to build with that same JDK. Upstream development JARs must instead be prepared by a documented, repeatable process and then locked for addon builds.

### 2.2 Blood Magic

| Property | Value |
|---|---|
| Repository | https://github.com/DrParadox7/BloodMagic |
| Branch used for investigation | `BM-Rework` |
| Revision | `e885b9c3feb5999c28ac5201c05ad16d8555df68` |
| Tag at that revision | `1.4.6-LE` |
| Mod ID | `AWWayofTime` |
| Root package | `WayofTime.alchemicalWizardry` |

Relevant upstream types and methods:

```text
WayofTime.alchemicalWizardry.common.IDemon
WayofTime.alchemicalWizardry.common.entity.mob.EntityDemon
WayofTime.alchemicalWizardry.common.demonVillage.demonHoard.DemonPacketMinorGrunt
WayofTime.alchemicalWizardry.common.demonVillage.demonHoard.demon.EntityMinorDemonGrunt
```

Relevant behavior is located in:

```text
EntityDemon.dropCrystal
EntityDemon.writeToNBT(NBTTagCompound)
EntityDemon.readFromNBT(NBTTagCompound)
EntityDemon.dropFewItems(boolean, int)
EntityMinorDemonGrunt.dropFewItems(boolean, int)
EntityMinorDemonGrunt.readEntityFromNBT(NBTTagCompound)
DemonPacketMinorGrunt.summonDemons(...)
```

### 2.3 MineFactory Reloaded

| Property | Value |
|---|---|
| Repository | https://github.com/DrParadox7/MineFactoryReloaded |
| Branch used for investigation | `1.7.10` |
| Revision | `7f022ca8b34e07229fc030b9ba83bfd20c94cd0e` |
| Build version | `1.7.10R2.8.2.2` |
| Mod ID | `MineFactoryReloaded` |
| Root package | `powercrystals.minefactoryreloaded` |

The transformation target is:

```text
powercrystals.minefactoryreloaded.tile.machine.TileEntityAutoSpawner
```

Relevant MFR behavior is located in:

```text
ItemSafariNet.captureEntity(...)
ItemSafariNet.releaseEntity(...)
ItemSafariNet.spawnCreature(...)
TileEntityAutoSpawner.activateMachine()
```

The addon does not register an `IMobSpawnHandler`; that API is considered during design analysis but does not provide the information required by this specification.

### 2.4 Project convention reference

The author's existing addon establishes the desired engineering style:

```text
Repository: https://github.com/gengyunmaster/minechem-oc-radiation-controller
Revision:   95fd593fccc1f2fcd17fd5a36940fed41d0869b0
```

Reusable conventions include small English-language source files, explicit imports, focused compatibility classes, pinned dependencies, Java 8 bytecode checks, reproducible JAR normalization, SHA-256 release checksums, CI validation, and manually controlled releases.

## 3. Upstream behavior that defines the fix

### 3.1 Meaning of `dropCrystal`

`EntityDemon` declares the field with this default:

```java
protected boolean dropCrystal = true;
```

`IDemon` exposes the public accessors:

```java
boolean getDoesDropCrystal();
void setDropCrystal(boolean crystal);
```

For `EntityMinorDemonGrunt` and its subclasses, the death-drop logic has two branches:

- `dropCrystal=false`: roll a Life Shard or Soul Shard stack using Blood Magic's native algorithm.
- `dropCrystal=true`: delegate to `EntityDemon.dropFewItems`, which creates the Demon Placer drop.

The addon must never create either item directly. Its only gameplay-state mutation is restoring the existing boolean on a newly prepared exact copy.

### 3.2 Supported entity family

The following ten classes inherit `EntityMinorDemonGrunt.dropFewItems` and are in scope:

| Class | Entity name |
|---|---|
| `EntityMinorDemonGrunt` | Demon Grunt |
| `EntityMinorDemonGruntFire` | Fire Demon Grunt |
| `EntityMinorDemonGruntWind` | Wind Demon Grunt |
| `EntityMinorDemonGruntIce` | Ice Demon Grunt |
| `EntityMinorDemonGruntEarth` | Earth Demon Grunt |
| `EntityMinorDemonGruntGuardian` | Demon Grunt Guardian |
| `EntityMinorDemonGruntGuardianFire` | Fire Demon Grunt Guardian |
| `EntityMinorDemonGruntGuardianWind` | Wind Demon Grunt Guardian |
| `EntityMinorDemonGruntGuardianIce` | Ice Demon Grunt Guardian |
| `EntityMinorDemonGruntGuardianEarth` | Earth Demon Grunt Guardian |

Every one of these classes is a subclass of `EntityMinorDemonGrunt`. The runtime hook can therefore use one `instanceof EntityMinorDemonGrunt` check. There is no exact-class registration map and no ten-entry handler list in the selected implementation.

Other `IDemon` implementations are outside the transformation's semantic scope.

### 3.3 Why portal grunts can drop shards

`DemonPacketMinorGrunt.summonDemons` creates the grunt, places it in the world, associates it with the portal, and calls:

```java
entity.setDropCrystal(false);
```

This explains why a naturally portal-spawned grunt can enter the shard branch. The addon does not reproduce portal spawning and does not call this packet logic.

### 3.4 Native drop probabilities

For an eligible grunt, Blood Magic performs one 60% stack-size roll per looting input level, including level zero, and then selects Life Shard or Soul Shard once for the whole stack.

With looting level zero:

| Outcome | Probability |
|---|---:|
| One Life Shard | 30% |
| One Soul Shard | 30% |
| Neither shard | 40% |

The expected Life Shard count per eligible player kill is:

```text
0.3 * (lootingLevel + 1)
```

These figures describe upstream behavior only. The addon contains no random-number generator, loot table, probability constant, item metadata, or looting calculation.

### 3.5 Safari Net capture preserves the state

`ItemSafariNet.captureEntity` invokes the entity's full `writeToNBT` method and stores the entity identifier in the resulting compound. `EntityDemon.writeToNBT` adds:

```java
tag.setBoolean("dropCrystal", this.getDoesDropCrystal());
```

Consequently, a Safari Net captured with the pinned Blood Magic and MFR versions contains an explicit `dropCrystal` boolean for a supported grunt.

The value at capture time is the authoritative input to this addon. Later guesses about how the entity originally entered the world are unnecessary.

### 3.6 Direct Safari Net release is a working control

The normal MFR release path invokes full `readFromNBT`. This reaches `EntityDemon.readFromNBT`, which reads the stored boolean and calls `setDropCrystal` with that value.

Direct release therefore provides an upstream control for both states:

- A net containing `false` releases a grunt with `false`.
- A net containing `true` releases a grunt with `true`.

The addon must not modify this path.

### 3.7 Exact Auto-Spawner creation loses the state

The exact-copy path in `TileEntityAutoSpawner.activateMachine` performs the following operations:

1. Obtain the filled Safari Net's `itemTag`.
2. Perform upstream entity and class checks.
3. Construct a fresh entity with `EntityList.createEntityByName`.
4. Copy `itemTag` into a local `tag` compound.
5. Invoke `spawnedLiving.readEntityFromNBT(tag)`.
6. Continue upstream equipment handling and spawn preparation.
7. Place and insert the entity into the world when the machine completes its work.

Blood Magic persists `dropCrystal` through the outer `writeToNBT/readFromNBT` pair, not the inner `writeEntityToNBT/readEntityFromNBT` pair. The fresh entity therefore retains its field initializer, `true`, after step 5, even if the compound contains `dropCrystal=false`.

The root cause is the mismatch between the NBT entry point used by MFR exact creation and the entry point customized by Blood Magic.

### 3.8 Non-exact creation has separate semantics

The non-exact path constructs a fresh entity and does not restore the captured compound as an exact copy. The requested addon must leave this path alone, including its default `dropCrystal` state and all upstream initialization.

A restored `false` value in non-exact mode would be a new gameplay behavior and is outside this specification.

### 3.9 Upstream Auto-Spawner checks remain upstream behavior

Blood Magic attempts to register demon names with MFR's Auto-Spawner blacklist using short strings such as `MinorDemonGrunt`. FML 1.7.10 registers mod entity identifiers in the form `AWWayofTime.MinorDemonGrunt`, while MFR compares the blacklist strings with the Safari Net's complete `id` value.

This naming difference is part of the pinned upstream environment. The addon must not add, remove, repair, or otherwise alter blacklist entries or class checks. If a different runtime refuses to create the test entity, record that runtime difference and review compatibility instead of silently changing upstream policy.

## 4. Binding behavior contract

### 4.1 Exact-copy truth table

For every supported grunt class, the following table is mandatory:

| Safari Net `dropCrystal` | Exact copy before world insertion | Player-kill behavior |
|---|---|---|
| `false` | `false` | Native Life Shard/Soul Shard branch remains eligible |
| `true` | `true` | Native Demon Placer branch remains selected |

The restored value must come from the specific Safari Net used by that Auto-Spawner operation. Two nets containing the same entity class but different boolean values must produce copies with different values.

### 4.2 Mode boundary

| Workflow | Required addon behavior |
|---|---|
| Auto-Spawner exact copy of a supported grunt | Restore the captured boolean |
| Auto-Spawner non-exact copy of a supported grunt | No addon state restoration |
| Direct Safari Net release | No addon involvement |
| Natural portal spawning | No addon involvement |
| Exact copy of an unsupported entity | No addon state change |
| Existing entity already present in a world | No retroactive modification |

### 4.3 Timing

The captured value must be restored after MFR's original `readEntityFromNBT` invocation and before MFR inserts the new entity into the world.

The original NBT read must execute exactly once. The hook must not replace it with full `readFromNBT`, because doing so would restore additional entity state that MFR's exact-copy implementation deliberately handles separately.

### 4.4 Missing NBT key

Current Blood Magic capture writes the key, but the hook must still check `capturedTag.hasKey("dropCrystal")` before restoring it.

If the key is absent:

- Call the original `readEntityFromNBT` exactly once.
- Do not call `setDropCrystal`.
- Preserve the state produced by upstream construction and NBT reading.
- Do not treat a missing key as an instruction to assign `false`.

### 4.5 No new gameplay policy

The addon does not decide which grunts deserve shards. It restores the decision already recorded in the Safari Net.

It must not change:

- Blood Magic drop branches other than restoring their existing selector;
- shard types, item IDs, metadata, stack sizes, or probabilities;
- player looting input;
- experience drops;
- Auto-Spawner resource costs or work timing;
- equipment drop chances;
- entity health, ownership, anger, portal coordinates, position, motion, persistence, or equipment;
- upstream entity blacklists, class blacklists, or spawn checks.

## 5. Scope

### 5.1 First-version goals

1. Deliver one standalone Minecraft 1.7.10 addon.
2. Preserve both captured boolean states in Auto-Spawner exact mode.
3. Cover all ten supported grunt classes.
4. Restore the state before world insertion.
5. Preserve MFR's original `readEntityFromNBT` behavior by invoking it exactly once.
6. Restrict the semantic change to the supported Blood Magic grunt family.
7. Leave non-exact Auto-Spawner behavior unchanged.
8. Use no new items, blocks, GUIs, commands, network packets, configuration GUI, or persistent world data.
9. Produce a universal Java 8 JAR that works in the production obfuscated runtime and on a dedicated server.
10. Provide repeatable dependency preparation, artifact validation, reproducible builds, CI, and release documentation.

### 5.2 Non-goals

The first version does not:

- force every exact-spawned grunt to drop shards;
- restore `dropCrystal` in non-exact mode;
- add shard recipes or new acquisition mechanics;
- modify other Blood Magic demon types;
- restore arbitrary NBT fields for MFR or other mods;
- build a general entity-copy compatibility framework;
- infer missing state from portal or entity heuristics;
- repair entities spawned before addon installation;
- maintain upstream forks or distribute modified upstream JARs;
- add a polling loop, entity scanner, scheduler, or per-tick event handler;
- provide runtime toggles for the strict behavior;
- support unknown upstream revisions without a compatibility review.

## 6. Selected implementation strategy

### 6.1 High-level design

The addon contains four runtime roles:

| Role | Responsibility |
|---|---|
| FML mod declaration | Mod identity, metadata, and required dependency declarations |
| FML loading plugin | Register the class transformer before MFR classes load |
| Class transformer | Replace one exact-path virtual invocation with a static hook invocation |
| Runtime hook | Invoke the original NBT reader once, then restore the captured boolean for supported grunts |

The patch exists only in memory during class loading. Upstream source trees and installed upstream JARs are not edited.

### 6.2 Why the MFR spawn-handler API is insufficient

`IMobSpawnHandler.onMobExactSpawn` receives only the new `EntityLivingBase`. It receives neither the Safari Net stack nor the copied NBT compound.

At callback time, the new grunt normally has the field initializer's value, `true`. Two nets that stored different values therefore become indistinguishable to the handler.

A handler-only implementation would have to choose an unconditional value or guess the original state. Both approaches violate the binding contract. The first version must not register such a handler.

### 6.3 Why an entity-join event is insufficient

A general entity-join event does not identify the Safari Net or expose its NBT. Restricting an event by class still would not distinguish exact Auto-Spawner creation from other ways of entering the world.

The event approach cannot provide the required provenance and is rejected.

### 6.4 Why full `readFromNBT` replacement is rejected

Replacing MFR's inner NBT read with full `readFromNBT` would restore much more than `dropCrystal`. It could alter identity, position, motion, riding state, or other vanilla and modded fields.

The selected wrapper calls the original inner reader and changes only the single required boolean afterward.

### 6.5 Why a narrow transformation is justified

The required source value exists in the local `tag` compound at the exact MFR call site. A one-call-site wrapper makes that value available without scanning entities or modifying broad upstream behavior.

The transformation is limited by class name, method name, method descriptor, invocation opcode, invocation descriptor, and development/SRG method name. Any unsupported shape must fail explicitly.

## 7. Coremod and class-transformation design

### 7.1 Runtime source layout

Use these classes or close equivalents with the same responsibilities:

```text
io.github.gengyunmaster.demonshardspawnfix.DemonShardSpawnFixMod
io.github.gengyunmaster.demonshardspawnfix.asm.DemonShardSpawnFixCorePlugin
io.github.gengyunmaster.demonshardspawnfix.asm.AutoSpawnerTransformer
io.github.gengyunmaster.demonshardspawnfix.hook.AutoSpawnerHook
```

No proxy classes are required.

### 7.2 Loading plugin

`DemonShardSpawnFixCorePlugin` implements `cpw.mods.fml.relauncher.IFMLLoadingPlugin`.

It must:

- be annotated with `@IFMLLoadingPlugin.MCVersion("1.7.10")`;
- have an explicit loading name;
- exclude its own ASM and hook packages from the transformation stack;
- return `AutoSpawnerTransformer` from `getASMTransformerClass()`;
- return `null` from `getModContainerClass()`, because the separate `@Mod` class supplies the ordinary mod container;
- return `null` from `getSetupClass()` and `getAccessTransformerClass()`;
- avoid Minecraft, Blood Magic, and MFR class loading during early setup.

The loading plugin and transformer must reference target classes as strings. They must not import or initialize the runtime hook merely to perform transformation.

### 7.3 JAR manifest

The release JAR manifest must contain:

```text
FMLCorePlugin: io.github.gengyunmaster.demonshardspawnfix.asm.DemonShardSpawnFixCorePlugin
FMLCorePluginContainsFMLMod: true
```

`FMLCorePluginContainsFMLMod=true` allows the same JAR to provide the loading plugin and the ordinary `@Mod` declaration.

Development launches must load the core plugin explicitly, normally with the FML core-plugin JVM property used by this Forge version. Production launches must load it from the manifest. Verification must not rely solely on a development-only JVM argument.

### 7.4 Transformer target

Use internal class and method identifiers:

```text
Class:           powercrystals/minefactoryreloaded/tile/machine/TileEntityAutoSpawner
Method:          activateMachine
Descriptor:      ()Z
Invocation:      INVOKEVIRTUAL
Expected owner:  net/minecraft/entity/EntityLivingBase
Invocation desc: (Lnet/minecraft/nbt/NBTTagCompound;)V
```

The target invocation has these names in the two required environments:

| Environment | Method name |
|---|---|
| MCP development | `readEntityFromNBT` |
| SRG production | `func_70037_a` |

`func_70020_e` denotes the outer `readFromNBT` path and must not be matched.

The transformer returns the original bytes for every non-target class. For the target class, it locates `activateMachine()Z` and requires exactly one compatible invocation candidate. Zero candidates, multiple candidates, an unexpected owner, or an unexpected opcode is a transformation failure.

### 7.5 Invocation-wrapper transformation

Replace the located virtual invocation with one static invocation:

```text
Owner:      io/github/gengyunmaster/demonshardspawnfix/hook/AutoSpawnerHook
Name:       readEntityFromNBTAndRestoreDropCrystal
Descriptor: (Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/nbt/NBTTagCompound;)V
Opcode:     INVOKESTATIC
```

The two arguments already present for the original virtual call are the new entity and MFR's local copy of the captured tag. The wrapper strategy therefore avoids hardcoded local-variable slot numbers.

The wrapper changes how the original call is reached, but not whether it runs: the hook's first operation is to invoke the original virtual method once on the same entity with the same tag.

Use the ASM version supplied by the pinned Forge/LaunchWrapper environment. Read and write the class without recomputing frames. `ClassWriter.COMPUTE_MAXS` is sufficient for this straight-line invocation replacement. Do not introduce new branches or exception handlers into the MFR method.

### 7.6 Runtime hook semantics

The hook is equivalent to:

```java
public static void readEntityFromNBTAndRestoreDropCrystal(
        EntityLivingBase entity,
        NBTTagCompound capturedTag) {
    entity.readEntityFromNBT(capturedTag);

    if (entity instanceof EntityMinorDemonGrunt
            && capturedTag.hasKey("dropCrystal")) {
        ((EntityMinorDemonGrunt) entity)
                .setDropCrystal(capturedTag.getBoolean("dropCrystal"));
    }
}
```

Required properties:

- The original reader is the first operation and executes exactly once.
- The original reader receives MFR's copied tag, not a newly constructed compound.
- The boolean is read from that same compound.
- Both `true` and `false` are passed through unchanged.
- The `instanceof` check includes all ten supported classes and excludes unrelated entities.
- The `hasKey` check prevents a missing value from becoming an implicit `false`.
- The hook does not catch and suppress exceptions from upstream code.
- The hook does not call full `readFromNBT`, spawn an entity, alter drops, or schedule work.

ForgeGradle must reobfuscate the hook's own call to `EntityLivingBase.readEntityFromNBT`. Release verification must inspect the reobfuscated hook and confirm that this call uses the correct production SRG name.

### 7.7 Why only exact mode is affected

The transformed invocation exists in MFR's `_spawnExact` branch. The non-exact branch does not invoke this wrapper and receives no additional event handler or spawn handler from the addon.

There must be no second injection point for normal creation and no entity-join fallback.

### 7.8 Transformation failure policy

For the pinned target class, failure to find the expected method or call site must raise a clear transformation exception naming:

- the target class;
- `activateMachine()Z`;
- the expected invocation names and descriptor;
- the number or nature of candidates found.

Do not log a warning and continue with an untransformed target class. That would allow the game to start while silently violating the hard requirement.

A missing MFR installation is handled by required-mod validation. An incompatible installed MFR shape must produce a visible compatibility failure.

Log one concise English message after successful transformation. Do not log every entity creation in production.

### 7.9 Threading and side safety

The transformer runs during class loading. The hook runs synchronously as part of MFR's existing server-side machine operation.

The runtime hook must not reference `net.minecraft.client.*`, create a thread, send a packet, access a client proxy, or mutate static collections. It needs no synchronization beyond MFR's existing execution model.

### 7.10 State and persistence

The addon stores no persistent state of its own. It does not modify the Safari Net, Auto-Spawner NBT, world data, or a custom entity-data map.

The restored field belongs to Blood Magic. After MFR inserts the entity, Blood Magic's existing world-save path persists it. Saving and reloading must preserve the restored value without another addon action.

## 8. Project identity and source conventions

### 8.1 Identifiers

```text
Display name:       Demon Shard Spawn Fix
Mod ID:             demonshardspawnfix
Root package:       io.github.gengyunmaster.demonshardspawnfix
Artifact base name: DemonShardSpawnFix
Initial version:    1.0.0
Release tag:        v1.0.0
```

### 8.2 Repository layout

```text
src/main/java/io/github/gengyunmaster/demonshardspawnfix/DemonShardSpawnFixMod.java
src/main/java/io/github/gengyunmaster/demonshardspawnfix/asm/DemonShardSpawnFixCorePlugin.java
src/main/java/io/github/gengyunmaster/demonshardspawnfix/asm/AutoSpawnerTransformer.java
src/main/java/io/github/gengyunmaster/demonshardspawnfix/hook/AutoSpawnerHook.java
src/main/resources/mcmod.info
verification/src/io/github/gengyunmaster/demonshardspawnfix/verification/TransformerVerification.java
verification/src/io/github/gengyunmaster/demonshardspawnfix/verification/launch/VerificationTweaker.java
verification/runtime/io/github/gengyunmaster/demonshardspawnfix/verification/runtime/RuntimeVerificationMod.java

scripts/prepare-upstream.sh
scripts/prepare-bloodmagic.sh
scripts/package-dev-jar.py
scripts/verify-transformer.sh
scripts/verify-release.sh
scripts/verify-reproducible.sh

.github/workflows/ci.yml
.github/workflows/release.yml

gradle/wrapper/gradle-wrapper.jar
gradle/wrapper/gradle-wrapper.properties
gradlew
gradlew.bat
build.gradle
settings.gradle
gradle.properties
upstream.lock
.gitignore
LICENSE
README.md
DESIGN.md
```

Generated development JARs belong under `libs/` and are ignored by version control. Build output, development runs, logs, and local upstream work directories must also be ignored.

### 8.3 Code style

Follow the author's reference project:

- All source code, identifiers, log messages, metadata, and documentation are in English.
- Use four-space indentation and explicit imports.
- Keep classes small and focused.
- Prefer `final` classes where inheritance is not needed.
- Keep Java comments out unless a non-obvious constraint cannot be expressed clearly in code.
- Retain concise build-script comments for non-obvious legacy ForgeGradle workarounds.
- Do not add speculative abstractions, registries, service locators, or configuration systems.
- Do not silence `RuntimeException` or `LinkageError` with broad catch blocks.

### 8.4 Mod declaration

The ordinary `@Mod` declaration should follow the reference project's pattern:

- `modid = DemonShardSpawnFixMod.MOD_ID`;
- display name `Demon Shard Spawn Fix`;
- version `1.0.0`, with metadata substitution enabled;
- `acceptedMinecraftVersions = "[1.7.10]"`;
- required-after dependencies on Forge, `AWWayofTime`, and `MineFactoryReloaded`.

No FML initialization event is needed for feature registration. The coremod manifest and loading plugin activate the transformation.

### 8.5 Metadata and logging

`mcmod.info` must state that the mod preserves the captured Blood Magic shard-drop state for MFR Auto-Spawner exact copies. It must not imply that every spawned grunt gains shard drops.

Normal startup should produce only concise loading and transformation messages. Development state assertions may log more detail, but per-spawn diagnostics must be removed or explicitly disabled before release.

## 9. Build design

### 9.1 Base Gradle configuration

Use the reference project's legacy ForgeGradle setup with the following addon-specific values:

```text
group:              io.github.gengyunmaster
version:            1.0.0
archivesBaseName:   DemonShardSpawnFix
Forge:              1.7.10-10.13.4.1614-1.7.10
source/target:      Java 8
run directory:      run
```

Retain the reference project's `reobf.methodCsv` correction for ForgeGradle `1.2-1.0.12`. This is required so mod code calling Minecraft methods is reobfuscated consistently.

Use UTF-8 for Java compilation and resources. Add the coremod manifest attributes to the main JAR task.

### 9.2 Compile-time upstream inputs

Use full development/deobfuscated JARs corresponding to the pinned revisions:

```text
libs/BloodMagic-reference-dev.jar
libs/MineFactoryReloaded-reference-dev.jar
```

The runtime hook directly needs Blood Magic types. The MFR development JAR is required for target validation and may also be placed on the compile classpath to keep all reference inputs explicit.

Do not use obfuscated production JARs as compile inputs unless complete remapping has been demonstrated. Do not bundle either development JAR or any of its classes in the addon.

The ASM and LaunchWrapper compile/runtime inputs must come from the pinned Forge toolchain. Do not shade a second ASM implementation.

### 9.3 Dependency preparation

`scripts/prepare-upstream.sh` must provide a repeatable path from a clean checkout to the two reference development JARs.

It must:

1. Require complete JDK installations and report invalid Java homes clearly.
2. Clone the pinned upstream repositories into a temporary or ignored work directory.
3. Check out full commit hashes and verify `git rev-parse HEAD`.
4. Apply only explicit, reviewable build-infrastructure adjustments needed to resolve legacy dependencies.
5. Record those adjustments in the script or tracked patch inputs.
6. Build the upstream projects with their own documented build requirements or fetch exact trusted development artifacts.
7. Verify all manually downloaded dependencies with committed SHA-256 values.
8. Create the two documented files under `libs/`.
9. Validate required classes and public method signatures with `jar` and `javap`.
10. Verify the resulting development JAR hashes against `upstream.lock` before a locked build uses them.
11. Reuse valid cached outputs and provide an explicit force-rebuild option.

The preparation script is complete only when these operations are concrete and runnable. Ad hoc instructions to locate unspecified JARs are not an acceptable release process.

### 9.4 Dependency lock

Track an `upstream.lock` file containing:

- both repository URLs and full revisions;
- the expected development JAR SHA-256 values;
- manually downloaded build dependency URLs and SHA-256 values;
- any upstream build-only patch identifiers;
- the JDK or artifact provenance needed to interpret those hashes.

The final addon reproducibility check uses the same locked development JARs for both builds. Rebuilding an upstream development JAR with a different toolchain must trigger lock review rather than silently changing the addon's compile inputs.

### 9.5 Resource processing

`processResources` must:

- substitute the project version in `mcmod.info`;
- include the addon's `LICENSE` at the JAR root;
- avoid bundling development runtime files, upstream sources, or test assets.

No language files are required because the addon adds no items, blocks, commands, or in-game GUI text.

### 9.6 Reproducible JAR normalization

Reuse the reference project's normalization approach:

- deterministic JAR entry order;
- fixed UTC timestamps;
- no nonessential variable metadata;
- stable manifest values;
- normalization after ForgeGradle reobfuscation.

`assemble` must depend on the normalization task so every installable JAR receives the same treatment.

## 10. Verification tooling

### 10.1 Transformer verification

`scripts/verify-transformer.sh` should validate the compiled transformer against the pinned MFR development class, using the same ASM runtime as the addon.

At minimum, verify:

- the target class and `activateMachine()Z` are found;
- exactly one original invocation is selected;
- the transformed class contains exactly one invocation of the addon wrapper;
- no second MFR method is modified;
- the non-target class path returns unchanged bytes;
- a missing or duplicated target call produces a failure in the development verification harness;
- the compiled runtime hook references the expected MCP method before reobfuscation;
- the development hook test restores captured `false` and `true` values independently of the constructor state;
- the development hook test leaves the existing state unchanged when the NBT key is absent;
- the development hook test invokes the original reader exactly once with the supplied tag;
- the development hook test covers both captured values for all ten supported concrete grunt classes;
- the released hook references `func_70037_a` after reobfuscation.

Verification code and temporary transformed classes must not enter the release JAR.

### 10.2 Release artifact verification

`scripts/verify-release.sh` must inspect the actual installable JAR and require:

- the mod declaration, loading plugin, transformer, and runtime hook classes;
- class-file major version 52 for every addon class;
- the exact `FMLCorePlugin` manifest class name;
- `FMLCorePluginContainsFMLMod=true`;
- correct mod ID, version, Minecraft version, license, and dependencies in `mcmod.info`;
- sorted entries and normalized timestamps;
- a root `LICENSE` file;
- the artifact name `DemonShardSpawnFix-<version>.jar`;
- no upstream, Forge, Minecraft, LaunchWrapper, or bundled ASM classes;
- no development JARs, verification harnesses, worlds, logs, or transformed upstream class dumps.

Generate `SHA256SUMS.txt` beside the installable JAR.

### 10.3 Reproducibility verification

`scripts/verify-reproducible.sh` must:

1. Prepare and validate locked upstream inputs.
2. Build and validate the addon in the primary directory.
3. copy the source without build output or local repository metadata into a second directory;
4. use the same locked JDK, wrapper, ForgeGradle, and development JARs;
5. build in a different time zone;
6. validate the second artifact;
7. compare the two installable JARs byte for byte;
8. print their shared SHA-256 only after equality succeeds.

A matching version number alone is not evidence of reproducibility.

## 11. Runtime verification plan

### 11.1 Test-state preparation

Tests must create supported source grunts with both boolean values deterministically.

Recommended controls:

- Use a natural portal grunt for a normal `false` source.
- Use a development-only entity creator or state setter for a controlled `true` source.
- Capture each source with a reusable Safari Net.
- Inspect each net and confirm that it contains the intended `dropCrystal` value before starting the Auto-Spawner.

The development helper must not be included in the release JAR. Do not rely on random drops to determine the original boolean.

### 11.2 Baseline without the addon

For one `false` source and one `true` source:

1. Capture the source and inspect the net.
2. Enable Spawn Exact Copy.
3. Create a copy without the addon.
4. Inspect the copy before player death.
5. Confirm that the pinned upstream build leaves the copy at the constructor default, `true`, after the inner NBT read.

This establishes the defect independently of drop luck.

Also verify the direct-release controls so that the captured NBT itself is known to be valid.

### 11.3 Strict `false` restoration

With the addon installed:

1. Insert a net containing `dropCrystal=false`.
2. Enable exact mode.
3. Confirm that MFR's original inner NBT read executes once.
4. Confirm that the prepared grunt has `getDoesDropCrystal() == false` before world insertion.
5. Kill copies as a player and observe both Life Shards and Soul Shards over a sufficient sample.
6. Confirm that the addon itself does not add an item or call a drop method.

For no-looting player kills, a statistical sample should be consistent with 30% Life Shard, 30% Soul Shard, and 40% no-shard outcomes. The deterministic state assertion is the primary test; statistics only guard against accidental changes to upstream drop logic.

Repeat with a looting weapon and confirm that looting affects stack-size rolls without changing the one-time Life-versus-Soul selection.

### 11.4 Strict `true` restoration

Repeat the exact-copy procedure with a net containing `dropCrystal=true`.

Verify:

- the prepared grunt has `getDoesDropCrystal() == true`;
- the value is not overwritten to `false` by any addon component;
- player kills retain Blood Magic's Demon Placer branch;
- Life Shard and Soul Shard drops are not introduced by the addon.

This test is mandatory. A suite covering only the `false` source does not test strict restoration.

### 11.5 Same class, different captured states

Use two nets containing the same concrete grunt class, one with each boolean value. Run them through the same Auto-Spawner setup under exact mode.

The resulting copies must differ only according to the captured state relevant to this test. This proves that the implementation reads per-net data rather than applying a class-wide policy.

### 11.6 All ten classes

For every class in Section 3.2:

- prepare a `false` source net and verify an exact copy is `false`;
- prepare a `true` source net and verify an exact copy is `true`;
- verify the `instanceof EntityMinorDemonGrunt` check accepts the class;
- verify no class-specific transformation or registration is needed.

Use development entity creation where natural capture is impractical. At least the base Demon Grunt must also pass the complete natural-capture workflow.

### 11.7 Non-exact regression

Using both kinds of filled nets:

1. Disable Spawn Exact Copy.
2. Create entities through the ordinary MFR path.
3. Confirm that the addon wrapper is not invoked.
4. Confirm that the prepared entities retain upstream non-exact `dropCrystal` behavior.
5. Confirm that no spawn handler or entity-join event restores the captured value indirectly.

The expected result is upstream behavior, including the constructor default where applicable.

### 11.8 Direct-release and natural-spawn regressions

Without using Auto-Spawner exact creation:

- direct release of a `false` net still restores `false` through MFR and Blood Magic;
- direct release of a `true` net still restores `true`;
- natural portal grunts still receive their state from Blood Magic's portal code;
- existing entities are not scanned or retroactively changed.

### 11.9 Missing-key behavior

Create a development-only test compound that lacks `dropCrystal` and reaches the wrapper.

Verify:

- the original inner NBT reader still runs once;
- `setDropCrystal` is not called by the addon;
- no implicit `false` value is introduced;
- the operation does not create addon log spam or persistent state.

This is a robustness test; current Blood Magic capture is expected to write the key.

### 11.10 Unsupported entities

Exercise exact creation for an unrelated `IDemon` implementation and an ordinary non-Blood-Magic entity where upstream permits it.

The original NBT reader must run normally, and the addon must not call `setDropCrystal` or otherwise alter the unsupported entity.

### 11.11 Save, reload, and repeated operation

Verify:

- a `false` exact copy remains `false` after world save and reload;
- a `true` exact copy remains `true` after world save and reload;
- repeated Auto-Spawner operations restore the value from the current input net each time;
- switching between nets with different values does not reuse cached addon state;
- chunk unloading and reloading create no duplicate hooks or persistent addon data;
- removing the addon does not corrupt existing worlds or entities.

### 11.12 Production transformation

Test the reobfuscated installable JAR in a normal Forge installation, outside the development classpath.

Confirm from logs and behavior that:

- the manifest loads the core plugin;
- the transformer recognizes `func_70037_a` in the production MFR class;
- the target transforms exactly once;
- the hook's own original-reader call is correctly reobfuscated;
- both captured states are preserved in exact mode;
- no development JVM property is required by the shipped artifact.

### 11.13 Dedicated server

Run the complete base-grunt workflow on a dedicated server with the installable JAR:

- capture or load both source-state nets;
- create exact copies;
- verify both restored states;
- perform player kills and verify the corresponding native drop branches;
- verify non-exact behavior remains unchanged;
- check for class-loading, side-only, transformation, and networking errors.

The universal JAR must not require a client proxy or custom network channel.

For an automated runtime check, build with `-PruntimeVerification`. This adds the development-only `RuntimeVerificationMod` to that verification artifact. On a dedicated server it uses real captured Safari Net tags and a reflection-based test harness to stop at MFR's cached-entity preparation stage before fluid consumption or world insertion. It verifies both captured values for all ten classes, non-exact behavior, and missing-key behavior through the real transformed `activateMachine()` path, then shuts down the server on success. Reflection is confined to this verification source; production code does not use it. The normal build excludes this source directory, and the runtime-verification artifact must not be published.

## 12. Acceptance criteria

The first release is complete only when all of the following are true:

1. The project builds for Minecraft 1.7.10 and Forge 10.13.4.1614 with Java 8 bytecode.
2. The delivered JAR is a standalone addon and does not edit installed upstream files.
3. The transformation is limited to the documented MFR exact-path invocation.
4. The original `readEntityFromNBT` executes exactly once for each transformed operation.
5. For every supported grunt, a captured `false` produces an exact copy with `false`.
6. For every supported grunt, a captured `true` produces an exact copy with `true`.
7. The restored value comes from the input net's NBT, with no origin heuristic or class-wide forced value.
8. The missing-key path leaves the upstream state untouched.
9. Non-exact Auto-Spawner behavior is unchanged.
10. Direct Safari Net release and natural portal spawning are unchanged.
11. Unsupported entities receive no addon state mutation.
12. Blood Magic's drop probabilities, looting behavior, and item creation remain upstream code.
13. MFR's costs, timing, equipment handling, spawn checks, and blacklists remain unchanged.
14. The addon adds no persistent state, network protocol, item, block, command, or GUI.
15. Existing entities are not retroactively modified.
16. The production obfuscated runtime and dedicated server pass the strict two-state workflow.
17. The release JAR has the required coremod manifest, metadata, license, and Java 8 classes.
18. The JAR contains no upstream classes or verification artifacts.
19. Two clean builds with locked inputs produce byte-identical JARs and a verified SHA-256 checksum.
20. README and release notes accurately describe the exact-mode-only, strict two-state behavior.

## 13. Implementation sequence

### Milestone 1: Lock and reproduce the environment

- Confirm the actual target runtime versions against Section 2.
- Implement concrete upstream preparation and lock inputs.
- Verify the required Blood Magic and MFR classes and signatures.
- Reproduce the exact-copy state loss without the addon.
- Record the non-exact and direct-release controls.

### Milestone 2: Empty coremod and mod container

- Create the legacy ForgeGradle project and wrapper.
- Add the `@Mod` declaration and metadata.
- Add the loading plugin and manifest without a transformer.
- Verify development and production core-plugin loading.
- Verify required dependency failures and dedicated-server startup.

### Milestone 3: Narrow transformation

- Implement target matching for MCP and SRG names.
- Implement the invocation-wrapper replacement and fail-fast checks.
- Add transformer bytecode verification.
- Test the production MFR class shape before adding gameplay behavior.

### Milestone 4: Strict runtime restoration

- Implement the runtime hook with the original call first.
- Add the supported-family and `hasKey` checks.
- Verify both boolean values on the base grunt.
- Verify that no spawn handler or secondary state mutation exists.

### Milestone 5: Full behavior matrix

- Test all ten classes with both source states.
- Test same-class nets with opposite values.
- Test non-exact, direct-release, natural-spawn, missing-key, unsupported-entity, and reload controls.
- Run the complete production and dedicated-server scenarios.

### Milestone 6: Release engineering

- Remove temporary per-spawn diagnostics and development helpers from the artifact.
- Complete transformer, release, and reproducibility scripts.
- Configure CI and the manual release workflow.
- Validate the exact JAR intended for publication.
- Finalize README, release notes, license, and SHA-256 output.

## 14. Continuous integration and releases

CI runs on every push and pull request. It should use Temurin 8u514, cache Gradle and locked upstream inputs, prepare dependencies, verify the transformer, run the two-directory reproducibility check, and upload the validated JAR and checksum as temporary artifacts.

The release workflow is manual from the main branch, following the reference project:

- require `MAJOR.MINOR.PATCH` input;
- require the input to match the project version;
- refuse to overwrite an existing tag or GitHub Release;
- run the complete locked build and verification process;
- create `vX.Y.Z` from the verified commit;
- attach only the installable JAR and `SHA256SUMS.txt`;
- generate notes without replacing the manually documented compatibility summary.

No personal access token is required when the built-in GitHub token is sufficient.

## 15. Maintenance and compatibility updates

When Blood Magic changes, compare at least:

```text
EntityDemon.dropCrystal default
IDemon accessor signatures
EntityDemon.writeToNBT/readFromNBT
EntityMinorDemonGrunt.readEntityFromNBT
EntityMinorDemonGrunt.dropFewItems
The supported class hierarchy
DemonPacketMinorGrunt.summonDemons
AWWayofTime mod ID
```

When MFR changes, compare at least:

```text
ItemSafariNet.captureEntity
ItemSafariNet direct-release NBT path
TileEntityAutoSpawner.activateMachine descriptor
Exact-mode copied-tag construction
readEntityFromNBT invocation owner, name, and descriptor
Relative order of NBT reading and world insertion
MineFactoryReloaded mod ID
```

When Forge or MCP mappings change, review both the target SRG name and reobfuscation of the hook's own original-reader call. Do not assume that a development-only transformation proves production compatibility.

If MFR later exposes the captured tag through a supported public callback, evaluate replacing the coremod with that API. Removal requires the same two-state, ten-class, production, and server tests.

If Blood Magic later restores `dropCrystal` through the inner NBT reader, test whether the wrapper is redundant. Do not remove the fix based on source inspection alone.

An unsupported target shape must stop the compatibility claim. Do not respond by broadening the transformer to scan arbitrary methods or by restoring the old unconditional-`false` handler.

## 16. Licensing and distribution

The addon's original source may use the author's MIT license, matching the reference project. Include the license in the repository and at the release JAR root.

Blood Magic and MFR remain separate dependencies. Their source, assets, and implementation code must not be redistributed inside the addon. Review upstream terms before copying any material beyond short source references in documentation.

The release must contain only addon classes, addon metadata/resources, the manifest, and the license. Distribute the JAR, checksum, source repository, and documentation. State the tested upstream revisions and the exact-mode-only strict behavior prominently in release notes.
