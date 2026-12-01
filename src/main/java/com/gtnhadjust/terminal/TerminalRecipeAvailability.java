package com.gtnhadjust.terminal;

import net.minecraft.item.ItemStack;

import com.gtnhadjust.compat.GtnrToolPatterns;

import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.StackInfo;
import gregtech.nei.GTNEIDefaultHandler.FixedPositionedStack;

/** Determines whether a recipe input slot can use a built-in GTNR tool. */
public final class TerminalRecipeAvailability {

    private TerminalRecipeAvailability() {}

    public static boolean isVirtualTool(PositionedStack slot) {
        if (slot == null || slot.item == null || StackInfo.isFluidDisplayItem(slot.item)) return false;
        boolean nonConsumed = slot instanceof FixedPositionedStack fixed ? fixed.isInput() && fixed.realStackSize == 0
            : slot.item.stackSize == 0;
        if (!nonConsumed) return false;
        for (ItemStack candidate : slot.items) {
            if (candidate != null && GtnrToolPatterns.builtIn(candidate)) return true;
        }
        return false;
    }
}
