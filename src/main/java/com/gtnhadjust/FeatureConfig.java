package com.gtnhadjust;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.logging.Logger;

import net.minecraft.launchwrapper.Launch;

final class FeatureConfig {

    private static final String[] DEFAULT_ON = { "ysmuAnimatedArms", "questAeRetrieval", "gtnrVirtualTools",
        "quickTerminal", "patternDeduplication", "terminalSmartIngredients", "terminalNeiAlwaysShowPresence",
        "terminalNeiCraftShortcut", "bookmarkMachineGroups", "hideGtnlShimmerRecipes", "hideGtnrDisassemblerRecipes",
        "cropBreeder", "steamGreenhouse", "betterProjector", "offhandPickupFix", "mineralIntegrator", "riftBracelet",
        "quickTerminalPinRowsFix", "libertasWirelessTemplateStacking", "carpenterRecipes", "hadronRefineryRecipes",
        "jointFactoryThaumcraft", "thaumometerAeScan", "windTurbine", "solarEnergyArray", "substanceReshapingDevice",
        "advancedMagicSpawner", "knowledgeFragmentBatch", "matrixPatternRecovery", "warpWardRingChatFix",
        "libertasLinkedHatchStructureRefresh", "libertasLinkedHatchSettings", "libertasLinkedHatchBuffer",
        "libertasWirelessCardDisplay", "libertasGtnlLinkedHatchVoltage", "questSearchMissingEntryFix",
        "singleblockUpgradeCovers", "advancedAssemblyLineHatchVoltage", "tstNetherInterfaceRecipe", "extremeGreenhouse",
        "mineralSatelliteRecipes", "gtnrGuaranteedPatternOutputs", "fluidSatelliteRecipes", "assemblySatelliteRecipes",
        "assemblySatelliteThaumcraft", "autoFeeder", "singularity", "simplificationAruReflection", "subnetOutputs" };
    private static Properties switches;

    private FeatureConfig() {}

    /** Reads once so the Mixin loader and mod initialization use the same startup settings. */
    static synchronized boolean enabled(String key, boolean defaultValue) {
        if (switches == null) switches = load();
        return Boolean.parseBoolean(
            switches.getProperty(key, Boolean.toString(defaultValue))
                .trim());
    }

    private static Properties load() {
        Path file = new File(Launch.minecraftHome, "config/gtnhadjust-features.properties").toPath();
        Properties properties = new Properties();
        try {
            if (Files.notExists(file)) {
                Files.createDirectories(file.getParent());
                for (String key : DEFAULT_ON) properties.setProperty(key, "true");
                properties.setProperty("terminalDebug", "false");
                properties.setProperty("debug", "false");
                properties.setProperty("questAeDebug", "false");
                try (OutputStream output = Files.newOutputStream(file)) {
                    properties.store(output, "GTNH Adjust feature switches. Restart after changing a switch.");
                }
            } else {
                try (InputStream input = Files.newInputStream(file)) {
                    properties.load(input);
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            Logger.getLogger("GTNHAdjust")
                .warning("Could not read the feature switches: " + e);
            properties.clear();
            for (String key : DEFAULT_ON) properties.setProperty(key, "false");
        }
        return properties;
    }
}
