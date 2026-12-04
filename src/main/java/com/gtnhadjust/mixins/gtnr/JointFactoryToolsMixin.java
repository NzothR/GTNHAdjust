package com.gtnhadjust.mixins.gtnr;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.compat.GtnrToolPatterns;
import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeProcessingLogic;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadProcessingLogic;

import appeng.api.networking.crafting.ICraftingPatternDetails;
import gregtech.api.util.GTRecipe;

/** Apply complete new-format NC identity checks to GTNR's own cross-recipe factory as well. */
@Mixin(value = CrossRecipeProcessingLogic.class, remap = false)
public abstract class JointFactoryToolsMixin extends RecipeThreadProcessingLogic {

    @Shadow
    private ICraftingPatternDetails pattern;

    @Group(name = "gtnhadjust$virtualTools", min = 1, max = 1)
    @Inject(method = "consumesPatternInputs", at = @At("HEAD"), cancellable = true, require = 0)
    private void gtnhadjust$checkLegacyPatternTools(GTRecipe recipe, CallbackInfoReturnable<Boolean> result) {
        gtnhadjust$checkTools(recipe, result);
    }

    @Group(name = "gtnhadjust$virtualTools")
    @Inject(method = "matchesPatternQuantities", at = @At("HEAD"), cancellable = true, require = 0)
    private void gtnhadjust$checkQuantityMatchedPatternTools(GTRecipe recipe, CallbackInfoReturnable<Boolean> result) {
        gtnhadjust$checkTools(recipe, result);
    }

    @Unique
    private void gtnhadjust$checkTools(GTRecipe recipe, CallbackInfoReturnable<Boolean> result) {
        if (pattern != null && !GtnrToolPatterns.supplied(recipe, pattern, inputItems)) result.setReturnValue(false);
    }
}
