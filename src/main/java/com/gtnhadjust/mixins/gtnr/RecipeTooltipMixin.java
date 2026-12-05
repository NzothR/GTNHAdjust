package com.gtnhadjust.mixins.gtnr;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhadjust.LateMixinsLoader;
import com.gtnhadjust.compat.OthAssemblyRecipeMaps;
import com.science.gtnl.common.material.GTNLRecipeMaps;
import com.xyp.gtneverreset.common.machine.multiblock.NexusSatelliteFactory;
import com.xyp.gtneverreset.common.machine.multiblock.UniversalJointFactory;

import cpw.mods.fml.common.Loader;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.common.blocks.ItemMachines;

@Mixin(value = ItemMachines.class, remap = false)
public abstract class RecipeTooltipMixin {

    /** Appends live recipe information after GregTech selects and localizes the item description. */
    @Inject(method = "addInformation", at = @At("RETURN"), remap = true, require = 1)
    private void gtnhadjust$addRecipeInfo(ItemStack stack, EntityPlayer player, List<String> tooltip, boolean advanced,
        CallbackInfo ci) {
        var machine = ItemMachines.getMetaTileEntity(stack);
        if (machine instanceof UniversalJointFactory && LateMixinsLoader.jointFactoryThaumcraftEnabled()) {
            tooltip.add(StatCollector.translateToLocal("gtnhadjust.tooltip.joint_factory.thaumcraft"));
            return;
        }
        if (!(machine instanceof NexusSatelliteFactory satellite)) return;

        var maps = satellite.getAvailableRecipeMaps();
        var missingNames = new ArrayList<String>();
        gtnhadjust$appendIfMissing(maps, RecipeMaps.alloySmelterRecipes, tooltip, missingNames);
        gtnhadjust$appendIfMissing(maps, RecipeMaps.vacuumFreezerRecipes, tooltip, missingNames);
        gtnhadjust$appendIfMissing(maps, RecipeMaps.laserEngraverRecipes, tooltip, missingNames);
        gtnhadjust$appendIfMissing(maps, RecipeMaps.multiblockChemicalReactorRecipes, tooltip, missingNames);
        for (RecipeMap<?> map : maps) {
            if (OthAssemblyRecipeMaps.IDS.contains(map.unlocalizedName))
                gtnhadjust$appendIfMissing(maps, map, tooltip, missingNames);
        }
        gtnhadjust$appendIfMissing(maps, RecipeMaps.chemicalPlantRecipes, tooltip, missingNames);
        gtnhadjust$appendIfMissing(
            maps,
            RecipeMap.ALL_RECIPE_MAPS.get("tst.recipe.IntensifyChemicalDistorterRecipeMap.name"),
            tooltip,
            missingNames);
        if (Loader.isModLoaded("sciencenotleisure")) {
            gtnhadjust$appendIfMissing(maps, GTNLRecipeMaps.SmeltingMixingFurnaceRecipes, tooltip, missingNames);
            gtnhadjust$appendIfMissing(maps, GTNLRecipeMaps.ShallowChemicalCouplingRecipes, tooltip, missingNames);
            gtnhadjust$appendIfMissing(maps, GTNLRecipeMaps.IndustrialCrucibleRecipes, tooltip, missingNames);
            gtnhadjust$appendIfMissing(maps, GTNLRecipeMaps.IndustrialInfusionCraftingRecipes, tooltip, missingNames);
            gtnhadjust$appendIfMissing(
                maps,
                GTNLRecipeMaps.IndustrialShapedArcaneCraftingRecipes,
                tooltip,
                missingNames);
            if (maps.contains(GTNLRecipeMaps.IndustrialCrucibleRecipes))
                tooltip.add(StatCollector.translateToLocal("gtnhadjust.tooltip.assembly_satellite.thaumcraft"));
        }
        if (!missingNames.isEmpty()) {
            tooltip.add(StatCollector.translateToLocal("gtnhadjust.tooltip.satellite.extra_recipes"));
            tooltip.addAll(missingNames);
        }
    }

    @Unique
    private static void gtnhadjust$appendIfMissing(List<RecipeMap<?>> maps, RecipeMap<?> map, List<String> tooltip,
        List<String> missingNames) {
        if (map == null || !maps.contains(map)) return;
        String name = StatCollector.translateToLocal(map.unlocalizedName);
        if (tooltip.stream()
            .noneMatch(line -> line.contains(name))) missingNames.add("  " + name);
    }
}
