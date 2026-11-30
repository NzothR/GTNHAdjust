package com.gtnhadjust;

import com.gtnhadjust.quest.QuestAeNetwork;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

@Mod(modid = "gtnhadjust", name = "GTNH Adjust", version = Tags.VERSION, acceptableRemoteVersions = "*")
public class GTNHAdjust {

    /** Registers the quest packet on instances with the matching task Mixin enabled. */
    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        if (LateMixinsLoader.questAeEnabled()) QuestAeNetwork.init(FeatureConfig.enabled("questAeDebug", false));
    }
}
