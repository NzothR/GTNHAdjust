package com.gtnhadjust;

import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.relauncher.FMLLaunchHandler;

/** Shared version gate for the upstream list filter and the replacement client mixins. */
public final class TerminalPickBlockCompat {

    private static final Logger LOG = Logger.getLogger("GTNHAdjust");

    private TerminalPickBlockCompat() {}

    static boolean applies() {
        if (!FMLLaunchHandler.side()
            .isClient()) return false;
        Map<String, ModContainer> mods = Loader.instance()
            .getIndexedModList();
        ModContainer gtnr = mods.get("gtneverreset");
        ModContainer thing = mods.get("ae2thing");
        if (gtnr == null || !"0.1.53".equals(gtnr.getVersion()) || thing == null) return false;
        String version = thing.getVersion();
        return ("1.3.5".equals(version) || "1.3.7".equals(version)) && FeatureConfig.get().gtnrTerminalPickBlockFix;
    }

    public static List<String> filterGtnrMixins(List<String> mixins) {
        if (applies() && mixins.remove("terminal.TerminalPickBlockMixin"))
            LOG.info("Replaced GTNR 0.1.53 terminal pick-block mixin for AE2Thing compatibility");
        return mixins;
    }
}
