package com.gtnhadjust.machine.mineralintegrator;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import com.gtnhadjust.machine.infinitedivinity.InfiniteFilterCard.Rule;

import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IItemList;
import appeng.util.item.AEFluidStack;
import appeng.util.item.AEItemStack;

@SuppressWarnings("unchecked")
final class MineralInfiniteProducts {

    final IItemList<IAEItemStack> items = StorageChannel.ITEMS.createPrimitiveList();
    final IItemList<IAEFluidStack> fluids = StorageChannel.FLUIDS.createPrimitiveList();
    final int chanceTypes;

    MineralInfiniteProducts(Set<MineralRecipes.DimensionRecipes> markers, Set<Integer> circuits, List<Rule> filters) {
        var itemChances = new HashMap<IAEItemStack, Integer>();
        var fluidChances = new HashMap<IAEFluidStack, Integer>();
        for (var marker : markers) {
            Rule rule = Rule.select(filters, marker);
            for (int circuit : circuits) {
                var recipe = marker.recipe(circuit);
                if (recipe == null) continue;
                for (int i = 0; i < recipe.mOutputs.length; i++) {
                    ItemStack output = recipe.mOutputs[i];
                    addChance(
                        itemChances,
                        output == null || rule != null && !rule.allows(output) ? null : AEItemStack.create(output),
                        recipe.getOutputChance(i));
                }
                for (int i = 0; i < recipe.mFluidOutputs.length; i++) {
                    FluidStack output = recipe.mFluidOutputs[i];
                    addChance(
                        fluidChances,
                        output == null || rule != null && !rule.allows(output) ? null : AEFluidStack.create(output),
                        recipe.getFluidOutputChance(i));
                }
            }
        }
        chanceTypes = fill(items, itemChances) + fill(fluids, fluidChances);
    }

    boolean isEmpty() {
        return items.isEmpty() && fluids.isEmpty();
    }

    private static <T extends IAEStack<T>> void addChance(Map<T, Integer> products, T stack, int chance) {
        if (stack != null && chance > 0) products.merge(stack, chance, Math::max);
    }

    private static <T extends IAEStack<T>> int fill(IItemList<T> list, Map<T, Integer> chances) {
        int probabilistic = 0;
        for (var entry : chances.entrySet()) {
            list.add(
                entry.getKey()
                    .copy()
                    .setStackSize(MineralMEHatch.INFINITE_STOCK));
            if (entry.getValue() < 10000) probabilistic++;
        }
        return probabilistic;
    }
}
