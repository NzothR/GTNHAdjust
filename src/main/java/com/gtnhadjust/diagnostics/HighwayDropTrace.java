package com.gtnhadjust.diagnostics;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

import net.minecraft.item.ItemStack;

import com.gtnhadjust.GTNHAdjust;
import com.science.gtnl.common.machine.multiblock.wireless.HighwayToHell;

import cpw.mods.fml.common.registry.GameRegistry;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.util.GTRecipe;

public final class HighwayDropTrace {

    private static final ThreadLocal<Map<String, Long>> INSERTED = new ThreadLocal<>();

    private HighwayDropTrace() {}

    /** Identifies equipped output candidates, their chance and whether they reached the roll. */
    public static void roll(HighwayToHell machine, GTRecipe recipe, ItemStack[] eligible, ItemStack[] rolled,
        int parallel, double chanceMultiplier) {
        IGregTechTileEntity tile = machine.getBaseMetaTileEntity();
        if (!tile.isServerSide()) return;
        ItemStack input = recipe.mInputs.length > 0 ? recipe.mInputs[0] : null;
        String mob = input != null && input.hasTagCompound() ? input.getTagCompound()
            .getString("mobType") : "?";
        var candidates = new StringJoiner(", ", "[", "]");
        if (recipe.mOutputs != null) {
            for (int i = 0; i < recipe.mOutputs.length; i++) {
                var stack = recipe.mOutputs[i];
                if (stack == null || stack.getMaxDamage() <= 0) continue;
                candidates.add(
                    describe(stack) + " chance="
                        + recipe.getOutputChance(i)
                        + "/10000"
                        + " eligible="
                        + (i < eligible.length && eligible[i] != null));
            }
        }
        GTNHAdjust.LOG.info(
            "[HighwayDrops] {} roll mob={} parallel={} chanceMultiplier={} candidates={} rolled={}",
            location(tile),
            mob,
            parallel,
            chanceMultiplier,
            candidates,
            equipment(rolled));
    }

    /** Starts counting actual output transactions for one machine completion. */
    public static void beginEjection() {
        INSERTED.set(new LinkedHashMap<>());
    }

    public static void recordInsertion(ItemStack stack, int count) {
        var inserted = INSERTED.get();
        if (inserted != null && count > 0 && stack.getMaxDamage() > 0) {
            inserted.merge(itemKey(stack), (long) count, Long::sum);
        }
    }

    public static void endEjection(HighwayToHell machine, List<ItemStack> outputs) {
        var inserted = INSERTED.get();
        INSERTED.remove();
        GTNHAdjust.LOG.info(
            "[HighwayDrops] {} eject offered={} acceptedByTransactions={}",
            location(machine.getBaseMetaTileEntity()),
            equipment(outputs.toArray(new ItemStack[0])),
            inserted);
    }

    private static String equipment(ItemStack[] stacks) {
        var equipment = new StringJoiner(", ", "[", "]");
        if (stacks != null) {
            for (ItemStack stack : stacks) {
                if (stack != null && stack.getMaxDamage() > 0) equipment.add(describe(stack));
            }
        }
        return equipment.toString();
    }

    private static String describe(ItemStack stack) {
        return itemKey(stack) + " x" + stack.stackSize;
    }

    private static String itemKey(ItemStack stack) {
        return GameRegistry.findUniqueIdentifierFor(stack.getItem()) + "@" + stack.getItemDamage();
    }

    private static String location(IGregTechTileEntity tile) {
        return "dim=" + tile.getWorld().provider.dimensionId
            + " @"
            + tile.getXCoord()
            + ","
            + tile.getYCoord()
            + ","
            + tile.getZCoord()
            + " tick="
            + tile.getWorld()
                .getTotalWorldTime();
    }
}
