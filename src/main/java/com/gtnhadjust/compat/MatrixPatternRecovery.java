package com.gtnhadjust.compat;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants.NBT;

import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEItemStack;
import appeng.items.misc.ItemEncodedPattern;
import appeng.util.Platform;

/** Clears a stale AE2 flag only when the encoded crafting output can be reproduced exactly. */
public final class MatrixPatternRecovery {

    private MatrixPatternRecovery() {}

    public static int recover(Iterable<ItemStack> inventory, World world) {
        int repaired = 0;
        for (ItemStack stack : inventory) {
            if (stack.getItem()
                .getClass() != ItemEncodedPattern.class || !stack.hasTagCompound()) continue;
            NBTTagCompound original = stack.getTagCompound();
            if (!original.getBoolean("InvalidPattern") || !original.getBoolean("crafting")) continue;
            if (matchesSavedOutput(stack, world)) {
                // Keep the stored stack and every other tag, including the original encoding metadata.
                original.removeTag("InvalidPattern");
                repaired++;
            }
        }
        return repaired;
    }

    private static boolean matchesSavedOutput(ItemStack stack, World world) {
        NBTTagCompound original = stack.getTagCompound();
        var outputs = original.getTagList("out", NBT.TAG_COMPOUND);
        if (original.getTagList("in", NBT.TAG_COMPOUND)
            .tagCount() != 9 || outputs.tagCount() != 1) return false;
        NBTTagCompound outputTag = outputs.getCompoundTagAt(0);
        ItemStack expected = Platform.loadItemStackFromNBT(outputTag);
        if (expected == null) return false;
        long expectedCount = expected.stackSize == 0 ? outputTag.getLong("Cnt") : expected.stackSize;
        if (expectedCount <= 0) return false;

        ItemStack probe = stack.copy();
        probe.getTagCompound()
            .removeTag("InvalidPattern");
        ICraftingPatternDetails details = ((ItemEncodedPattern) stack.getItem()).getPatternForItem(probe, world);
        if (details == null || !details.isCraftable()) return false;
        IAEItemStack[] actual = details.getOutputs();
        if (actual.length != 1 || actual[0] == null || actual[0].getStackSize() != expectedCount) return false;
        ItemStack result = actual[0].getItemStack();
        return expected.isItemEqual(result) && ItemStack.areItemStackTagsEqual(expected, result);
    }
}
