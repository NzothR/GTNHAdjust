package com.gtnhadjust.mixins.gtnr;

import java.util.ArrayList;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

import com.gtnhadjust.machine.gtnr.OfflinePatternProcessing;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import gregtech.api.logic.ProcessingLogic;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.common.tileentities.machines.IDualInputHatch;

@Mixin(value = MTEMultiBlockBase.class, remap = false)
public abstract class OfflinePatternInputsMixin {

    @Shadow
    @Final
    protected ProcessingLogic processingLogic;

    /** The offline sweep only takes materials from ordinary input buses and hatches. */
    @ModifyExpressionValue(
        method = "doCheckRecipe",
        at = @At(
            value = "FIELD",
            target = "Lgregtech/api/metatileentity/implementations/MTEMultiBlockBase;mDualInputHatches:Ljava/util/ArrayList;"),
        require = 2)
    private ArrayList<IDualInputHatch> gtnhadjust$skipBufferedInputs(ArrayList<IDualInputHatch> hatches) {
        return processingLogic instanceof OfflinePatternProcessing offline && offline.isOfflinePass()
            ? new ArrayList<>()
            : hatches;
    }

    /** Reuse native color matching and input separation for each offline pattern attempt. */
    @WrapOperation(
        method = "doCheckRecipe",
        at = @At(
            value = "INVOKE",
            target = "Lgregtech/api/logic/ProcessingLogic;process()Lgregtech/api/recipe/check/CheckRecipeResult;"),
        slice = @Slice(
            from = @At(
                value = "INVOKE",
                target = "Lgregtech/api/metatileentity/implementations/MTEMultiBlockBase;checkRecipeForCustomHatches(Lgregtech/api/recipe/check/CheckRecipeResult;)Lgregtech/api/recipe/check/CheckRecipeResult;")),
        require = 1)
    private CheckRecipeResult gtnhadjust$matchOfflinePatterns(ProcessingLogic logic,
        Operation<CheckRecipeResult> original) {
        return logic instanceof OfflinePatternProcessing offline
            ? offline.processOrdinaryInputs(() -> original.call(logic))
            : original.call(logic);
    }
}
