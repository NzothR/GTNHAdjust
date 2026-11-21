package com.gtnhadjust.machine.proxy;

import java.lang.reflect.Field;

import gregtech.api.enums.HeatingCoilLevel;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;

final class ProxyBallLightning {

    private static final String CONTROLLER = "com.Nxer.TwistSpaceTechnology.common.machine.TST_BallLightning";

    private static final String STAR_KERNEL = "tst.recipe.StarKernelGeneratorRecipeMap.name";

    private ProxyBallLightning() {}

    /** Use the live tier computed by the source from its structure and upgrade slot. */
    static CheckRecipeResult check(MTEMultiBlockBase source, RecipeMap<?> map) {
        if (!isSource(source)) return CheckRecipeResultRegistry.SUCCESSFUL;
        int requiredTier;
        if (map == RecipeMaps.fusionRecipes) requiredTier = 3;
        else if (STAR_KERNEL.equals(map.unlocalizedName)) requiredTier = 4;
        else return CheckRecipeResultRegistry.SUCCESSFUL;
        try {
            return SourceFields.MACHINE_TIER.getByte(source) >= requiredTier ? CheckRecipeResultRegistry.SUCCESSFUL
                : CheckRecipeResultRegistry.insufficientMachineTier(requiredTier);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read Ball Lightning machine tier", failure);
        }
    }

    /** Select the native parallel formula by the requested pool without changing the source mode. */
    static int parallelLimit(MTEMultiBlockBase source, RecipeMap<?> map) {
        boolean starKernel = STAR_KERNEL.equals(map.unlocalizedName);
        if (!isSource(source)
            || !(starKernel || map == RecipeMaps.fusionRecipes || map == RecipeMaps.arcFurnaceRecipes))
            return source.getTrueParallel();

        int limit;
        try {
            if (starKernel || SourceFields.WIRELESS.getBoolean(source)) limit = Integer.MAX_VALUE;
            else if (map == RecipeMaps.fusionRecipes) limit = 65536;
            else {
                HeatingCoilLevel coil = (HeatingCoilLevel) SourceFields.HEATING_COIL.get(source);
                int fusionCoilTier = SourceFields.FUSION_COIL_TIER.getInt(source);
                limit = (int) Math.pow(2, fusionCoilTier * (coil == null ? 1 - 10 : coil.getTier()));
            }
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read Ball Lightning parallel parameters", failure);
        }
        if (!source.isAlwaysMaxParallel()) limit = Math.min(limit, source.getPowerPanelMaxParallel());
        return Math.max(1, limit);
    }

    private static boolean isSource(MTEMultiBlockBase source) {
        return CONTROLLER.equals(
            source.getClass()
                .getName());
    }

    private static final class SourceFields {

        private static final Field MACHINE_TIER = resolve("mMachineTier");
        private static final Field WIRELESS = resolve("isWirelessMode");
        private static final Field HEATING_COIL = resolve("coilLevel");
        private static final Field FUSION_COIL_TIER = resolve("compactFusionCoilTier");

        private static Field resolve(String name) {
            try {
                Field field = Class.forName(CONTROLLER)
                    .getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Cannot locate Ball Lightning field " + name, failure);
            }
        }
    }
}
