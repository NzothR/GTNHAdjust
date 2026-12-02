package com.gtnhadjust.terminal;

import net.minecraft.item.ItemStack;

import codechicken.nei.recipe.IRecipeHandler;
import cpw.mods.fml.common.registry.GameRegistry;
import gregtech.nei.GTNEIDefaultHandler;

/** Identifies the NEI-only aspect inputs in the three GTNL factory recipe maps. */
public final class FactoryThaumcraftIngredients {

    private FactoryThaumcraftIngredients() {}

    public static boolean isFactoryRecipe(IRecipeHandler handler) {
        if (!(handler instanceof GTNEIDefaultHandler gt)) return false;
        return switch (gt.getRecipeMap().unlocalizedName) {
            case "gtnl.recipe.industrial_crucible", "gtnl.recipe.industrial_shaped_arcane_crafting", "gtnl.recipe.industrial_infusion_crafting" -> true;
            default -> false;
        };
    }

    public static boolean isAspectDisplay(ItemStack stack) {
        return stack != null && stack.getItem() == GameRegistry.findItem("aspectrecipeindex", "aspect");
    }
}
