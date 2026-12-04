package com.gtnhadjust.mixins.animation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.animation.YsmuAnimatedArm;

/** Let GTNRLib 0.1.41 recognize our YSMU context lookup as part of animation rendering. */
@Pseudo
@Mixin(targets = "com.xyp.gtnrlib.compat.ysmu.YsmuArmRenderer", remap = false)
public abstract class GtnrYsmuContextMixin {

    @Inject(method = "requestingContext()Z", at = @At("HEAD"), cancellable = true, require = 1)
    private static void gtnhadjust$includeAnimatedArmLookup(CallbackInfoReturnable<Boolean> result) {
        if (YsmuAnimatedArm.isResolving()) result.setReturnValue(true);
    }
}
