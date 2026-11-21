package com.gtnhadjust.machine.proxy;

import java.lang.reflect.Field;

import net.minecraft.item.ItemStack;

import com.science.gtnl.common.machine.multiblock.SpaceAssembler;
import com.science.gtnl.utils.recipes.RecipeUtil;

import cpw.mods.fml.common.Loader;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.recipe.check.SimpleCheckRecipeResult;
import gregtech.api.util.GTModHandler;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTUtility;
import gtnhintergalactic.recipe.IGRecipeMaps;
import gtnhintergalactic.tile.multi.elevatormodules.TileEntityModuleBase;

final class ProxySpaceAssembler {

    private ProxySpaceAssembler() {}

    /** Apply only the admission rules of the final controller that supplies the space assembler pool. */
    static CheckRecipeResult check(MTEMultiBlockBase source, RecipeMap<?> map, GTRecipe recipe) {
        if (map != IGRecipeMaps.spaceAssemblerRecipes) return CheckRecipeResultRegistry.SUCCESSFUL;
        if (source instanceof TileEntityModuleBase module) {
            if (!module.isConnected())
                return SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_elevator_disconnected");
            int required = recipe.getMetadataOrDefault(IGRecipeMaps.MODULE_TIER, 1);
            return ModuleTier.read(module) >= required ? CheckRecipeResultRegistry.SUCCESSFUL
                : CheckRecipeResultRegistry.insufficientMachineTier(required);
        }
        if (Loader.isModLoaded("sciencenotleisure") && Gtnl.isAssembler(source)) return Gtnl.check(source, recipe);
        if ("com.newmaa.othtech.machine.OTEMegaIsaForge".equals(
            source.getClass()
                .getName())) {
            ItemStack astralArray = GTModHandler.getModItem("tectech", "item.tm.itemAstralArrayFabricator", 1);
            ItemStack installed = source.getControllerSlot();
            if (installed == null || installed.stackSize <= 0 || !GTUtility.areStacksEqual(installed, astralArray))
                return SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_missing_astral_array");
        }
        return CheckRecipeResultRegistry.SUCCESSFUL;
    }

    private static final class Gtnl {

        static boolean isAssembler(MTEMultiBlockBase source) {
            return source instanceof SpaceAssembler;
        }

        static CheckRecipeResult check(MTEMultiBlockBase source, GTRecipe recipe) {
            int dimension = source.getBaseMetaTileEntity()
                .getWorld().provider.dimensionId;
            if (!RecipeUtil.isValidForSpaceStation(dimension) && !RecipeUtil.isValidForMothership(dimension))
                return RecipeUtil.NOT_IN_SPACE_STATION;
            if (recipe.getMetadataOrDefault(IGRecipeMaps.MODULE_TIER, 0) >= 3
                && !((SpaceAssembler) source).upgradeConsumed)
                return SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_space_assembler_upgrade");
            return CheckRecipeResultRegistry.SUCCESSFUL;
        }
    }

    private static final class ModuleTier {

        private static final Field TIER = resolve();

        static int read(TileEntityModuleBase module) {
            try {
                return TIER.getInt(module);
            } catch (IllegalAccessException failure) {
                throw new IllegalStateException("Cannot read space elevator module tier", failure);
            }
        }

        private static Field resolve() {
            try {
                Field tier = TileEntityModuleBase.class.getDeclaredField("tModuleTier");
                tier.setAccessible(true);
                return tier;
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Cannot locate space elevator module tier", failure);
            }
        }
    }
}
