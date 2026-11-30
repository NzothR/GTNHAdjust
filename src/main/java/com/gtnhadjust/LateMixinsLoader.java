package com.gtnhadjust;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Logger;

import net.minecraft.launchwrapper.Launch;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.relauncher.FMLLaunchHandler;

@LateMixin
public class LateMixinsLoader implements ILateMixinLoader {

    private static final String YSMU_ANIMATED_ARMS = "ysmuAnimatedArms";

    @Override
    public String getMixinConfig() {
        return "mixins.gtnhadjust.late.json";
    }

    /** Selects both rendering hooks together before either target class is loaded. */
    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        if (!FMLLaunchHandler.side()
            .isClient() || !loadedMods.contains("gtnrlib")
            || !loadedMods.contains("ysmu")
            || !hasVersion("gtnrlib", "0.1.39")
            || !hasVersion("ysmu", "3.1")
            || !animatedArmsEnabled()) {
            return Collections.emptyList();
        }
        return Arrays.asList("animation.YsmuHandTransformMixin", "animation.GtnrAnimatedArmMixin");
    }

    private static boolean hasVersion(String modId, String version) {
        ModContainer mod = Loader.instance()
            .getIndexedModList()
            .get(modId);
        return mod != null && version.equals(mod.getVersion());
    }

    /** Reads the startup switch, keeping the same file and key as the previous implementation. */
    private static boolean animatedArmsEnabled() {
        Path file = new File(Launch.minecraftHome, "config/gtnhadjust-features.properties").toPath();
        Properties properties = new Properties();
        try {
            if (Files.notExists(file)) {
                Files.createDirectories(file.getParent());
                properties.setProperty(YSMU_ANIMATED_ARMS, "true");
                try (OutputStream output = Files.newOutputStream(file)) {
                    properties.store(output, "GTNH Adjust client feature switches. Restart after changing a switch.");
                }
            } else {
                try (InputStream input = Files.newInputStream(file)) {
                    properties.load(input);
                }
            }
            return Boolean.parseBoolean(
                properties.getProperty(YSMU_ANIMATED_ARMS, "true")
                    .trim());
        } catch (IOException | IllegalArgumentException e) {
            Logger.getLogger("GTNHAdjust")
                .warning("Could not read the animated arms switch: " + e);
            return false;
        }
    }
}
