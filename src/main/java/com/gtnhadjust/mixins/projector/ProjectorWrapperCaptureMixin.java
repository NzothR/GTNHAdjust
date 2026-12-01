package com.gtnhadjust.mixins.projector;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnewhorizon.structurelib.util.Vec3Impl;
import com.gtnhadjust.projector.ProjectorBlueprint;

import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.structure.StructureWrapper;

@Mixin(value = StructureWrapper.class, remap = false)
public abstract class ProjectorWrapperCaptureMixin {

    @Inject(method = "constructImpl", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$capture(MTEMultiBlockBase machine, ItemStack trigger, boolean hintsOnly, String piece,
        Vec3Impl pieceOffset, CallbackInfo ci) {
        if (!ProjectorBlueprint.isCapturing()) return;

        StructureWrapper<?> wrapper = (StructureWrapper<?>) (Object) this;
        Vec3Impl controller = wrapper.getControllerOffset();
        int a = controller.get0() + (pieceOffset == null ? 0 : pieceOffset.get0());
        int b = controller.get1() + (pieceOffset == null ? 0 : pieceOffset.get1());
        int c = controller.get2() + (pieceOffset == null ? 0 : pieceOffset.get2());
        if (ProjectorBlueprint.capture(wrapper.getStructureDefinition(), piece, a, b, c)) ci.cancel();
    }
}
