package io.github.gengyunmaster.demonshardspawnfix;

import cpw.mods.fml.common.Mod;

@Mod(
        modid = DemonShardSpawnFixMod.MOD_ID,
        name = "Demon Shard Spawn Fix",
        version = "1.0.0",
        acceptedMinecraftVersions = "[1.7.10]",
        dependencies = "required-after:Forge@[10.13.4.1614,);"
                + "required-after:AWWayofTime;"
                + "required-after:MineFactoryReloaded",
        useMetadata = true
)
public final class DemonShardSpawnFixMod {
    public static final String MOD_ID = "demonshardspawnfix";
}
