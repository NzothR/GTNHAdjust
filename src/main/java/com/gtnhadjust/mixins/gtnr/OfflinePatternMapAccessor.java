package com.gtnhadjust.mixins.gtnr;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeProcessingLogic;

import gregtech.api.recipe.RecipeMap;

@Mixin(value = CrossRecipeProcessingLogic.class, remap = false)
public interface OfflinePatternMapAccessor {

    /** Select the map for one offline attempt. GTNR clears this field after each process call. */
    @Accessor("patternRecipeMap")
    void gtnhadjust$setPatternRecipeMap(RecipeMap<?> map);
}
