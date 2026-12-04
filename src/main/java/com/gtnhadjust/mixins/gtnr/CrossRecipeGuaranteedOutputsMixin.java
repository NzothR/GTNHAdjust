package com.gtnhadjust.mixins.gtnr;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeProcessingLogic;

import gregtech.api.util.GTRecipe;

@Mixin(value = CrossRecipeProcessingLogic.class, remap = false)
public abstract class CrossRecipeGuaranteedOutputsMixin {

    /**
     * Preserve slot indices for chance lookup and omit chance outputs from the batch matcher.
     * The first field read is the null check. Older GTNR versions have no batch matcher.
     */
    @Redirect(
        method = "patternBatches(Lgregtech/api/util/GTRecipe;)J",
        at = @At(
            value = "FIELD",
            target = "Lgregtech/api/util/GTRecipe;mOutputs:[Lnet/minecraft/item/ItemStack;",
            opcode = Opcodes.GETFIELD,
            ordinal = 1),
        require = 0)
    private ItemStack[] gtnhadjust$guaranteedPatternOutputs(GTRecipe recipe) {
        ItemStack[] outputs = recipe.mOutputs;
        if (recipe.mOutputChances == null) return outputs;
        ItemStack[] guaranteed = outputs;
        for (int i = 0; i < outputs.length; i++) {
            if (outputs[i] == null || recipe.getOutputChance(i) >= 10000) continue;
            if (guaranteed == outputs) guaranteed = outputs.clone();
            guaranteed[i] = null;
        }
        return guaranteed;
    }

    /** Apply the same batch-matching rule to fluid byproducts. */
    @Redirect(
        method = "patternBatches(Lgregtech/api/util/GTRecipe;)J",
        at = @At(
            value = "FIELD",
            target = "Lgregtech/api/util/GTRecipe;mFluidOutputs:[Lnet/minecraftforge/fluids/FluidStack;",
            opcode = Opcodes.GETFIELD,
            ordinal = 1),
        require = 0)
    private FluidStack[] gtnhadjust$guaranteedPatternFluids(GTRecipe recipe) {
        FluidStack[] outputs = recipe.mFluidOutputs;
        if (recipe.mFluidOutputChances == null) return outputs;
        FluidStack[] guaranteed = outputs;
        for (int i = 0; i < outputs.length; i++) {
            if (outputs[i] == null || recipe.getFluidOutputChance(i) >= 10000) continue;
            if (guaranteed == outputs) guaranteed = outputs.clone();
            guaranteed[i] = null;
        }
        return guaranteed;
    }
}
