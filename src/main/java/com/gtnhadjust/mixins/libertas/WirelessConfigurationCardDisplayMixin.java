package com.gtnhadjust.mixins.libertas;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.libertas.WirelessCardDisplay;

import neuvillette.libertas.blocks.TileWirelessControlCenter;
import neuvillette.libertas.items.ItemWirelessConfigurationCard;

@Mixin(value = ItemWirelessConfigurationCard.class, remap = false)
public abstract class WirelessConfigurationCardDisplayMixin extends Item {

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (player.isSneaking() && !world.isRemote) WirelessCardDisplay.cycle(stack, player);
        return stack;
    }

    @Inject(method = "onItemUseFirst", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$cycleOnBlock(ItemStack stack, EntityPlayer player, World world, int x, int y, int z,
        int side, float hitX, float hitY, float hitZ, CallbackInfoReturnable<Boolean> cir) {
        if (!world.isRemote && player.isSneaking()
            && !(world.getTileEntity(x, y, z) instanceof TileWirelessControlCenter)) {
            WirelessCardDisplay.cycle(stack, player);
            cir.setReturnValue(true);
        }
    }

    @Inject(method = { "onItemUse", "func_77648_a" }, at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$consumeClientBlockUse(ItemStack stack, EntityPlayer player, World world, int x, int y,
        int z, int side, float hitX, float hitY, float hitZ, CallbackInfoReturnable<Boolean> cir) {
        // Suppress the client's fallback air-use packet after sending sneak-use on a block.
        if (player.isSneaking()) cir.setReturnValue(true);
    }
}
