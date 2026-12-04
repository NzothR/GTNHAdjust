package com.gtnhadjust.mixins.animation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhadjust.animation.YsmuAnimatedArm;
import com.xyp.gtnrlib.client.render.animation.FirstPersonArmRenderer;

@Mixin(value = FirstPersonArmRenderer.class, remap = false)
public abstract class GtnrAnimatedArmMixin {

    @Inject(method = "render(ZF)V", at = @At("HEAD"), cancellable = true, require = 1)
    private static void gtnhadjust$renderModelArm(boolean left, float shoulderRoll, CallbackInfo ci) {
        if (YsmuAnimatedArm.render(left, shoulderRoll)) ci.cancel();
    }
}
