package com.gtnhadjust.mixins.gtnr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.LateMixinsLoader;
import com.gtnhadjust.compat.OthAssemblyRecipeMaps;
import com.science.gtnl.common.material.GTNLRecipeMaps;
import com.xyp.gtneverreset.common.machine.multiblock.NexusSatelliteFactory;

import cpw.mods.fml.common.Loader;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;

@Mixin(value = NexusSatelliteFactory.class, remap = false)
public abstract class NexusSatelliteRecipeMapsMixin {

    @Shadow
    @Final
    private int factoryType;

    @Unique
    private static List<RecipeMap<?>> gtnhadjust$mineralMaps;
    @Unique
    private static List<RecipeMap<?>> gtnhadjust$fluidMaps;
    @Unique
    private static List<RecipeMap<?>> gtnhadjust$assemblyMaps;

    /** Append satellite modes while preserving their native mode indices. */
    @Inject(method = "getAvailableRecipeMaps()Ljava/util/List;", at = @At("RETURN"), cancellable = true, require = 1)
    private void gtnhadjust$appendRecipeMaps(CallbackInfoReturnable<List<RecipeMap<?>>> cir) {
        if (factoryType == 1 && LateMixinsLoader.mineralSatelliteRecipesEnabled()) {
            if (gtnhadjust$mineralMaps == null) {
                var maps = new ArrayList<>(cir.getReturnValue());
                gtnhadjust$append(maps, RecipeMaps.alloySmelterRecipes);
                gtnhadjust$append(maps, RecipeMaps.vacuumFreezerRecipes);
                gtnhadjust$mineralMaps = Collections.unmodifiableList(maps);
            }
            cir.setReturnValue(gtnhadjust$mineralMaps);
        } else if (factoryType == 2 && LateMixinsLoader.fluidSatelliteRecipesEnabled()) {
            if (gtnhadjust$fluidMaps == null) {
                var maps = new ArrayList<>(cir.getReturnValue());
                boolean gtnl = Loader.isModLoaded("sciencenotleisure");
                if (gtnl) gtnhadjust$append(maps, GTNLRecipeMaps.SmeltingMixingFurnaceRecipes);
                gtnhadjust$append(maps, RecipeMaps.chemicalPlantRecipes);
                if (gtnl) gtnhadjust$append(maps, GTNLRecipeMaps.ShallowChemicalCouplingRecipes);
                boolean tst = Loader.isModLoaded("TwistSpaceTechnology");
                RecipeMap<?> distorter = tst
                    ? RecipeMap.ALL_RECIPE_MAPS.get("tst.recipe.IntensifyChemicalDistorterRecipeMap.name")
                    : null;
                if (distorter != null) gtnhadjust$append(maps, distorter);
                List<RecipeMap<?>> result = Collections.unmodifiableList(maps);
                // TST can register its map after the satellite is queried during startup.
                if (!tst || distorter != null) gtnhadjust$fluidMaps = result;
                cir.setReturnValue(result);
            } else {
                cir.setReturnValue(gtnhadjust$fluidMaps);
            }
        } else if (factoryType == 3 && (LateMixinsLoader.assemblySatelliteThaumcraftEnabled()
            || LateMixinsLoader.assemblySatelliteRecipesEnabled())) {
                if (gtnhadjust$assemblyMaps == null) {
                    var maps = new ArrayList<>(cir.getReturnValue());
                    boolean ready = true;
                    if (LateMixinsLoader.assemblySatelliteThaumcraftEnabled()) {
                        gtnhadjust$append(maps, GTNLRecipeMaps.IndustrialCrucibleRecipes);
                        gtnhadjust$append(maps, GTNLRecipeMaps.IndustrialInfusionCraftingRecipes);
                        gtnhadjust$append(maps, GTNLRecipeMaps.IndustrialShapedArcaneCraftingRecipes);
                    }
                    if (LateMixinsLoader.assemblySatelliteRecipesEnabled()) {
                        gtnhadjust$append(maps, RecipeMaps.laserEngraverRecipes);
                        gtnhadjust$append(maps, RecipeMaps.multiblockChemicalReactorRecipes);
                        if (Loader.isModLoaded("123technology") || Loader.isModLoaded("123Technology")) {
                            for (String id : OthAssemblyRecipeMaps.IDS) {
                                RecipeMap<?> map = RecipeMap.ALL_RECIPE_MAPS.get(id);
                                if (map == null) {
                                    ready = false;
                                } else {
                                    gtnhadjust$append(maps, map);
                                }
                            }
                        }
                    }
                    List<RecipeMap<?>> result = Collections.unmodifiableList(maps);
                    // An early query can precede 123Technology's recipe map registration.
                    if (ready) gtnhadjust$assemblyMaps = result;
                    cir.setReturnValue(result);
                } else {
                    cir.setReturnValue(gtnhadjust$assemblyMaps);
                }
            }
    }

    @Unique
    private static void gtnhadjust$append(List<RecipeMap<?>> maps, RecipeMap<?> map) {
        if (!maps.contains(map)) maps.add(map);
    }
}
