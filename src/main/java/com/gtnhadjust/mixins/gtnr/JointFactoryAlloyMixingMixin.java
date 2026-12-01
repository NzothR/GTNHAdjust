package com.gtnhadjust.mixins.gtnr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.science.gtnl.common.material.GTNLRecipeMaps;
import com.xyp.gtneverreset.common.machine.multiblock.UniversalJointFactory;

import gregtech.api.recipe.RecipeMap;

@Mixin(value = UniversalJointFactory.class, remap = false)
public abstract class JointFactoryAlloyMixingMixin {

    @Unique
    private static List<RecipeMap<?>> gtnhadjust$alloyMixingMaps;

    /** Appends the GTNL map so existing saved mode indices still resolve to their original maps. */
    @Inject(method = "getAvailableRecipeMaps", at = @At("RETURN"), cancellable = true)
    private void gtnhadjust$addAlloyMixing(CallbackInfoReturnable<List<RecipeMap<?>>> cir) {
        if (gtnhadjust$alloyMixingMaps == null) {
            var maps = new ArrayList<>(cir.getReturnValue());
            maps.add(GTNLRecipeMaps.SmeltingMixingFurnaceRecipes);
            gtnhadjust$alloyMixingMaps = Collections.unmodifiableList(maps);
        }
        cir.setReturnValue(gtnhadjust$alloyMixingMaps);
    }
}
