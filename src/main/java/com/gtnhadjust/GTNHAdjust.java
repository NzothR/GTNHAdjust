package com.gtnhadjust;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.gtnhadjust.bracelet.BraceletNetwork;
import com.gtnhadjust.compat.GtnrToolPatterns;
import com.gtnhadjust.cover.MachineUpgradeCovers;
import com.gtnhadjust.feeder.AutoFeeder;
import com.gtnhadjust.machine.advancedspawner.AdvancedSpawner;
import com.gtnhadjust.machine.greenhouse.ExtremeGreenhouse;
import com.gtnhadjust.machine.infinitedivinity.InfiniteDivinity;
import com.gtnhadjust.machine.jointwireless.JointWirelessGrid;
import com.gtnhadjust.machine.mineralintegrator.MineralIntegrator;
import com.gtnhadjust.machine.mineralintegrator.MineralMEHatch;
import com.gtnhadjust.machine.singularity.Singularity;
import com.gtnhadjust.machine.solararray.SolarEnergyArray;
import com.gtnhadjust.machine.subnetoutput.SubnetOutputRegistration;
import com.gtnhadjust.machine.substancereshaping.SubstanceReshapingDevice;
import com.gtnhadjust.machine.windturbine.WindTurbine;
import com.gtnhadjust.projector.ProjectorCut;
import com.gtnhadjust.projector.ProjectorRegistration;
import com.gtnhadjust.quest.QuestAeNetwork;
import com.gtnhadjust.recipe.CarpenterRecipes;
import com.gtnhadjust.recipe.NetherInterfaceRecipe;
import com.gtnhadjust.terminal.TerminalNotifications;
import com.gtnhadjust.thaumcraft.AeThaumometerScan;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.common.event.FMLLoadCompleteEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.versioning.VersionParser;
import cpw.mods.fml.common.versioning.VersionRange;

@Mod(
    modid = "gtnhadjust",
    name = "GTNH Adjust",
    version = Tags.VERSION,
    acceptableRemoteVersions = "*",
    dependencies = "after:structurelib;after:gregtech;after:gtneverreset;after:programmablehatches;after:Forestry;after:IC2;after:dreamcraft;after:sciencenotleisure;after:EnderIO;after:libertas;after:kubatech;after:appliedenergistics2;after:NHUtilities;after:SpiceOfLife;after:123technology;after:123Technology")
public class GTNHAdjust {

    private static final VersionRange INTEGRATOR_GTNR_VERSIONS = VersionParser.parseRange("[0.1.62,)");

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

    public static int riftLifetime;

    private AutoFeeder autoFeeder;
    private boolean mineralIntegrator;
    private boolean advancedSpawner;
    private boolean extremeGreenhouse;
    private boolean riftBracelet;
    private boolean jointWirelessGrid;
    private SubstanceReshapingDevice substanceReshapingDevice;
    private WindTurbine windTurbine;
    private Singularity singularity;
    private InfiniteDivinity infiniteDivinity;
    private SolarEnergyArray solarEnergyArray;

