package com.gtnhadjust;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.launchwrapper.Launch;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.versioning.VersionParser;
import cpw.mods.fml.common.versioning.VersionRange;
import cpw.mods.fml.relauncher.FMLLaunchHandler;

@LateMixin
public class LateMixinsLoader implements ILateMixinLoader {

    private static final VersionRange GTNR_OUTPUT_LEDGER_VERSIONS = VersionParser.parseRange("[0.1.51,)");
    private static final VersionRange GTNR_WIDE_ITEM_PREVIEW_VERSIONS = VersionParser.parseRange("[0.1.67,)");
    // GTNR 0.1.57 splits ordinary input lookup out of the buffered-order scheduler.
    private static final VersionRange OFFLINE_PATTERN_GTNR_VERSIONS = VersionParser.parseRange("[0.1.57,)");

    @Override
    public String getMixinConfig() {
        return "mixins.gtnhadjust.late.json";
    }

    static boolean singleblockUpgradeCoversEnabled() {
        return Loader.isModLoaded("gregtech") && Loader.isModLoaded("gtneverreset")
            && FeatureConfig.enabled("singleblockUpgradeCovers", true);
    }

    /** Enables the structure accessor and controller together. */
    static boolean extremeGreenhouseEnabled() {
        return FeatureConfig.enabled("extremeGreenhouse", true) && GTNHAdjust.integratorGtnrSupported()
            && GTNHAdjust.hasVersion("gregtech", "5.09.54.277")
            && Loader.isModLoaded("sciencenotleisure")
            && Loader.isModLoaded("cropsnh")
            && Loader.isModLoaded("kubatech");
    }

    /** Older GTNR GUI packets serialize item counts as signed bytes. */
    public static int gtnrItemPreviewLimit() {
        return GTNR_WIDE_ITEM_PREVIEW_VERSIONS.containsVersion(
            Loader.instance()
                .getIndexedModList()
                .get("gtneverreset")
                .getProcessedVersion()) ? Integer.MAX_VALUE : Byte.MAX_VALUE;
    }

    static boolean subnetOutputsEnabled() {
        return Loader.isModLoaded("gregtech") && Loader.isModLoaded("appliedenergistics2")
            && Loader.isModLoaded("gtneverreset")
            && Loader.isModLoaded("programmablehatches")
            && FeatureConfig.enabled("subnetOutputs", true);
    }

