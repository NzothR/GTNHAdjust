package com.gtnhadjust.mixins.terminal;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.gtnhadjust.terminal.FactoryThaumcraftIngredients;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xyp.gtneverreset.compat.nei.QuickTerminalRecipeTransferHandler;

import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.IRecipeHandler;

@Mixin(value = QuickTerminalRecipeTransferHandler.class, remap = false)
public abstract class QuickTerminalFactoryThaumcraftMixin {

    /** Filter before GTNR assigns recipe slots or checks the processing input limit. */
    @WrapOperation(
        method = "overlayRecipe",
        at = @At(
            value = "INVOKE",
            target = "Lcom/xyp/gtneverreset/compat/nei/TerminalRecipeIngredients;inputs(Lcodechicken/nei/recipe/IRecipeHandler;Ljava/util/List;Z)Ljava/util/List;"))
    private List<?> gtnhadjust$omitAspectInputs(IRecipeHandler recipe, List<PositionedStack> inputs,
        boolean fluidsFirst, Operation<List<?>> original) {
        if (!FactoryThaumcraftIngredients.isFactoryRecipe(recipe)) return original.call(recipe, inputs, fluidsFirst);
        List<PositionedStack> filtered = new ArrayList<>(inputs);
        filtered.removeIf(input -> input != null && FactoryThaumcraftIngredients.isAspectDisplay(input.item));
        return original.call(recipe, filtered, fluidsFirst);
    }
}
