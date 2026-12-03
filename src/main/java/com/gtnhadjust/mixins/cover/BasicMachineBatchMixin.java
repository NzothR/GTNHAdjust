package com.gtnhadjust.mixins.cover;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.gtnhadjust.cover.SingleblockBatch;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.util.GTRecipe;

@Mixin(value = MTEBasicMachine.class, remap = false)
public abstract class BasicMachineBatchMixin {

    @Shadow
    protected abstract ItemStack[] getAllInputs();

    @Shadow
    protected abstract ItemStack[] getAllOutputs();

    @WrapOperation(
        method = "checkRecipe(Z)I",
        at = @At(
            value = "INVOKE",
            target = "Lgregtech/api/metatileentity/implementations/MTEBasicMachine;calculateCustomOverclock(Lgregtech/api/util/GTRecipe;)V"),
        require = 1)
    private void gtnhadjust$batchShortRecipe(MTEBasicMachine machine, GTRecipe recipe, Operation<Void> original) {
        original.call(machine, recipe);
        if (SingleblockBatch.canBatch(machine, recipe)) {
            SingleblockBatch.extend(machine, recipe, getAllInputs(), getAllOutputs());
        }
    }
}
