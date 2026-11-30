package com.gtnhadjust;

import net.minecraftforge.common.MinecraftForge;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.gtnhadjust.compat.GtnrToolPatterns;
import com.gtnhadjust.quest.QuestAeNetwork;
import com.gtnhadjust.terminal.TerminalNotifications;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

@Mod(modid = "gtnhadjust", name = "GTNH Adjust", version = Tags.VERSION, acceptableRemoteVersions = "*")
public class GTNHAdjust {

    public static final Logger LOG = LogManager.getLogger("GTNHAdjust");
    public static boolean gtnrVirtualTools;
    public static boolean patternDeduplication;
    public static boolean terminalDebug;
    public static boolean debug;

    /** Registers the quest packet on instances with the matching task Mixin enabled. */
    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        gtnrVirtualTools = LateMixinsLoader.virtualToolsEnabled();
        patternDeduplication = LateMixinsLoader.quickTerminalEnabled()
            && FeatureConfig.enabled("patternDeduplication", true);
        terminalDebug = FeatureConfig.enabled("terminalDebug", false);
        debug = FeatureConfig.enabled("debug", false);
        if (gtnrVirtualTools) MinecraftForge.EVENT_BUS.register(new GtnrToolPatterns());
        if (LateMixinsLoader.quickTerminalEnabled()) TerminalNotifications.init();
        if (LateMixinsLoader.questAeEnabled()) QuestAeNetwork.init(FeatureConfig.enabled("questAeDebug", false));
    }
}
