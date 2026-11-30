package com.gtnhadjust.projector;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidContainerItem;

import com.gtnhadjust.structurelib.AeAutoPlaceItemSource;

import cpw.mods.fml.common.Loader;
import gregtech.api.util.GTUtility;

public final class ProjectorFluids {

    private ProjectorFluids() {}

    static Fluid of(Block block) {
        if (block == Blocks.flowing_water || block == Blocks.water) return FluidRegistry.WATER;
        if (block == Blocks.flowing_lava || block == Blocks.lava) return FluidRegistry.LAVA;
        return FluidRegistry.lookupFluidForBlock(block);
    }

    static int available(EntityPlayerMP player, FluidStack fluid, int maximum) {
        int amount = Loader.isModLoaded("appliedenergistics2")
            ? AeAutoPlaceItemSource.availableFluid(player, fluid, maximum) / 1000 * 1000
            : 0;
        for (ItemStack stack : player.inventory.mainInventory) {
            FluidStack contained = stack == null ? null : GTUtility.getFluidForFilledItem(stack, true);
            if (contained == null || !contained.isFluidEqual(fluid)) continue;
            long capacity = stack.getItem() instanceof IFluidContainerItem ? contained.amount / 1000 * 1000
                : contained.amount == 1000 ? 1000 : 0;
            amount = (int) Math.min(maximum, amount + capacity * stack.stackSize);
        }
        return amount;
    }

    /** A source takes one bucket from AE first, then from a compatible carried container. */
    public static boolean take(EntityPlayerMP player, FluidStack wanted, boolean simulate) {
        if (Loader.isModLoaded("appliedenergistics2") && AeAutoPlaceItemSource.takeFluid(player, wanted, simulate))
            return true;
        for (int slot = 0; slot < player.inventory.mainInventory.length; slot++) {
            ItemStack stack = player.inventory.mainInventory[slot];
            if (stack == null) continue;
            ItemStack result = stack.copy();
            result.stackSize = 1;
            if (result.getItem() instanceof IFluidContainerItem container) {
                FluidStack drained = container.drain(result, wanted.amount, false);
                if (drained == null || drained.amount != wanted.amount || !drained.isFluidEqual(wanted)) continue;
                if (!simulate) container.drain(result, wanted.amount, true);
            } else {
                FluidStack contained = GTUtility.getFluidForFilledItem(result, true);
                if (contained == null || contained.amount != wanted.amount || !contained.isFluidEqual(wanted)) continue;
                result = GTUtility.getContainerForFilledItem(result, false);
            }
            if (!simulate) replaceOne(player, slot, result);
            return true;
        }
        return false;
    }

    /** Returns only the remainder the AE network did not accept to carried fluid containers. */
    public static void recover(EntityPlayerMP player, FluidStack fluid) {
        FluidStack remaining = fluid.copy();
        if (Loader.isModLoaded("appliedenergistics2"))
            remaining.amount = AeAutoPlaceItemSource.returnFluidToNetwork(player, remaining);
        for (int slot = 0; remaining.amount > 0 && slot < player.inventory.mainInventory.length; slot++) {
            ItemStack stack = player.inventory.mainInventory[slot];
            if (stack == null) continue;
            ItemStack one = stack.copy();
            one.stackSize = 1;
            ItemStack filled = one;
            int amount;
            if (one.getItem() instanceof IFluidContainerItem container) {
                amount = container.fill(one, remaining.copy(), true);
            } else {
                filled = FluidContainerRegistry.fillFluidContainer(remaining, one);
                if (filled == null) continue;
                amount = FluidContainerRegistry.getContainerCapacity(filled);
            }
            if (amount <= 0 || amount > remaining.amount) continue;
            remaining.amount -= amount;
            replaceOne(player, slot, filled);
            if (stack.stackSize > 0 && player.inventory.mainInventory[slot] == stack) slot--;
        }
    }

    private static void replaceOne(EntityPlayerMP player, int slot, ItemStack remainder) {
        ItemStack old = player.inventory.mainInventory[slot];
        if (--old.stackSize == 0) player.inventory.mainInventory[slot] = remainder;
        else if (remainder != null && !player.inventory.addItemStackToInventory(remainder))
            player.dropPlayerItemWithRandomChoice(remainder, false);
        player.inventory.markDirty();
    }
}
