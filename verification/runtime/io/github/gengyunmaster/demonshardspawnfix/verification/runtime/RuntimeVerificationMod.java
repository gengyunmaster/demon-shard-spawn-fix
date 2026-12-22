package io.github.gengyunmaster.demonshardspawnfix.verification.runtime;

import WayofTime.alchemicalWizardry.common.demonVillage.demonHoard.demon.EntityMinorDemonGrunt;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.inventory.IInventory;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import powercrystals.minefactoryreloaded.setup.MFRThings;

@Mod(
        modid = "demonshardspawnfixverification",
        name = "Demon Shard Spawn Fix Runtime Verification",
        version = "1.0.0",
        dependencies = "required-after:demonshardspawnfix;"
                + "required-after:AWWayofTime;"
                + "required-after:MineFactoryReloaded"
)
public final class RuntimeVerificationMod {
    private static final Logger LOGGER = LogManager.getLogger("DemonShardSpawnFixVerification");
    private static final String GRUNT_PACKAGE =
            "WayofTime.alchemicalWizardry.common.demonVillage.demonHoard.demon.";

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        try {
            verify();
            LOGGER.info("Runtime Auto-Spawner verification passed");
            MinecraftServer.getServer().initiateShutdown();
        } catch (Exception failure) {
            throw new IllegalStateException("Runtime Auto-Spawner verification failed", failure);
        }
    }

    private static void verify() throws Exception {
        MinecraftServer server = MinecraftServer.getServer();
        WorldServer world = server.worldServerForDimension(0);
        Item netItem = MFRThings.safariNetItem;
        if (netItem == null) {
            throw new IllegalStateException("Reusable Safari Net item was not found");
        }

        Object spawner = newAutoSpawner(world);

        String[] classNames = {
                "EntityMinorDemonGrunt",
                "EntityMinorDemonGruntFire",
                "EntityMinorDemonGruntWind",
                "EntityMinorDemonGruntIce",
                "EntityMinorDemonGruntEarth",
                "EntityMinorDemonGruntGuardian",
                "EntityMinorDemonGruntGuardianFire",
                "EntityMinorDemonGruntGuardianWind",
                "EntityMinorDemonGruntGuardianIce",
                "EntityMinorDemonGruntGuardianEarth"
        };
        int checks = 0;
        for (String className : classNames) {
            Class<?> gruntClass = Class.forName(GRUNT_PACKAGE + className);
            for (boolean capturedState : new boolean[]{false, true}) {
                EntityMinorDemonGrunt source = (EntityMinorDemonGrunt) gruntClass
                        .getConstructor(World.class)
                        .newInstance(world);
                source.setDropCrystal(capturedState);
                Entity copy = prepareCopy(spawner, netItem, source, true);
                if (!(copy instanceof EntityMinorDemonGrunt)
                        || ((EntityMinorDemonGrunt) copy).getDoesDropCrystal() != capturedState) {
                    throw new IllegalStateException(className + " did not preserve " + capturedState);
                }
                checks++;
            }
        }

        EntityMinorDemonGrunt source = new EntityMinorDemonGrunt(world);
        source.setDropCrystal(false);
        Entity normalCopy = prepareCopy(spawner, netItem, source, false);
        if (!(normalCopy instanceof EntityMinorDemonGrunt)
                || !((EntityMinorDemonGrunt) normalCopy).getDoesDropCrystal()) {
            throw new IllegalStateException("Non-exact Auto-Spawner behavior was changed");
        }
        checks++;

        Entity exactCopy = prepareCopyWithoutState(spawner, netItem, source);
        if (!(exactCopy instanceof EntityMinorDemonGrunt)
                || !((EntityMinorDemonGrunt) exactCopy).getDoesDropCrystal()) {
            throw new IllegalStateException("Missing dropCrystal key did not retain the upstream default");
        }
        checks++;
        LOGGER.info("Verified " + checks + " Auto-Spawner runtime state transitions");
    }

    private static Entity prepareCopy(
            Object spawner,
            Item netItem,
            EntityMinorDemonGrunt source,
            boolean exact) throws Exception {
        NBTTagCompound tag = capturedTag(source);
        return prepareCopy(spawner, netItem, tag, exact);
    }

    private static Entity prepareCopyWithoutState(
            Object spawner,
            Item netItem,
            EntityMinorDemonGrunt source) throws Exception {
        NBTTagCompound tag = capturedTag(source);
        tag.removeTag("dropCrystal");
        return prepareCopy(spawner, netItem, tag, true);
    }

    private static NBTTagCompound capturedTag(EntityMinorDemonGrunt source) {
        NBTTagCompound tag = new NBTTagCompound();
        source.writeToNBT(tag);
        tag.setString("id", EntityList.getEntityString(source));
        return tag;
    }

    private static Entity prepareCopy(
            Object spawner,
            Item netItem,
            NBTTagCompound tag,
            boolean exact) throws Exception {
        Class<?> spawnerClass = spawner.getClass();
        spawnerClass.getMethod("setWorkDone", int.class).invoke(spawner, 0);
        spawnerClass.getMethod("setSpawnExact", boolean.class).invoke(spawner, exact);
        ItemStack net = new ItemStack(netItem);
        net.setTagCompound(tag);
        ((IInventory) spawner).setInventorySlotContents(0, net);
        Method activateMachine = spawnerClass.getDeclaredMethod("activateMachine");
        activateMachine.setAccessible(true);
        activateMachine.invoke(spawner);
        Field pendingEntity = spawnerClass.getDeclaredField("_spawn");
        pendingEntity.setAccessible(true);
        return (Entity) pendingEntity.get(spawner);
    }

    private static Object newAutoSpawner(WorldServer world) throws Exception {
        Class<?> spawnerClass = Class.forName(
                "powercrystals.minefactoryreloaded.tile.machine.TileEntityAutoSpawner");
        TileEntity spawner = (TileEntity) spawnerClass.newInstance();
        spawner.setWorldObj(world);
        spawner.xCoord = 0;
        spawner.yCoord = 100;
        spawner.zCoord = 0;
        return spawner;
    }
}
