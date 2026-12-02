package com.gtnhadjust.mixins.gtnl;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.gtnhadjust.diagnostics.HighwayDropTrace;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import gregtech.api.interfaces.IOutputBusTransaction;

@Mixin(targets = "gregtech.api.util.ItemEjectionHelper$ItemParallelData", remap = false)
public abstract class HighwayOutputTransactionTraceMixin {

    /** Measures how many items each output transaction accepts, even in a voiding mode. */
    @WrapOperation(
        method = "storePartial",
        at = @At(
            value = "INVOKE",
            target = "Lgregtech/api/interfaces/IOutputBusTransaction;storePartial(Ljava/lang/Object;Ljava/lang/Object;JJ)Z"))
    private boolean gtnhadjust$trackInsertion(IOutputBusTransaction transaction, Object id, Object stack, long total,
        long perParallel, Operation<Boolean> original) {
        ItemStack item = (ItemStack) stack;
        int offered = item.stackSize;
        boolean result = original.call(transaction, id, stack, total, perParallel);
        HighwayDropTrace.recordInsertion(item, offered - item.stackSize);
        return result;
    }
}
