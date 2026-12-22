package io.github.gengyunmaster.demonshardspawnfix.asm;

import cpw.mods.fml.relauncher.IFMLLoadingPlugin;
import java.util.Map;

@IFMLLoadingPlugin.MCVersion("1.7.10")
@IFMLLoadingPlugin.Name("DemonShardSpawnFix")
@IFMLLoadingPlugin.TransformerExclusions({
        "io.github.gengyunmaster.demonshardspawnfix.asm.",
        "io.github.gengyunmaster.demonshardspawnfix.hook."
})
public final class DemonShardSpawnFixCorePlugin implements IFMLLoadingPlugin {
    @Override
    public String[] getASMTransformerClass() {
        return new String[]{"io.github.gengyunmaster.demonshardspawnfix.asm.AutoSpawnerTransformer"};
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}
