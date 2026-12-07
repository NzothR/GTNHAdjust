package com.gtnhadjust.mixins.gtnr;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.gtnhadjust.machine.gtnr.OfflinePatternProcessing;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xyp.gtneverreset.common.machine.multiMachineBase.GTNRMultiBlockBase;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadTask;

import gregtech.api.metatileentity.implementations.MTEExtendedPowerMultiBlockBase;
import gregtech.api.recipe.check.CheckRecipeResult;

@Mixin(value = GTNRMultiBlockBase.class, remap = false)
public abstract class OfflinePatternSchedulingMixin<T extends GTNRMultiBlockBase<T>>
    extends MTEExtendedPowerMultiBlockBase<T> {

    protected OfflinePatternSchedulingMixin(String name) {
        super(name);
    }

    @Shadow
    protected abstract long remainingPower();

    /** The normal GTNR scheduler reaches this call after checking buffered orders. */
    @WrapOperation(
        method = "doCheckRecipe",
        at = @At(
            value = "INVOKE",
            target = "Lcom/xyp/gtneverreset/common/machine/multiMachineBase/GTNRMultiBlockBase;checkNativeInputs()Lgregtech/api/recipe/check/CheckRecipeResult;"),
        require = 1)
    private CheckRecipeResult gtnhadjust$preferOfflinePatterns(GTNRMultiBlockBase<?> controller,
        Operation<CheckRecipeResult> original) {
        return processingLogic instanceof OfflinePatternProcessing offline
            ? offline.checkNativeInputs(() -> original.call(controller), remainingPower())
            : original.call(controller);
    }

    /** Attach the identity when GTNR publishes a task after successful input consumption. */
    @WrapOperation(
        method = "checkProcessing",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
        require = 1)
    private Object gtnhadjust$tagOfflineTask(Map<?, ?> tasks, Object slot, Object task, Operation<Object> original) {
        if (processingLogic instanceof OfflinePatternProcessing offline) offline.tagTask((RecipeThreadTask) task);
        return original.call(tasks, slot, task);
    }
}
