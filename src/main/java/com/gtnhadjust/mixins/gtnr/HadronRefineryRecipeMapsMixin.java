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
import com.xyp.gtneverreset.common.machine.multiblock.HadronCatalyticRefinery;

import cpw.mods.fml.common.Loader;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;

@Mixin(value = HadronCatalyticRefinery.class, remap = false)
public abstract class HadronRefineryRecipeMapsMixin {

    @Unique
    private static List<RecipeMap<?>> gtnhadjust$maps;

    /** Keeps native mode indices and exposes the added maps to the same cross-recipe processing path. */
    @Inject(method = "getAvailableRecipeMaps()Ljava/util/List;", at = @At("RETURN"), cancellable = true, require = 1)
    private void gtnhadjust$appendRecipeMaps(CallbackInfoReturnable<List<RecipeMap<?>>> cir) {
        if (gtnhadjust$maps == null) {
            var maps = new ArrayList<>(cir.getReturnValue());
            if (Loader.isModLoaded("sciencenotleisure")) {
                gtnhadjust$append(maps, GTNLRecipeMaps.SmeltingMixingFurnaceRecipes);
            }
            gtnhadjust$append(maps, RecipeMaps.chemicalPlantRecipes);
            boolean tst = Loader.isModLoaded("TwistSpaceTechnology");
            RecipeMap<?> distorter = RecipeMap.ALL_RECIPE_MAPS
                .get("tst.recipe.IntensifyChemicalDistorterRecipeMap.name");
            if (Loader.isModLoaded("sciencenotleisure")) {
                gtnhadjust$append(maps, GTNLRecipeMaps.ShallowChemicalCouplingRecipes);
            }
            if (tst && distorter != null) gtnhadjust$append(maps, distorter);
            if (!tst || distorter != null) gtnhadjust$maps = Collections.unmodifiableList(maps);
            cir.setReturnValue(Collections.unmodifiableList(maps));
            return;
        }
        cir.setReturnValue(gtnhadjust$maps);
    }

    @Unique
    private static void gtnhadjust$append(List<RecipeMap<?>> maps, RecipeMap<?> map) {
        if (!maps.contains(map)) maps.add(map);
    }
}
