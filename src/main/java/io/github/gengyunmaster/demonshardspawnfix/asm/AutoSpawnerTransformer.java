package io.github.gengyunmaster.demonshardspawnfix.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class AutoSpawnerTransformer implements IClassTransformer {
    private static final Logger LOGGER = LogManager.getLogger("DemonShardSpawnFix");
    private static final String TARGET_CLASS =
            "powercrystals.minefactoryreloaded.tile.machine.TileEntityAutoSpawner";
    private static final String TARGET_METHOD = "activateMachine";
    private static final String TARGET_METHOD_DESCRIPTOR = "()Z";
    private static final String ENTITY_LIVING_BASE = "net/minecraft/entity/EntityLivingBase";
    private static final String READ_METHOD_DESCRIPTOR = "(Lnet/minecraft/nbt/NBTTagCompound;)V";
    private static final String MCP_READ_METHOD = "readEntityFromNBT";
    private static final String SRG_READ_METHOD = "func_70037_a";
    private static final String HOOK_CLASS =
            "io/github/gengyunmaster/demonshardspawnfix/hook/AutoSpawnerHook";
    private static final String HOOK_METHOD = "readEntityFromNBTAndRestoreDropCrystal";
    private static final String HOOK_DESCRIPTOR =
            "(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/nbt/NBTTagCompound;)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET_CLASS.equals(transformedName)) {
            return basicClass;
        }

        ClassReader reader = new ClassReader(basicClass);
        ClassNode classNode = new ClassNode(Opcodes.ASM5);
        reader.accept(classNode, 0);
        MethodNode method = findTargetMethod(classNode);
        MethodInsnNode originalCall = findOriginalCall(method);
        MethodInsnNode hookCall = new MethodInsnNode(
                Opcodes.INVOKESTATIC, HOOK_CLASS, HOOK_METHOD, HOOK_DESCRIPTOR, false);
        method.instructions.set(originalCall, hookCall);

        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        classNode.accept(writer);
        LOGGER.info("Transformed MFR Auto-Spawner exact-copy NBT handling.");
        return writer.toByteArray();
    }

    private static MethodNode findTargetMethod(ClassNode classNode) {
        MethodNode match = null;
        for (MethodNode method : classNode.methods) {
            if (TARGET_METHOD.equals(method.name) && TARGET_METHOD_DESCRIPTOR.equals(method.desc)) {
                if (match != null) {
                    throw transformationFailure("multiple activateMachine()Z methods");
                }
                match = method;
            }
        }
        if (match == null) {
            throw transformationFailure("activateMachine()Z was not found");
        }
        return match;
    }

    private static MethodInsnNode findOriginalCall(MethodNode method) {
        MethodInsnNode match = null;
        for (AbstractInsnNode instruction : method.instructions.toArray()) {
            if (!(instruction instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) instruction;
            if (!READ_METHOD_DESCRIPTOR.equals(call.desc)
                    || !(MCP_READ_METHOD.equals(call.name) || SRG_READ_METHOD.equals(call.name))) {
                continue;
            }
            if (call.getOpcode() != Opcodes.INVOKEVIRTUAL || !ENTITY_LIVING_BASE.equals(call.owner)) {
                throw transformationFailure("unexpected original NBT reader invocation");
            }
            if (match != null) {
                throw transformationFailure("multiple original NBT reader invocations");
            }
            match = call;
        }
        if (match == null) {
            throw transformationFailure("original NBT reader invocation was not found");
        }
        return match;
    }

    private static IllegalStateException transformationFailure(String detail) {
        return new IllegalStateException("Cannot transform " + TARGET_CLASS + ": " + detail
                + "; expected " + MCP_READ_METHOD + "/" + SRG_READ_METHOD + READ_METHOD_DESCRIPTOR);
    }
}
