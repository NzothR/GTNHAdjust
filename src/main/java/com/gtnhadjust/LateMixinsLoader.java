package com.gtnhadjust;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.relauncher.FMLLaunchHandler;

@LateMixin
public class LateMixinsLoader implements ILateMixinLoader {

    @Override
    public String getMixinConfig() {
        return "mixins.gtnhadjust.late.json";
    }

    /** Selects the common hooks and physical-client hooks before their targets load. */
    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        List<String> mixins = new ArrayList<>();
        boolean client = FMLLaunchHandler.side()
            .isClient();
        if (questAeEnabled()) {
            mixins.add("quest.TaskRetrievalMixin");
            if (client) mixins.add("quest.QuestScreenMixin");
        }
        if (client && loadedMods.contains("gtnrlib")
            && loadedMods.contains("ysmu")
            && hasVersion("gtnrlib", "0.1.39")
            && hasVersion("ysmu", "3.1")
            && FeatureConfig.enabled("ysmuAnimatedArms", true)) {
            mixins.add("animation.YsmuHandTransformMixin");
            mixins.add("animation.GtnrAnimatedArmMixin");
        }
        return mixins;
    }

    /** Shares the quest feature's compatibility and startup checks with packet registration. */
    static boolean questAeEnabled() {
        return hasVersion("betterquesting", "3.8.94-GTNH") && hasVersion("appliedenergistics2", "rv3-beta-1104-GTNH")
            && Loader.isModLoaded("bq_standard")
            && Loader.isModLoaded("gregtech")
            && FeatureConfig.enabled("questAeRetrieval", true);
    }

    private static boolean hasVersion(String modId, String version) {
        ModContainer mod = Loader.instance()
            .getIndexedModList()
            .get(modId);
        return mod != null && version.equals(mod.getVersion());
    }
}
