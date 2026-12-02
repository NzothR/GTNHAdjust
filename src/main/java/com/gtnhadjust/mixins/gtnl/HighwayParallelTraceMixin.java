package com.gtnhadjust.mixins.gtnl;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhadjust.diagnostics.HighwayDropTrace;
import com.science.gtnl.common.machine.multiblock.wireless.HighwayToHell;
import com.science.gtnl.utils.recipes.GTNLParallelHelper;

import gregtech.api.interfaces.tileentity.IVoidable;
import gregtech.api.util.GTRecipe;

@Mixin(value = GTNLParallelHelper.class, remap = false)
public abstract class HighwayParallelTraceMixin {

    @Shadow
    public IVoidable machine;
    @Shadow
    public GTRecipe recipe;
    @Shadow
    public int currentParallel;
    @Shadow
    public double chanceMultiplier;
    @Shadow
    public ItemStack[] itemOutputs;

    /** Traces the recipe and actual roll after GTNL has truncated outputs and applied its bonuses. */
    @Inject(method = "calculateItemOutputs", at = @At("RETURN"))
    private void gtnhadjust$traceRoll(ItemStack[] eligible, CallbackInfo ci) {
        if (machine instanceof HighwayToHell highway) {
            HighwayDropTrace.roll(highway, recipe, eligible, itemOutputs, currentParallel, chanceMultiplier);
        }
    }
}
