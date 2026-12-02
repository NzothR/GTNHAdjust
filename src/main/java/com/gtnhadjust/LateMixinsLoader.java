package com.gtnhadjust;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.common.versioning.VersionParser;
import cpw.mods.fml.common.versioning.VersionRange;
import cpw.mods.fml.relauncher.FMLLaunchHandler;

@LateMixin
public class LateMixinsLoader implements ILateMixinLoader {

    private static final VersionRange GTNR_292_VERSIONS = VersionParser.parseRange("[0.1.62,)");
    private static final VersionRange GTNR_NEI_CRAFT_VERSIONS = VersionParser.parseRange("(0.1.62,)");
    private static final String GTNL_VERSION = "0.2.7-dev.dev-290.930.1+38b693dd";

    @Override
    public String getMixinConfig() {
        return "mixins.gtnhadjust.late.json";
    }

    /** Selects the common hooks and physical-client hooks before their targets load. */
    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        List<String> mixins = new ArrayList<>();
        if (loadedMods.contains("libertas") && hasVersion("libertas", "v1.1.3-2.9.2")
            && FeatureConfig.enabled("libertasWirelessTemplateStacking", true)) {
            mixins.add("libertas.EnergyHatchTemplateMixin");
            mixins.add("libertas.WirelessControlStatusMixin");
            mixins.add("libertas.LinkedWirelessHatchStatusMixin");
        }
        boolean client = FMLLaunchHandler.side()
            .isClient();
        if (questAeEnabled()) {
            mixins.add("quest.TaskRetrievalMixin");
            if (client) mixins.add("quest.QuestScreenMixin");
        }
        if (client && loadedMods.contains("gtnrlib")
            && loadedMods.contains("ysmu")
            && hasVersion("gtnrlib", "0.1.40")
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
        if (loadedMods.contains("sciencenotleisure") && loadedMods.contains("appliedenergistics2")
            && supportsGtnr(GTNR_NEI_CRAFT_VERSIONS)
            && FeatureConfig.enabled("terminalNeiCraftShortcut", true)) {
            mixins.add("terminal.GtnlWirelessCraftSlotMixin");
        }
        if (client && supportsGtnr()
            && hasVersion("appliedenergistics2", "rv3-beta-1104-GTNH")
            && FeatureConfig.enabled("quickTerminalPinRowsFix", true)) {
            mixins.add("fix.QuickTerminalPinRowsMixin");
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
        boolean gtnr = supportsGtnr();
        if (gtnr && hasVersion("gregtech", "5.09.54.277")
            && (jointFactoryAlloyMixingEnabled() || jointFactoryFluidExtractionEnabled())) {
            mixins.add("gtnr.JointFactoryRecipeMapsMixin");
        }
        if (client && nei && hasVersion("gregtech", "5.09.54.277")) {
            if (hasVersion("sciencenotleisure", GTNL_VERSION) && FeatureConfig.enabled("hideGtnlShimmerRecipes", true))
                mixins.add("nei.HideGtnlShimmerRecipesMixin");
            if (gtnr && FeatureConfig.enabled("hideGtnrDisassemblerRecipes", true))
                mixins.add("nei.HideGtnrDisassemblerRecipesMixin");
        }
        if (gtnr && hasVersion("backhand", "1.8.18") && FeatureConfig.enabled("offhandPickupFix", true))
            mixins.add("gtnr.UniversalWandOffhandPickupMixin");
        if (gtnr && hasVersion("cropsnh", "2.0.142") && FeatureConfig.enabled("cropBreeder", true)) {
            mixins.add("gtnr.CropBreedingRulesMixin");
            mixins.add("gtnr.LargeCropBreederMixin");
        }
        if (steamGreenhouseEnabled()) {
            mixins.add("gtnl.SteamGreenhouseCapacityMixin");
            if (client) mixins.add("gtnl.SteamGreenhouseGuiMixin");
        }
        if (projectorEnabled()) {
            mixins.add("projector.ProjectorStructureCaptureMixin");
            mixins.add("projector.ProjectorCheckedPieceMixin");
            mixins.add("projector.ProjectorWrapperCaptureMixin");
            mixins.add("projector.ProjectorHintCaptureMixin");
            mixins.add("projector.ProjectorPlacementEnvironment");
            mixins.add("structurelib.HologramConstructMixin");
            mixins.add("structurelib.HologramWalkerMixin");
            mixins.add("structurelib.ProjectorHatchDropsMixin");
            if (Loader.isModLoaded("appliedenergistics2")) mixins.add("structurelib.StructureLibAeAutoPlaceMixin");
            if (client) mixins.add("projector.ProjectorChannelFields");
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

    static boolean projectorEnabled() {
        return hasVersion("structurelib", "1.4.47") && hasVersion("gregtech", "5.09.54.277")
            && FeatureConfig.enabled("betterProjector", true);
    }

    static boolean steamGreenhouseEnabled() {
        return hasVersion("sciencenotleisure", GTNL_VERSION) && hasVersion("cropsnh", "2.0.142")
            && FeatureConfig.enabled("steamGreenhouse", true);
    }

    private static boolean terminalDependencies() {
        return supportsGtnr() && hasVersion("appliedenergistics2", "rv3-beta-1104-GTNH")
            && hasVersion("gregtech", "5.09.54.277");
    }

    public static boolean jointFactoryAlloyMixingEnabled() {
        return FeatureConfig.enabled("jointFactoryAlloyMixing", true) && (hasVersion("sciencenotleisure", GTNL_VERSION)
            || hasVersion("sciencenotleisure", "0.2.7-dev.dev-290.933.1+43512b72"));
    }

    public static boolean jointFactoryFluidExtractionEnabled() {
        return FeatureConfig.enabled("jointFactoryFluidExtraction", true);
    }

    /** GTNR 0.1.62 introduced the GTNH 2.9.2 compatibility baseline. */
    static boolean supportsGtnr() {
        return supportsGtnr(GTNR_292_VERSIONS);
    }

    private static boolean supportsGtnr(VersionRange versions) {
        ModContainer mod = Loader.instance()
            .getIndexedModList()
            .get("gtneverreset");
        return mod != null && versions.containsVersion(mod.getProcessedVersion());
    }

    static boolean hasVersion(String modId, String version) {
        ModContainer mod = Loader.instance()
            .getIndexedModList()
            .get(modId);
        return mod != null && version.equals(mod.getVersion());
    }
}
