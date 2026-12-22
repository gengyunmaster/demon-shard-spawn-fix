package io.github.gengyunmaster.demonshardspawnfix.verification.launch;

import java.io.File;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import net.minecraft.launchwrapper.ITweaker;
import net.minecraft.launchwrapper.LaunchClassLoader;

public final class VerificationTweaker implements ITweaker {
    @Override
    public void acceptOptions(List<String> args, File gameDir, File assetsDir, String profile) {
    }

    @Override
    public void injectIntoClassLoader(LaunchClassLoader classLoader) {
        try {
            Class<?> loaderClass = Class.forName("cpw.mods.fml.common.Loader", true, classLoader);
            Method injectData = loaderClass.getMethod("injectData", Object[].class);
            Object[] data = {
                    "7", "99", "4", "1614", "1.7.10", "12",
                    new File("."), Collections.emptyList()
            };
            injectData.invoke(null, new Object[]{data});
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Unable to initialize FML verification data", failure);
        }
    }

    @Override
    public String getLaunchTarget() {
        return "io.github.gengyunmaster.demonshardspawnfix.verification.TransformerVerification";
    }

    @Override
    public String[] getLaunchArguments() {
        return new String[0];
    }
}