    /** Selects the common hooks and physical-client hooks before their targets load. */
    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        List<String> mixins = new ArrayList<>();
        if (subnetOutputsEnabled()) {
            mixins.add("subnetoutput.SubnetPathGridMixin");
            mixins.add("subnetoutput.SubnetGridNodeMixin");
            mixins.add("subnetoutput.SubnetPathingCalculationMixin");
            mixins.add("subnetoutput.SubnetOutputProviderMixin");
        }
        if (extremeGreenhouseEnabled()) {
            mixins.add("gregtech.IndustrialGreenhouseStructureAccessor");
        }
        if (loadedMods.contains("gregtech") && FeatureConfig.enabled("advancedAssemblyLineHatchVoltage", true)) {
            mixins.add("gregtech.AdvancedAssemblyLineVoltageMixin");
        }
        if (singleblockUpgradeCoversEnabled()) {
            mixins.add("cover.BasicMachineUpgradeMixin");
            mixins.add("cover.BasicMachineBatchMixin");
            mixins.add("cover.OverclockCalculatorAccessor");
        }
        if (loadedMods.contains("NHUtilities") && loadedMods.contains("WarpTheory")
            && FeatureConfig.enabled("warpWardRingChatFix", true)
            && Launch.classLoader.getResource("shukaro/warptheory/util/FormatCodes.class") == null) {
            mixins.add("fix.WarpWardRingChatMixin");
        }
        if (jointWirelessGridEnabled()) {
            mixins.add("gregtech.JointWirelessStructureRefreshMixin");
            mixins.add("gregtech.JointHatchDirectPlacementMixin");
            if (loadedMods.contains("sciencenotleisure")) {
                mixins.add("gtnl.JointWirelessVoltageMixin");
            }
        }
        if (thaumometerAeScanEnabled()) {
            mixins.add("thaumcraft.ThaumometerAeScanMixin");
            mixins.add("thaumcraft.ThaumcraftScannedItemsAccessor");
        }
        if (loadedMods.contains("Thaumcraft") && FeatureConfig.enabled("knowledgeFragmentBatch", true)) {
            mixins.add("thaumcraft.KnowledgeFragmentBatchMixin");
        }
        boolean client = FMLLaunchHandler.side()
            .isClient();
        if (client && loadedMods.contains("OmniOcularUnofficial")
            && FeatureConfig.enabled("omniOcularTooltipFix", true)) {
            mixins.add("omniocular.TooltipCacheKeyMixin");
        }
        if (client && loadedMods.contains("betterquesting")
            && FeatureConfig.enabled("questSearchMissingEntryFix", true)) {
            mixins.add("quest.QuestSearchMixin");
        }
        if (questAeEnabled()) {
            mixins.add("quest.TaskRetrievalMixin");
            if (client) mixins.add("quest.QuestScreenMixin");
        }
        if (client && loadedMods.contains("gtnrlib")
            && loadedMods.contains("ysmu")
            && FeatureConfig.enabled("ysmuAnimatedArms", true)) {
            mixins.add("animation.YsmuHandTransformMixin");
            mixins.add("animation.GtnrAnimatedArmMixin");
            mixins.add("animation.GtnrYsmuContextMixin");
        }
        if (loadedMods.contains("simplification") && FeatureConfig.enabled("simplificationAruReflection", true)) {
            mixins.add("simplification.AruReflectionMixin");
            mixins.add("simplification.AruReflectionRecipeMixin");
        }
        boolean nei = Loader.isModLoaded("NotEnoughItems");
        boolean nee = Loader.isModLoaded("neenergistics");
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
            && loadedMods.contains("gtneverreset")
            && FeatureConfig.enabled("terminalNeiCraftShortcut", true)) {
            mixins.add("terminal.GtnlWirelessCraftSlotMixin");
            if (client && nei) mixins.add("terminal.GtnlNeiFluidCraftMixin");
        }
        if (client && Loader.isModLoaded("gtneverreset")
            && Loader.isModLoaded("appliedenergistics2")
            && FeatureConfig.enabled("quickTerminalPinRowsFix", true)) {
            mixins.add("fix.QuickTerminalPinRowsMixin");
        }
        if (Loader.isModLoaded("gtneverreset") && Loader.isModLoaded("appliedenergistics2")
            && FeatureConfig.enabled("matrixPatternRecovery", true)) {
            mixins.add("fix.MatrixPatternDecodeMixin");
            mixins.add("fix.MatrixPatternRetryMixin");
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
            mixins.add("terminal.NeiPatternBadgeMixin");
        }
        if (client && nei && Loader.isModLoaded("gregtech") && FeatureConfig.enabled("bookmarkMachineGroups", true)) {
            mixins.add("terminal.BookmarkGridAccessor");
            mixins.add("terminal.BookmarkMachineKeysMixin");
            mixins.add("terminal.BookmarkStructureCaptureMixin");
        }
        boolean gtnr = Loader.isModLoaded("gtneverreset");
        if (gtnr && Loader.isModLoaded("gregtech")) {
            if (Loader.isModLoaded("appliedenergistics2")
                && FeatureConfig.enabled("gtnrGuaranteedPatternOutputs", true)) {
                mixins.add("gtnr.CrossRecipeGuaranteedOutputsMixin");
            }
            if (Loader.isModLoaded("appliedenergistics2") && FeatureConfig.enabled("gtnrOfflinePatterns", true)
                && OFFLINE_PATTERN_GTNR_VERSIONS.containsVersion(
                    Loader.instance()
                        .getIndexedModList()
                        .get("gtneverreset")
                        .getProcessedVersion())) {
                mixins.add("gtnr.OfflinePatternLogicMixin");
                mixins.add("gtnr.OfflinePatternMapAccessor");
                mixins.add("gtnr.OfflinePatternSchedulingMixin");
                mixins.add("gtnr.OfflinePatternInputsMixin");
                mixins.add("gtnr.OfflinePatternTaskMixin");
            }
            if (FeatureConfig.enabled("gtnrCompactOutputPreview", true) && GTNR_OUTPUT_LEDGER_VERSIONS.containsVersion(
                Loader.instance()
                    .getIndexedModList()
                    .get("gtneverreset")
                    .getProcessedVersion())) {
                mixins.add("gtnr.RecipeOutputPreviewAccessor");
                mixins.add("gtnr.RecipeOutputPreviewMixin");
            }
            boolean factoryThaumcraft = jointFactoryThaumcraftEnabled();
            boolean satelliteThaumcraft = assemblySatelliteThaumcraftEnabled();
            boolean satelliteRecipes = mineralSatelliteRecipesEnabled() || fluidSatelliteRecipesEnabled()
                || assemblySatelliteRecipesEnabled()
                || satelliteThaumcraft;
            if (satelliteRecipes) {
                mixins.add("gtnr.NexusSatelliteRecipeMapsMixin");
            }
            if (FeatureConfig.enabled("hadronRefineryRecipes", true)) {
                mixins.add("gtnr.HadronRefineryRecipeMapsMixin");
            }
            if (factoryThaumcraft) {
                mixins.add("gtnr.JointFactoryRecipeMapsMixin");
                mixins.add("gtnr.JointFactoryPlacerMixin");
                mixins.add("gtnr.JointFactoryPlacerDataMixin");
            }
            if (client && (factoryThaumcraft || satelliteRecipes)) {
                mixins.add("gtnr.RecipeTooltipMixin");
            }
            if (factoryThaumcraft || satelliteThaumcraft) {
                mixins.add("gtnr.JointFactoryThaumcraftMixin");
                if (client && nei && Loader.isModLoaded("appliedenergistics2"))
                    mixins.add("terminal.QuickTerminalFactoryThaumcraftMixin");
            }
        }
        if (client && nei && Loader.isModLoaded("gregtech")) {
            if (Loader.isModLoaded("sciencenotleisure") && FeatureConfig.enabled("hideGtnlShimmerRecipes", true))
                mixins.add("nei.HideGtnlShimmerRecipesMixin");
            if (gtnr && FeatureConfig.enabled("hideGtnrDisassemblerRecipes", true))
                mixins.add("nei.HideGtnrDisassemblerRecipesMixin");
        }
        if (gtnr && Loader.isModLoaded("backhand") && FeatureConfig.enabled("offhandPickupFix", true))
            mixins.add("gtnr.UniversalWandOffhandPickupMixin");
        if (gtnr && Loader.isModLoaded("cropsnh") && FeatureConfig.enabled("cropBreeder", true)) {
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
            mixins.add("projector.ProjectorHatchTextureMixin");
            mixins.add("projector.ProjectorWrapperCaptureMixin");
            mixins.add("projector.ProjectorHintCaptureMixin");
            mixins.add("projector.ProjectorBlockAdderPlacementMixin");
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
        return Loader.isModLoaded("betterquesting") && Loader.isModLoaded("appliedenergistics2")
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

    static boolean thaumometerAeScanEnabled() {
        return Loader.isModLoaded("Thaumcraft") && Loader.isModLoaded("appliedenergistics2")
            && FeatureConfig.enabled("thaumometerAeScan", true);
    }

    static boolean jointWirelessGridEnabled() {
        return FeatureConfig.enabled("jointWirelessGrid", true) && GTNHAdjust.hasVersion("gregtech", "5.09.54.277");
    }

    static boolean projectorEnabled() {
        return Loader.isModLoaded("structurelib") && Loader.isModLoaded("gregtech")
            && FeatureConfig.enabled("betterProjector", true);
    }

    static boolean steamGreenhouseEnabled() {
        return Loader.isModLoaded("sciencenotleisure") && Loader.isModLoaded("cropsnh")
            && FeatureConfig.enabled("steamGreenhouse", true);
    }

    private static boolean terminalDependencies() {
        return Loader.isModLoaded("gtneverreset") && Loader.isModLoaded("appliedenergistics2")
            && Loader.isModLoaded("gregtech");
    }

    /** Enables the three Thaumcraft modes together with their shared recipe validation. */
    public static boolean jointFactoryThaumcraftEnabled() {
        return FeatureConfig.enabled("jointFactoryThaumcraft", true) && Loader.isModLoaded("sciencenotleisure")
            && Loader.isModLoaded("Thaumcraft")
            && Loader.isModLoaded("thaumicenergistics");
    }

    public static boolean mineralSatelliteRecipesEnabled() {
        return FeatureConfig.enabled("mineralSatelliteRecipes", true);
    }

    public static boolean fluidSatelliteRecipesEnabled() {
        return FeatureConfig.enabled("fluidSatelliteRecipes", true);
    }

    public static boolean assemblySatelliteRecipesEnabled() {
        return FeatureConfig.enabled("assemblySatelliteRecipes", true);
    }

    public static boolean assemblySatelliteThaumcraftEnabled() {
        return FeatureConfig.enabled("assemblySatelliteThaumcraft", true) && Loader.isModLoaded("sciencenotleisure")
            && Loader.isModLoaded("Thaumcraft");
    }

    /** Number of retired mode slots in pre-0.3.28 factory saves. */
    public static int legacyJointFactoryModeCount() {
        return (FeatureConfig.enabled("jointFactoryAlloyMixing", true) && Loader.isModLoaded("sciencenotleisure") ? 1
            : 0) + (FeatureConfig.enabled("jointFactoryFluidExtraction", true) ? 1 : 0);
    }
}
