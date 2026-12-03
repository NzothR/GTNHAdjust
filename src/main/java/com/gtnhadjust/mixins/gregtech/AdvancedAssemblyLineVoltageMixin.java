package com.gtnhadjust.mixins.gregtech;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ggfab.mte.MTEAdvAssLine;
import gregtech.api.metatileentity.implementations.MTEExtendedPowerMultiBlockBase;
import gregtech.api.util.GTUtility;

@Mixin(value = MTEAdvAssLine.class, remap = false)
public abstract class AdvancedAssemblyLineVoltageMixin extends MTEExtendedPowerMultiBlockBase<MTEAdvAssLine> {

    @Shadow
    private long inputVoltage;

    protected AdvancedAssemblyLineVoltageMixin(int id, String name, String regionalName) {
        super(id, name, regionalName);
    }

    /** Applies GT's combined hatch voltage before the line compares its old and new power limits. */
    @Inject(
        method = "checkMachine(Lgregtech/api/interfaces/tileentity/IGregTechTileEntity;Lnet/minecraft/item/ItemStack;Ljava/util/List;)V",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V",
            shift = At.Shift.AFTER),
        require = 1)
    private void gtnhadjust$combineInputVoltage(CallbackInfo ci) {
        if (mEnergyHatches.size() + mExoticEnergyHatches.size() > 1) {
            inputVoltage = GTUtility.roundUpVoltage(getMaxInputVoltage());
        }
    }
}
