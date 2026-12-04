package com.gtnhadjust.mixins.simplification;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhadjust.GTNHAdjust;

import gregtech.api.GregTechAPI;

@Pseudo
@Mixin(targets = "com.qionsi.simplification.recipe.AruReflectionRecipe", remap = false)
public abstract class AruReflectionRecipeMixin {

    @Unique
    private static boolean gtnhadjust$queued;
    @Unique
    private static boolean gtnhadjust$ready;

    @Shadow
    public static void init() {
        throw new AssertionError();
    }

    @Inject(method = "init", at = @At("HEAD"), cancellable = true, require = 1)
    private static void gtnhadjust$deferRecipeUntilItemsExist(CallbackInfo ci) {
        if (gtnhadjust$ready || GregTechAPI.sBeforeGTPostload == null) return;
        ci.cancel();
        if (gtnhadjust$queued) return;
        gtnhadjust$queued = true;
        // The original recipe resolves the branch and Quantum Computer before either is registered.
        GregTechAPI.sBeforeGTPostload.add(() -> {
            gtnhadjust$ready = true;
            if (GTNHAdjust.debug) GTNHAdjust.LOG.info("Registering Reflection of Aru after item and machine setup");
            init();
        });
    }
}
