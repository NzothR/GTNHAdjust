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
        boolean nei = hasVersion("NotEnoughItems", "2.8.176-GTNH");
        boolean nee = hasVersion("neenergistics", "1.8.0");
        if (virtualToolsEnabled()) {
            mixins.add("gtnr.VirtualToolCatalogMixin");
            mixins.add("gtnr.PatternToolResolverMixin");
            mixins.add("gtnr.PatternToolsMixin");
            mixins.add("gtnr.PatternHostAccessor");
            mixins.add("gtnr.RequiredToolsMixin");
            mixins.add("gtnr.JointFactoryToolsMixin");
            if (client && nei) mixins.add("gtnr.NonConsumedImportMixin");
        }
        boolean quickTerminal = quickTerminalEnabled();
        boolean presence = client && nei
            && nee
            && terminalDependencies()
            && FeatureConfig.enabled("terminalNeiAlwaysShowPresence", true);
        if (quickTerminal) {
            mixins.add("terminal.RecipeTransferPayloadMixin");
            mixins.add("terminal.QuickTerminalContainerMixin");
            mixins.add("fix.PatternRecipeMapPreservationMixin");
            mixins.add("fix.QuickTerminalCraftingRefreshMixin");
            if (FeatureConfig.enabled("patternDeduplication", true)) mixins.add("terminal.TerminalPatternDedupMixin");
            if (client) {
                mixins.add("terminal.QuickTerminalGuiMixin");
                mixins.add("terminal.InterfaceTerminalSettingsAccessor");
                mixins.add("terminal.QuickTerminalSettingsMixin");
                if (nei) {
                    mixins.add("terminal.BookmarkEncodeClickMixin");
                    mixins.add("terminal.QuickTerminalRecipeMixin");
                    mixins.add("terminal.TerminalIngredientsMixin");
                    if (FeatureConfig.enabled("terminalSmartIngredients", true))
                        mixins.add("terminal.SmartIngredientTransferMixin");
                }
            }
        }
        if (client && nei && (quickTerminal || presence)) {
            mixins.add("fix.QuickTerminalInventoryPacketMixin");
            mixins.add("fix.QuickTerminalRecipeScreenMixin");
            if (nee) mixins.add("fix.QuickTerminalPresenceMixin");
        }
        if (presence) {
            mixins.add("terminal.NeiOverlayButtonAccessor");
            mixins.add("terminal.NeiOverlayTooltipMixin");
            mixins.add("terminal.NeiAlwaysShowPresenceMixin");
        }
        if (client && nei
            && hasVersion("gregtech", "5.09.54.277")
            && FeatureConfig.enabled("bookmarkMachineGroups", true)) {
            mixins.add("terminal.BookmarkGridAccessor");
            mixins.add("terminal.BookmarkMachineKeysMixin");
            mixins.add("terminal.BookmarkStructureCaptureMixin");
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

    static boolean virtualToolsEnabled() {
        return terminalDependencies() && FeatureConfig.enabled("gtnrVirtualTools", true);
    }

    static boolean quickTerminalEnabled() {
        return terminalDependencies() && FeatureConfig.enabled("quickTerminal", true);
    }

    private static boolean terminalDependencies() {
        return hasVersion("gtneverreset", "0.1.62") && hasVersion("appliedenergistics2", "rv3-beta-1104-GTNH")
            && hasVersion("gregtech", "5.09.54.277");
    }

    private static boolean hasVersion(String modId, String version) {
        ModContainer mod = Loader.instance()
            .getIndexedModList()
            .get(modId);
        return mod != null && version.equals(mod.getVersion());
    }
}
