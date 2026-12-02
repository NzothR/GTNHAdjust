package com.gtnhadjust.mixins.thaumcraft;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;

import com.gtnhadjust.thaumcraft.AeThaumometerScan;

import appeng.tile.misc.TileInterface;
import thaumcraft.common.items.relics.ItemThaumometer;

@Mixin(value = ItemThaumometer.class, remap = false)
public abstract class ThaumometerAeScanMixin extends Item {

    /** Forge sends the ordinary block interaction to the server before this item starts a network scan. */
    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (!world.isRemote && player instanceof EntityPlayerMP server
            && player.isSneaking()
            && world.getTileEntity(x, y, z) instanceof TileInterface meInterface) {
            return AeThaumometerScan.start(server, meInterface);
        }
        return super.onItemUseFirst(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
    }
}
