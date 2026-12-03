package com.gtnhadjust.mixins.cover;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import gregtech.api.util.OverclockCalculator;

@Mixin(value = OverclockCalculator.class, remap = false)
public interface OverclockCalculatorAccessor {

    @Accessor("eutModifier")
    double gtnhadjust$getEUtModifier();

    @Accessor("durationModifier")
    double gtnhadjust$getDurationModifier();
}
