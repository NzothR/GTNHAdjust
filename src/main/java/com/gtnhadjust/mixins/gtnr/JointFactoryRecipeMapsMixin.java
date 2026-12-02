package com.gtnhadjust.mixins.gtnr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.LateMixinsLoader;
import com.science.gtnl.common.material.GTNLRecipeMaps;
import com.xyp.gtneverreset.common.machine.multiblock.UniversalJointFactory;

import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;

@Mixin(value = UniversalJointFactory.class, remap = false)
public abstract class JointFactoryRecipeMapsMixin {

    @Unique
    private static List<RecipeMap<?>> gtnhadjust$recipeMaps;

    /** Appends optional maps in order to preserve the native and previously added mode indices. */
    @Inject(method = "getAvailableRecipeMaps()Ljava/util/List;", at = @At("RETURN"), cancellable = true)
    private void gtnhadjust$appendRecipeMaps(CallbackInfoReturnable<List<RecipeMap<?>>> cir) {
        if (gtnhadjust$recipeMaps == null) {
            var maps = new ArrayList<>(cir.getReturnValue());
            if (LateMixinsLoader.jointFactoryAlloyMixingEnabled()) {
                RecipeMap<?> alloyMixing = GTNLRecipeMaps.SmeltingMixingFurnaceRecipes;
                if (!maps.contains(alloyMixing)) maps.add(alloyMixing);
            }
            if (LateMixinsLoader.jointFactoryFluidExtractionEnabled()
                && !maps.contains(RecipeMaps.fluidExtractionRecipes)) maps.add(RecipeMaps.fluidExtractionRecipes);
            if (LateMixinsLoader.jointFactoryThaumcraftEnabled()) {
                for (RecipeMap<?> map : Arrays.asList(
                    GTNLRecipeMaps.IndustrialCrucibleRecipes,
                    GTNLRecipeMaps.IndustrialInfusionCraftingRecipes,
                    GTNLRecipeMaps.IndustrialShapedArcaneCraftingRecipes)) {
                    if (!maps.contains(map)) maps.add(map);
                }
            }
            gtnhadjust$recipeMaps = Collections.unmodifiableList(maps);
        }
        cir.setReturnValue(gtnhadjust$recipeMaps);
    }
}
