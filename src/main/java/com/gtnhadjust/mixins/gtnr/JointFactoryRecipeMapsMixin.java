package com.gtnhadjust.mixins.gtnr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.LateMixinsLoader;
import com.science.gtnl.common.material.GTNLRecipeMaps;
import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeMultiblockBase;
import com.xyp.gtneverreset.common.machine.multiblock.UniversalJointFactory;

import goodgenerator.api.recipe.GoodGeneratorRecipeMaps;
import gregtech.api.recipe.RecipeMap;

@Mixin(value = UniversalJointFactory.class, remap = false)
public abstract class JointFactoryRecipeMapsMixin extends CrossRecipeMultiblockBase<UniversalJointFactory> {

    protected JointFactoryRecipeMapsMixin(String name) {
        super(name);
    }

    @Unique
    private static List<RecipeMap<?>> gtnhadjust$recipeMaps;

    @Override
    public void loadNBTData(NBTTagCompound tag) {
        super.loadNBTData(tag);
        if (tag.getBoolean("GTNHAdjustFactoryPreciseAssembler")) {
            machineMode = LateMixinsLoader.jointFactoryPreciseAssemblerEnabled()
                ? getAvailableRecipeMaps().indexOf(GoodGeneratorRecipeMaps.preciseAssemblerRecipes)
                : 0;
            return;
        }
        int nativeModes = UniversalJointFactory.RECIPE_MAPS.size();
        if (machineMode < nativeModes) return;
        if (!LateMixinsLoader.jointFactoryThaumcraftEnabled()) {
            machineMode = 0;
        } else if (!tag.getBoolean("GTNHAdjustFactoryModesUpdated")) {
            int retiredModes = LateMixinsLoader.legacyJointFactoryModeCount();
            machineMode = machineMode < nativeModes + retiredModes ? 0 : machineMode - retiredModes;
        }
    }

    @Override
    public void saveNBTData(NBTTagCompound tag) {
        super.saveNBTData(tag);
        tag.setBoolean("GTNHAdjustFactoryModesUpdated", true);
        boolean precise = LateMixinsLoader.jointFactoryPreciseAssemblerEnabled()
            && getAvailableRecipeMaps().get(Math.floorMod(machineMode, getAvailableRecipeMaps().size()))
                == GoodGeneratorRecipeMaps.preciseAssemblerRecipes;
        if (precise) {
            // A reader without the extension can still load a native mode.
            tag.setBoolean("GTNHAdjustFactoryPreciseAssembler", true);
            tag.setInteger("machineMode", 0);
        } else {
            tag.removeTag("GTNHAdjustFactoryPreciseAssembler");
        }
    }

    /** Appends optional maps in order to preserve the native mode indices. */
    @Inject(method = "getAvailableRecipeMaps()Ljava/util/List;", at = @At("RETURN"), cancellable = true)
    private void gtnhadjust$appendRecipeMaps(CallbackInfoReturnable<List<RecipeMap<?>>> cir) {
        if (gtnhadjust$recipeMaps == null) {
            var maps = new ArrayList<>(cir.getReturnValue());
            if (LateMixinsLoader.jointFactoryThaumcraftEnabled()) {
                for (RecipeMap<?> map : Arrays.asList(
                    GTNLRecipeMaps.IndustrialCrucibleRecipes,
                    GTNLRecipeMaps.IndustrialInfusionCraftingRecipes,
                    GTNLRecipeMaps.IndustrialShapedArcaneCraftingRecipes)) {
                    if (!maps.contains(map)) maps.add(map);
                }
            }
            if (LateMixinsLoader.jointFactoryPreciseAssemblerEnabled()
                && !maps.contains(GoodGeneratorRecipeMaps.preciseAssemblerRecipes)) {
                maps.add(GoodGeneratorRecipeMaps.preciseAssemblerRecipes);
            }
            gtnhadjust$recipeMaps = Collections.unmodifiableList(maps);
        }
        cir.setReturnValue(gtnhadjust$recipeMaps);
    }
}
