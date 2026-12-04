package com.gtnhadjust.mixins.gtnr;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.LateMixinsLoader;
import com.gtnhadjust.compat.JointFactoryPlacer;
import com.science.gtnl.common.material.GTNLRecipeMaps;
import com.science.gtnl.common.recipe.gtnl.CrucibleCraftingRecipes;
import com.science.gtnl.common.recipe.gtnl.InfusionCraftingRecipes;
import com.science.gtnl.common.recipe.gtnl.ShapedArcaneCraftingRecipes;
import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeMultiblockBase;
import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeProcessingLogic;
import com.xyp.gtneverreset.common.machine.multiblock.NexusSatelliteFactory;
import com.xyp.gtneverreset.common.machine.multiblock.UniversalJointFactory;

import cpw.mods.fml.common.registry.GameRegistry;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.SimpleCheckRecipeResult;
import gregtech.api.util.GTRecipe;
import thaumcraft.common.lib.research.ResearchManager;

@Mixin(value = CrossRecipeProcessingLogic.class, remap = false)
public abstract class JointFactoryThaumcraftMixin {

    // Thaumic Energistics 1.8.0 uses metadata 4 on its registered essentia cell for the creative tier.
    @Unique
    private static final int GTNHADJUST_CREATIVE_ESSENTIA_CELL_META = 4;

    @Unique
    private static final CheckRecipeResult GTNHADJUST_MISSING_CELL = SimpleCheckRecipeResult
        .ofFailure("gtnhadjust.factory_missing_essentia_cell");

    @Unique
    private static final CheckRecipeResult GTNHADJUST_MISSING_RESEARCH = SimpleCheckRecipeResult
        .ofFailure("gtnhadjust.factory_missing_thaumcraft_research");

    @Unique
    private static final CheckRecipeResult GTNHADJUST_SATELLITE_MISSING_RESEARCH = SimpleCheckRecipeResult
        .ofFailure("gtnhadjust.satellite_missing_thaumcraft_research");

    @Shadow
    @Final
    private CrossRecipeMultiblockBase<?> controller;

    /** GTNR resolves the active map before validation for regular inputs, patterns, and locked recipes. */
    @Inject(method = "validateRecipe", at = @At("RETURN"), cancellable = true)
    private void gtnhadjust$validateThaumcraftRecipe(GTRecipe recipe, CallbackInfoReturnable<CheckRecipeResult> cir) {
        if (!cir.getReturnValue()
            .wasSuccessful()) return;
        boolean factory = controller instanceof UniversalJointFactory
            && LateMixinsLoader.jointFactoryThaumcraftEnabled();
        boolean satellite = controller instanceof NexusSatelliteFactory
            && LateMixinsLoader.assemblySatelliteThaumcraftEnabled();
        if (!factory && !satellite) return;

        RecipeMap<?> map = controller.getRecipeMap();
        String research;
        if (map == GTNLRecipeMaps.IndustrialCrucibleRecipes) {
            research = recipe.getMetadata(CrucibleCraftingRecipes.CRUCIBLE_RESEARCH);
        } else if (map == GTNLRecipeMaps.IndustrialInfusionCraftingRecipes) {
            research = recipe.getMetadata(InfusionCraftingRecipes.INFUSION_RESEARCH);
        } else if (map == GTNLRecipeMaps.IndustrialShapedArcaneCraftingRecipes) {
            research = recipe.getMetadata(ShapedArcaneCraftingRecipes.ARCANE_RESEARCH);
        } else {
            return;
        }

        if (factory) {
            ItemStack cell = controller.getControllerSlot();
            if (cell == null || cell.getItemDamage() != GTNHADJUST_CREATIVE_ESSENTIA_CELL_META
                || cell.getItem() != GameRegistry.findItem("thaumicenergistics", "storage.essentia")) {
                cir.setReturnValue(GTNHADJUST_MISSING_CELL);
                return;
            }
        }

        if (research == null || research.isEmpty()) return;
        String placer = factory ? ((JointFactoryPlacer) controller).gtnhadjust$getPlacer() : "";
        if (placer.isEmpty()) placer = controller.getBaseMetaTileEntity()
            .getOwnerName();
        if (placer.isEmpty() || !ResearchManager.isResearchComplete(placer, research)) {
            cir.setReturnValue(factory ? GTNHADJUST_MISSING_RESEARCH : GTNHADJUST_SATELLITE_MISSING_RESEARCH);
        }
    }
}
