package com.gtnhadjust;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.gtnhadjust.compat.GtnrToolPatterns;
import com.gtnhadjust.projector.ProjectorRegistration;
import com.gtnhadjust.quest.QuestAeNetwork;
import com.gtnhadjust.terminal.TerminalCraftRequests;
import com.gtnhadjust.terminal.TerminalNotifications;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

@Mod(
    modid = "gtnhadjust",
    name = "GTNH Adjust",
    version = Tags.VERSION,
    acceptableRemoteVersions = "*",
    dependencies = "after:structurelib;after:gregtech")
public class GTNHAdjust {

    @Mod.Instance("gtnhadjust")
    public static GTNHAdjust instance;

    public static final Logger LOG = LogManager.getLogger("GTNHAdjust");
    public static boolean gtnrVirtualTools;
    public static boolean patternDeduplication;
    public static boolean terminalDebug;
    public static boolean debug;
    public static int projectorInterval = 20;
    public static int projectorReach = 16;
    public static int projectorLayers = 1;
    public static int projectorBlocks = 1024;
    public static int steamGreenhouseMaxSeeds = 64;

    /** Initializes the features selected by the startup switches. */
    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        gtnrVirtualTools = LateMixinsLoader.virtualToolsEnabled();
        patternDeduplication = LateMixinsLoader.quickTerminalEnabled()
            && FeatureConfig.enabled("patternDeduplication", true);
        terminalDebug = FeatureConfig.enabled("terminalDebug", false);
        debug = FeatureConfig.enabled("debug", false);
        if (LateMixinsLoader.projectorEnabled()) {
            Configuration config = new Configuration(event.getSuggestedConfigurationFile());
            projectorReach = config
                .getInt("previewReach", "projector", 16, 1, 64, "Maximum preview targeting distance in blocks.");
            projectorInterval = config.getInt("intervalTicks", "projector", 20, 1, 1200, "Ticks between batches.");
            projectorLayers = config.getInt("layersPerBatch", "projector", 1, 1, 256, "Layers per batch.");
            projectorBlocks = config.getInt("blocksPerBatch", "projector", 1024, 1, 65536, "Blocks per batch.");
            if (config.hasChanged()) config.save();
            ProjectorRegistration.register();
        }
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
        if (LateMixinsLoader.terminalNeiCraftEnabled()) TerminalCraftRequests.init();
        if (LateMixinsLoader.questAeEnabled()) QuestAeNetwork.init(FeatureConfig.enabled("questAeDebug", false));
    }
}
