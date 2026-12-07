package com.gtnhadjust.terminal;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import com.github.bsideup.jabel.Desugar;
import com.gtnhadjust.GTNHAdjust;

import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEStack;

public final class PatternDuplicates {

    private static final ThreadLocal<ItemStack> CHECKED_UPLOAD = new ThreadLocal<>();

    private PatternDuplicates() {}

    /** Only bypasses the redundant scan while the index-checked stack is being placed by the terminal. */
    public static void beginCheckedUpload(ItemStack pattern) {
        CHECKED_UPLOAD.set(pattern);
    }

    public static boolean isCheckedUpload(ItemStack pattern) {
        return CHECKED_UPLOAD.get() == pattern;
    }

    public static void endCheckedUpload() {
        CHECKED_UPLOAD.remove();
    }

    @Desugar
    public record Outputs(int slots, Set<NBTTagCompound> kinds) {}

    /** Counts populated slots separately from distinct output identities. */
    public static Outputs outputs(ItemStack pattern, World world) {
        if (pattern == null || world == null || !(pattern.getItem() instanceof ICraftingPatternItem)) return null;
        try {
            ICraftingPatternDetails details = ((ICraftingPatternItem) pattern.getItem())
                .getPatternForItem(pattern, world);
            IAEStack<?>[] outputs = details == null ? null : details.getAEOutputs();
            if (outputs == null) return null;
            Set<NBTTagCompound> kinds = new HashSet<>();
            int slots = 0;
            for (IAEStack<?> output : outputs) {
                if (output == null || output.getStackSize() <= 0) continue;
                slots++;
                IAEStack<?> normalized = output.copy()
                    .reset()
                    .setStackSize(1);
                kinds.add(normalized.toNBTGeneric());
            }
            return new Outputs(slots, kinds);
        } catch (RuntimeException failure) {
            if (GTNHAdjust.terminalDebug)
                GTNHAdjust.LOG.info("Quick terminal: could not decode pattern outputs for duplicate check", failure);
            return null;
        }
    }

    public static boolean contains(IInventory inventory, int excludeSlot, ItemStack candidate, World world) {
        if (inventory == null) return false;
        Outputs wanted = outputs(candidate, world);
        if (wanted == null || wanted.slots() == 0) return false;
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            if (i == excludeSlot) continue;
            Outputs existing = outputs(inventory.getStackInSlot(i), world);
            if (existing != null && wanted.kinds()
                .equals(existing.kinds())) return true;
        }
        return false;
    }
}
