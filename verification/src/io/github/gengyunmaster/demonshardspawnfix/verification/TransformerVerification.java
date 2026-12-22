package io.github.gengyunmaster.demonshardspawnfix.verification;

import io.github.gengyunmaster.demonshardspawnfix.asm.AutoSpawnerTransformer;
import io.github.gengyunmaster.demonshardspawnfix.hook.AutoSpawnerHook;
import WayofTime.alchemicalWizardry.common.demonVillage.demonHoard.demon.EntityMinorDemonGrunt;
import WayofTime.alchemicalWizardry.common.entity.mob.EntityDemon;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class TransformerVerification {
    private static final String TARGET_CLASS =
            "powercrystals.minefactoryreloaded.tile.machine.TileEntityAutoSpawner";
    private static final String TARGET_RESOURCE =
            "powercrystals/minefactoryreloaded/tile/machine/TileEntityAutoSpawner.class";
    private static final String READ_DESCRIPTOR = "(Lnet/minecraft/nbt/NBTTagCompound;)V";
    private static final String HOOK_METHOD = "readEntityFromNBTAndRestoreDropCrystal";
    private static final String HOOK_DESCRIPTOR =
            "(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/nbt/NBTTagCompound;)V";

    private TransformerVerification() {
    }

    public static void main(String[] args) throws Exception {
        byte[] original = readTargetClass();
        AutoSpawnerTransformer transformer = new AutoSpawnerTransformer();

        if (transformer.transform("example.Unchanged", "example.Unchanged", original) != original) {
            throw new AssertionError("Non-target class bytes were replaced");
        }
        if (transformer.transform(TARGET_CLASS, TARGET_CLASS, null) != null) {
            throw new AssertionError("Null input did not return null");
        }

        verifyHook(transformer.transform(TARGET_CLASS, TARGET_CLASS, original));
        verifyHook(transformer.transform(
                TARGET_CLASS,
                TARGET_CLASS,
                mutate(original, new Mutation() {
                    @Override
                    public void apply(ClassNode classNode) {
                        findOriginalCall(classNode).name = "func_70037_a";
                    }
                })));

        expectFailure(mutate(original, new Mutation() {
            @Override
            public void apply(ClassNode classNode) {
                classNode.methods.remove(findTargetMethod(classNode));
            }
        }));
        expectFailure(mutate(original, new Mutation() {
            @Override
            public void apply(ClassNode classNode) {
                MethodInsnNode call = findOriginalCall(classNode);
                findTargetMethod(classNode).instructions.insert(new MethodInsnNode(
                        call.getOpcode(), call.owner, call.name, call.desc, false));
            }
        }));
        expectFailure(mutate(original, new Mutation() {
            @Override
            public void apply(ClassNode classNode) {
                findOriginalCall(classNode).owner = "net/minecraft/entity/Entity";
            }
        }));

        System.out.println("Transformer verification passed");
        verifyStateRestoration();
        System.out.println("Hook state verification passed");
        verifySupportedFamily();
        System.out.println("Supported family verification passed");
    }

    private static void verifySupportedFamily() throws Exception {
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
        String packageName = "WayofTime.alchemicalWizardry.common.demonVillage.demonHoard.demon.";
        for (String className : classNames) {
            Class<?> gruntClass = Class.forName(packageName + className);
            if (!EntityMinorDemonGrunt.class.isAssignableFrom(gruntClass)) {
                throw new AssertionError(className + " is outside the supported grunt hierarchy");
            }
            for (boolean capturedState : new boolean[]{false, true}) {
                EntityMinorDemonGrunt grunt = (EntityMinorDemonGrunt) gruntClass
                        .getConstructor(World.class)
                        .newInstance(new Object[]{null});
                grunt.setDropCrystal(!capturedState);
                NBTTagCompound tag = new NBTTagCompound();
                tag.setBoolean("dropCrystal", capturedState);
                AutoSpawnerHook.readEntityFromNBTAndRestoreDropCrystal(grunt, tag);
                if (grunt.getDoesDropCrystal() != capturedState) {
                    throw new AssertionError(className + " did not preserve " + capturedState);
                }
            }
        }
    }

    private static void verifyStateRestoration() {
        verifyState(true, false, false);
        verifyState(false, true, true);
        verifyState(false, null, false);
        verifyState(true, null, true);
        verifyUnsupportedDemon();
    }

    private static void verifyUnsupportedDemon() {
        TestOtherDemon demon = new TestOtherDemon();
        demon.setDropCrystal(false);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("dropCrystal", true);
        AutoSpawnerHook.readEntityFromNBTAndRestoreDropCrystal(demon, tag);
        if (demon.readCount != 1 || demon.readTag != tag) {
            throw new AssertionError("Unsupported entity did not run its original NBT reader");
        }
        if (demon.getDoesDropCrystal()) {
            throw new AssertionError("Unsupported IDemon state was modified");
        }
    }

    private static void verifyState(boolean initialState, Boolean capturedState, boolean expectedState) {
        TestGrunt grunt = new TestGrunt();
        grunt.setDropCrystal(initialState);
        NBTTagCompound tag = new NBTTagCompound();
        if (capturedState != null) {
            tag.setBoolean("dropCrystal", capturedState.booleanValue());
        }

        AutoSpawnerHook.readEntityFromNBTAndRestoreDropCrystal(grunt, tag);
        if (grunt.readCount != 1 || grunt.readTag != tag) {
            throw new AssertionError("Original NBT reader did not run exactly once with the copied tag");
        }
        if (grunt.getDoesDropCrystal() != expectedState) {
            throw new AssertionError("Unexpected restored state: " + grunt.getDoesDropCrystal()
                    + ", expected " + expectedState);
        }
    }

    private static byte[] readTargetClass() throws IOException {
        InputStream input = TransformerVerification.class.getClassLoader().getResourceAsStream(TARGET_RESOURCE);
        if (input == null) {
            throw new IOException("Missing " + TARGET_RESOURCE);
        }
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        } finally {
            input.close();
        }
    }

    private static byte[] mutate(byte[] original, Mutation mutation) {
        ClassNode classNode = readClass(original);
        mutation.apply(classNode);
        ClassWriter writer = new ClassWriter(0);
        classNode.accept(writer);
        return writer.toByteArray();
    }

    private static ClassNode readClass(byte[] bytes) {
        ClassNode classNode = new ClassNode(Opcodes.ASM5);
        new ClassReader(bytes).accept(classNode, 0);
        return classNode;
    }

    private static MethodNode findTargetMethod(ClassNode classNode) {
        for (MethodNode method : classNode.methods) {
            if ("activateMachine".equals(method.name) && "()Z".equals(method.desc)) {
                return method;
            }
        }
        throw new AssertionError("Verification target method is missing");
    }

    private static MethodInsnNode findOriginalCall(ClassNode classNode) {
        for (AbstractInsnNode instruction : findTargetMethod(classNode).instructions.toArray()) {
            if (instruction instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) instruction;
                if ("readEntityFromNBT".equals(call.name) && READ_DESCRIPTOR.equals(call.desc)) {
                    return call;
                }
            }
        }
        throw new AssertionError("Verification target invocation is missing");
    }

    private static void verifyHook(byte[] transformed) {
        ClassNode classNode = readClass(transformed);
        int hookCount = 0;
        for (MethodNode method : classNode.methods) {
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (!(instruction instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) instruction;
                if (HOOK_METHOD.equals(call.name) && HOOK_DESCRIPTOR.equals(call.desc)) {
                    if (call.getOpcode() != Opcodes.INVOKESTATIC || !"activateMachine".equals(method.name)) {
                        throw new AssertionError("Hook invocation has the wrong opcode or location");
                    }
                    hookCount++;
                }
                if (method == findTargetMethod(classNode)
                        && ("readEntityFromNBT".equals(call.name) || "func_70037_a".equals(call.name))
                        && READ_DESCRIPTOR.equals(call.desc)) {
                    throw new AssertionError("Original invocation remains in the target method");
                }
            }
        }
        if (hookCount != 1) {
            throw new AssertionError("Expected one hook invocation, found " + hookCount);
        }
    }

    private static void expectFailure(byte[] bytes) {
        try {
            new AutoSpawnerTransformer().transform(TARGET_CLASS, TARGET_CLASS, bytes);
            throw new AssertionError("Malformed target was accepted");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains(TARGET_CLASS)) {
                throw new AssertionError("Transformation failure lacks target details", expected);
            }
        }
    }

    private static final class TestOtherDemon extends EntityDemon {
        private int readCount;
        private NBTTagCompound readTag;

        private TestOtherDemon() {
            super(null, "verification");
        }

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {
            readCount++;
            readTag = tag;
        }
    }

    private static final class TestGrunt extends EntityMinorDemonGrunt {
        private int readCount;
        private NBTTagCompound readTag;

        private TestGrunt() {
            super(null);
        }

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {
            readCount++;
            readTag = tag;
        }
    }

    private interface Mutation {
        void apply(ClassNode classNode);
    }
}
