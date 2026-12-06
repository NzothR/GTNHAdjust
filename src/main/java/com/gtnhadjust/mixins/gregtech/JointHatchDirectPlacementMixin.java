package com.gtnhadjust.mixins.gregtech;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.machine.jointwireless.JointHatchPlacement;

import gregtech.common.blocks.ItemMachines;

@Mixin(value = ItemMachines.class, remap = false)
public abstract class JointHatchDirectPlacementMixin {

    @Inject(method = "placeBlockAt", at = @At("RETURN"), require = 1)
    private void gtnhadjust$configureDirectlyPlacedHatch(ItemStack stack, EntityPlayer player, World world, int x,
        int y, int z, int side, float hitX, float hitY, float hitZ, int metadata, CallbackInfoReturnable<Boolean> cir) {
        // When Forge is capturing snapshots, let the placement event handle the new hatch.
        if (cir.getReturnValueZ() && !world.captureBlockSnapshots && !world.restoringBlockSnapshots) {
            JointHatchPlacement.configurePlacedHatch(player, world, x, y, z);
        }
    }
}
