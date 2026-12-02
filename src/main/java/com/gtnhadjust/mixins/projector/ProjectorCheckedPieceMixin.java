package com.gtnhadjust.mixins.projector;

import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnewhorizon.structurelib.structure.IStructureElement;
import com.gtnhadjust.projector.ProjectorBlueprint;

@Mixin(
    targets = "gregtech.api.metatileentity.implementations.MTEEnhancedMultiBlockBase$StructureCenterWalker",
    remap = false)
public abstract class ProjectorCheckedPieceMixin {

    @Inject(method = "visit", at = @At("HEAD"), require = 1)
    private void gtnhadjust$recordCheckedCell(IStructureElement<?> element, World world, int x, int y, int z, int a,
        int b, int c, CallbackInfoReturnable<Boolean> result) {
        ProjectorBlueprint.recordCheckedCell(element, world, x, y, z);
    }
}
