package io.github.gengyunmaster.demonshardspawnfix.hook;

import WayofTime.alchemicalWizardry.common.demonVillage.demonHoard.demon.EntityMinorDemonGrunt;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.NBTTagCompound;

public final class AutoSpawnerHook {
    private AutoSpawnerHook() {
    }

    public static void readEntityFromNBTAndRestoreDropCrystal(
            EntityLivingBase entity,
            NBTTagCompound capturedTag) {
        entity.readEntityFromNBT(capturedTag);

        if (entity instanceof EntityMinorDemonGrunt && capturedTag.hasKey("dropCrystal")) {
            ((EntityMinorDemonGrunt) entity).setDropCrystal(capturedTag.getBoolean("dropCrystal"));
        }
    }
}
