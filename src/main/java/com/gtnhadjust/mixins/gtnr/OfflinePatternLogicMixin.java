package com.gtnhadjust.mixins.gtnr;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.machine.gtnr.OfflinePatternProcessing;
import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeMultiblockBase;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadProcessingLogic;

@Mixin(value = CrossRecipeMultiblockBase.class, remap = false)
public abstract class OfflinePatternLogicMixin {

    /** Use the offline-aware logic only for the refinery and joint factory. */
    @Inject(method = "createRecipeThreadProcessingLogic", at = @At("HEAD"), cancellable = true)
    private void gtnhadjust$createOfflinePatternLogic(CallbackInfoReturnable<RecipeThreadProcessingLogic> cir) {
        var controller = (CrossRecipeMultiblockBase<?>) (Object) this;
        if (OfflinePatternProcessing.supports(controller)) cir.setReturnValue(new OfflinePatternProcessing(controller));
    }
}
