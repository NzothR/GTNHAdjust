package com.gtnhadjust.mixins.gtnr;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.compat.JointFactoryPlacer;
import com.xyp.gtneverreset.common.machine.multiblock.UniversalJointFactory;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.common.blocks.ItemMachines;

@Mixin(value = ItemMachines.class, remap = false)
public abstract class JointFactoryPlacerMixin {

    /** Records the placer before later GregTech ownership changes can affect research checks. */
    @Inject(method = "placeBlockAt", at = @At("RETURN"))
    private void gtnhadjust$recordFactoryPlacer(ItemStack stack, EntityPlayer player, World world, int x, int y, int z,
        int side, float hitX, float hitY, float hitZ, int meta, CallbackInfoReturnable<Boolean> cir) {
        if (world.isRemote || player == null || !cir.getReturnValue()) return;
        TileEntity placed = world.getTileEntity(x, y, z);
        if (placed instanceof IGregTechTileEntity tile
            && tile.getMetaTileEntity() instanceof UniversalJointFactory factory) {
            ((JointFactoryPlacer) (Object) factory).gtnhadjust$setPlacer(player.getCommandSenderName());
        }
    }
}
