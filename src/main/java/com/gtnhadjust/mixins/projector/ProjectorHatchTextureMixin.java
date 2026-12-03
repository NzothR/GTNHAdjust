package com.gtnhadjust.mixins.projector;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhadjust.projector.ProjectorBlueprint;

import gregtech.api.metatileentity.implementations.MTEHatch;

@Mixin(value = MTEHatch.class, remap = false)
public abstract class ProjectorHatchTextureMixin {

    /** Keep native casing updates outside a projector's positional hatch check. */
    @Inject(method = "updateTexture(I)V", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$preserveProbedHatchTexture(int texture, CallbackInfo ci) {
        if (ProjectorBlueprint.isProbingHatch((MTEHatch) (Object) this)) ci.cancel();
    }
}
