package com.gtnhadjust;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;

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
    public static int steamGreenhouseMaxSeeds = 64;

    /** Initializes the features selected by the startup switches. */
    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        gtnrVirtualTools = LateMixinsLoader.virtualToolsEnabled();
        patternDeduplication = LateMixinsLoader.quickTerminalEnabled()
            && FeatureConfig.enabled("patternDeduplication", true);
        terminalDebug = FeatureConfig.enabled("terminalDebug", false);
        debug = FeatureConfig.enabled("debug", false);
        if (LateMixinsLoader.steamGreenhouseEnabled()) {
            Configuration config = new Configuration(event.getSuggestedConfigurationFile());
            steamGreenhouseMaxSeeds = config.getInt(
                "steamGreenhouseMaxSeeds",
                "gtnl",
                64,
                1,
                64,
                "Steam greenhouse seed capacity. Restart the server after changing it.");
            if (config.hasChanged()) config.save();
        }
        if (gtnrVirtualTools) MinecraftForge.EVENT_BUS.register(new GtnrToolPatterns());
        if (LateMixinsLoader.quickTerminalEnabled()) TerminalNotifications.init();
        if (LateMixinsLoader.questAeEnabled()) QuestAeNetwork.init(FeatureConfig.enabled("questAeDebug", false));
    }
}