    /** Initializes the features selected by the startup switches. */
    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        jointWirelessGrid = LateMixinsLoader.jointWirelessGridEnabled();
        if (jointWirelessGrid) JointWirelessGrid.register();
        MachineUpgradeCovers.registerItem();
        if (LateMixinsLoader.subnetOutputsEnabled()) SubnetOutputRegistration.register();
        if (FeatureConfig.enabled("autoFeeder", true) && Loader.isModLoaded("appliedenergistics2")
            && Loader.isModLoaded("NHUtilities")
            && Loader.isModLoaded("SpiceOfLife")) {
            autoFeeder = new AutoFeeder();
        }
        if (LateMixinsLoader.thaumometerAeScanEnabled()) AeThaumometerScan.register();
        mineralIntegrator = FeatureConfig.enabled("mineralIntegrator", true) && integratorGtnrSupported()
            && hasVersion("gregtech", "5.09.54.277");
        if (mineralIntegrator) MineralIntegrator.register();
        advancedSpawner = FeatureConfig.enabled("advancedMagicSpawner", true) && integratorGtnrSupported()
            && hasVersion("gregtech", "5.09.54.277")
            && Loader.isModLoaded("sciencenotleisure")
            && Loader.isModLoaded("mobsinfo")
            && Loader.isModLoaded("EnderIO")
            && Loader.isModLoaded("libertas");
        if (advancedSpawner) AdvancedSpawner.register();
        extremeGreenhouse = LateMixinsLoader.extremeGreenhouseEnabled();
        if (extremeGreenhouse) ExtremeGreenhouse.register();
        if (hasVersion("gregtech", "5.09.54.277")) {
            if (Loader.isModLoaded("IC2") && Loader.isModLoaded("dreamcraft")
                && FeatureConfig.enabled("windTurbine", true)) windTurbine = new WindTurbine();
            if (FeatureConfig.enabled("substanceReshapingDevice", true)) {
                substanceReshapingDevice = new SubstanceReshapingDevice();
            }
            if (FeatureConfig.enabled("singularity", true)) singularity = new Singularity();
            if (FeatureConfig.enabled("solarEnergyArray", true)) solarEnergyArray = new SolarEnergyArray();
        }
        if (mineralIntegrator && singularity != null
            && extremeGreenhouse
            && advancedSpawner
            && Loader.isModLoaded("Forestry")
            && FeatureConfig.enabled("infiniteDivinity", true)) {
            infiniteDivinity = new InfiniteDivinity(
                singularity,
                FeatureConfig.enabled("infiniteDivinityStormEffects", true));
        }
        if (mineralIntegrator || singularity != null)
            MineralMEHatch.register(FeatureConfig.enabled("infiniteInterfaceFiltering", true));
        gtnrVirtualTools = LateMixinsLoader.virtualToolsEnabled();
        patternDeduplication = LateMixinsLoader.quickTerminalEnabled()
            && FeatureConfig.enabled("patternDeduplication", true);
        terminalDebug = FeatureConfig.enabled("terminalDebug", false);
        debug = FeatureConfig.enabled("debug", false);
        riftBracelet = FeatureConfig.enabled("riftBracelet", true);
        if (riftBracelet) {
            Configuration config = new Configuration(event.getSuggestedConfigurationFile());
            riftLifetime = config.getInt(
                "lifetimeTicks",
                "riftBracelet",
                200,
                20,
                72000,
                "Maximum rift lifetime in server ticks. Restart after changing.");
            if (config.hasChanged()) config.save();
            BraceletNetwork.register();
        }
        ProjectorCut.registerBlock();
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
        if (LateMixinsLoader.questAeEnabled()) QuestAeNetwork.init(FeatureConfig.enabled("questAeDebug", false));
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        ProjectorCut.stop();
        if (autoFeeder != null) autoFeeder.stop();
        if (riftBracelet) BraceletNetwork.stop();
    }

    /** Registers generator recipes after their ingredients, before recipe loading completes. */
    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        if (Loader.isModLoaded("gregtech") && Loader.isModLoaded("gtneverreset")) {
            MachineUpgradeCovers.registerCoversAndRecipes(LateMixinsLoader.singleblockUpgradeCoversEnabled());
        }
        if (LateMixinsLoader.subnetOutputsEnabled()) SubnetOutputRegistration.registerRecipes();
        if (autoFeeder != null) autoFeeder.registerRecipes();
        if (jointWirelessGrid) JointWirelessGrid.registerRecipes();
        if (advancedSpawner) AdvancedSpawner.registerRecipe();
        if (windTurbine != null) windTurbine.registerRecipe();
        if (solarEnergyArray != null) solarEnergyArray.registerRecipe();
        if (singularity != null) singularity.registerCraftingRecipe();
        if (infiniteDivinity != null) infiniteDivinity.registerCraftingRecipe();
        if (substanceReshapingDevice != null) substanceReshapingDevice.registerRecipes();
    }

    /** Registers recipes after the modpack has initialized its items and recipe maps. */
    @Mod.EventHandler
    public void loadComplete(FMLLoadCompleteEvent event) {
        if (Loader.isModLoaded("Forestry") && hasVersion("gregtech", "5.09.54.277")
            && FeatureConfig.enabled("carpenterRecipes", true)) {
            CarpenterRecipes.register();
        }
        if (hasVersion("TwistSpaceTechnology", "0.8.5") && Loader.isModLoaded("gregtech")
            && Loader.isModLoaded("EnderIO")
            && FeatureConfig.enabled("tstNetherInterfaceRecipe", true)) {
            NetherInterfaceRecipe.register();
        }
        if (extremeGreenhouse) ExtremeGreenhouse.registerRecipe();
        if (mineralIntegrator || singularity != null) MineralMEHatch.registerRecipe(integratorGtnrSupported());
        if (mineralIntegrator) MineralIntegrator.scheduleRecipes();
        if (singularity != null) singularity.loadEcosystem();
    }

    static boolean integratorGtnrSupported() {
        ModContainer mod = Loader.instance()
            .getIndexedModList()
            .get("gtneverreset");
        return mod != null && INTEGRATOR_GTNR_VERSIONS.containsVersion(mod.getProcessedVersion());
    }

    static boolean hasVersion(String modId, String version) {
        ModContainer mod = Loader.instance()
            .getIndexedModList()
            .get(modId);
        return mod != null && version.equals(mod.getVersion());
    }
}
