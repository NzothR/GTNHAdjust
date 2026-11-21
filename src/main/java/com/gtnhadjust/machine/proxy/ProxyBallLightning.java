package com.gtnhadjust.machine.proxy;

import java.lang.reflect.Field;

import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;

final class ProxyBallLightning {

    private static final String CONTROLLER = "com.Nxer.TwistSpaceTechnology.common.machine.TST_BallLightning";

    private ProxyBallLightning() {}

    /** Use the live tier computed by the source from its structure and upgrade slot. */
    static CheckRecipeResult check(MTEMultiBlockBase source, RecipeMap<?> map) {
        if (!CONTROLLER.equals(
            source.getClass()
                .getName()))
            return CheckRecipeResultRegistry.SUCCESSFUL;
        int requiredTier;
        if (map == RecipeMaps.fusionRecipes) requiredTier = 3;
        else if ("tst.recipe.StarKernelGeneratorRecipeMap.name".equals(map.unlocalizedName)) requiredTier = 4;
        else return CheckRecipeResultRegistry.SUCCESSFUL;
        try {
            return TierField.VALUE.getByte(source) >= requiredTier ? CheckRecipeResultRegistry.SUCCESSFUL
                : CheckRecipeResultRegistry.insufficientMachineTier(requiredTier);
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read Ball Lightning machine tier", failure);
        }
    }

    private static final class TierField {

        private static final Field VALUE = resolve();

        private static Field resolve() {
            try {
                return Class.forName(CONTROLLER)
                    .getField("mMachineTier");
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Cannot locate Ball Lightning machine tier", failure);
            }
        }
    }
}
