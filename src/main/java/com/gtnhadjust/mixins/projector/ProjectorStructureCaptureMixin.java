package com.gtnhadjust.mixins.projector;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.projector.ProjectorBlueprint;

import gregtech.api.metatileentity.implementations.MTEEnhancedMultiBlockBase;

@Mixin(value = MTEEnhancedMultiBlockBase.class, remap = false)
public abstract class ProjectorStructureCaptureMixin {

    @Inject(method = "buildPiece", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$capture(String piece, ItemStack stack, boolean hints, int a, int b, int c,
        CallbackInfoReturnable<Boolean> result) {
        if (ProjectorBlueprint.capture((MTEEnhancedMultiBlockBase<?>) (Object) this, piece, a, b, c))
            result.setReturnValue(true);
    }
}
