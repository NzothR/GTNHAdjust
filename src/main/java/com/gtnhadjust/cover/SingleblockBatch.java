package com.gtnhadjust.cover;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.util.GTOreDictUnificator;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTUtility;

public final class SingleblockBatch {

    // Match the maximum duration targeted by GregTech's multiblock batch mode.
    private static final int MAX_BATCH_TICKS = 128;

    private SingleblockBatch() {}

    public static boolean canBatch(MTEBasicMachine machine, GTRecipe recipe) {
        if (machine.mMaxProgresstime <= 0 || machine.mMaxProgresstime > MAX_BATCH_TICKS / 2
            || recipe.mNeedsEmptyOutput
            || recipe.mSpecialValue == -200
            || recipe.mSpecialValue == -300) return false;
        MachineUpgradeCover.Upgrade upgrade = MachineUpgradeCover.installedOn(machine.getBaseMetaTileEntity());
        return upgrade != null && (upgrade.hasOverclock() || upgrade.speedMultiplier() > 1);
    }

    /** The original check has already reserved the first run and rolled its outputs. */
    public static void extend(MTEBasicMachine machine, GTRecipe recipe, ItemStack[] inputs, ItemStack[] outputSlots) {
        FluidStack[] fluids = { machine.getFillableStack() };
        int extra = MAX_BATCH_TICKS / machine.mMaxProgresstime - 1;
        ItemStack[] pending = machine.mOutputItems;
        int inventoryLimit = Math.min(64, machine.getInventoryStackLimit());
        for (int slot = 0; slot < pending.length; slot++) {
            if (recipe.getOutputChance(slot) <= 0) continue;
            ItemStack product = recipe.getOutput(slot);
            if (product == null || product.stackSize <= 0) continue;
            ItemStack unified = GTOreDictUnificator.get(true, product);
            ItemStack stored = outputSlots[slot];
            if (stored != null && !GTUtility.areStacksEqual(stored, unified)) return;
            int occupied = (stored == null ? 0 : stored.stackSize)
                + (pending[slot] == null ? 0 : pending[slot].stackSize);
            int limit = Math.min(inventoryLimit, unified.getMaxStackSize());
            extra = Math.min(extra, (limit - occupied) / product.stackSize);
            if (extra <= 0) return;
        }

        FluidStack product = recipe.getFluidOutput(0);
        if (product != null && product.amount > 0 && recipe.getFluidOutputChance(0) > 0) {
            FluidStack stored = machine.getDrainableStack();
            if (stored != null && !stored.isFluidEqual(product)) return;
            long occupied = (stored == null ? 0L : stored.amount)
                + (machine.mOutputFluid == null ? 0L : machine.mOutputFluid.amount);
            extra = (int) Math.min(extra, (machine.getCapacity() - occupied) / product.amount);
            if (extra <= 0) return;
        }

        extra = Math.min(extra, (int) recipe.maxParallelCalculatedByInputs(extra, fluids, inputs));
        if (extra <= 0) return;
        recipe.consumeInput(extra, fluids, inputs);
        for (int slot = 0; slot < pending.length; slot++) {
            if (recipe.getOutputChance(slot) <= 0) continue;
            ItemStack output = recipe.getOutput(slot);
            if (output == null || output.stackSize <= 0) continue;
            int count = rollCount(machine.getBaseMetaTileEntity(), recipe.getOutputChance(slot), extra);
            if (count <= 0) continue;
            if (pending[slot] == null) {
                output.stackSize *= count;
                pending[slot] = output;
            } else {
                pending[slot].stackSize += output.stackSize * count;
            }
        }
        if (product != null && product.amount > 0 && recipe.getFluidOutputChance(0) > 0) {
            int count = rollCount(machine.getBaseMetaTileEntity(), recipe.getFluidOutputChance(0), extra);
            if (count > 0) {
                if (machine.mOutputFluid == null) {
                    product.amount *= count;
                    machine.mOutputFluid = product;
                } else {
                    machine.mOutputFluid.amount += product.amount * count;
                }
            }
        }
        machine.mMaxProgresstime *= extra + 1;
    }

    private static int rollCount(IGregTechTileEntity tile, int chance, int runs) {
        if (chance >= 10000) return runs;
        int count = 0;
        for (int run = 0; run < runs; run++) {
            if (tile.getRandomNumber(10000) < chance) count++;
        }
        return count;
    }
}
