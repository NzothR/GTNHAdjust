package com.gtnhadjust.mixins.libertas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.science.gtnl.common.machine.multiMachineBase.MultiMachineBase;

import gregtech.api.enums.GTValues;
import gregtech.api.metatileentity.implementations.MTEHatch;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.util.GTUtility;
import neuvillette.libertas.machines.MTEHatchLinkedWirelessEnergy;

@Mixin(value = MultiMachineBase.class, remap = false)
public abstract class GtnlLinkedWirelessVoltageMixin {

    @Inject(method = "checkEnergyHatchTier", at = @At("RETURN"), cancellable = true, require = 1)
    private void gtnhadjust$checkLinkedTier(CallbackInfoReturnable<Integer> cir) {
        MTEMultiBlockBase machine = (MTEMultiBlockBase) (Object) this;
        int tier = cir.getReturnValueI();
        for (MTEHatchEnergy hatch : GTUtility.validMTEList(machine.mEnergyHatches)) {
            if (hatch instanceof MTEHatchLinkedWirelessEnergy linked) {
                tier = Math.max(tier, linked.getTierForStructure());
            }
        }
        cir.setReturnValue(tier);
    }

    // Linked voltage can change after the structure has cached its hatch tier.
    @Inject(method = "getMachineVoltageLimit", at = @At("RETURN"), cancellable = true, require = 1)
    private void gtnhadjust$readLiveLinkedVoltage(CallbackInfoReturnable<Long> cir) {
        MTEMultiBlockBase machine = (MTEMultiBlockBase) (Object) this;
        boolean hasLinkedHatch = false;
        long maximum = 0;
        for (MTEHatchEnergy hatch : GTUtility.validMTEList(machine.mEnergyHatches)) {
            if (hatch instanceof MTEHatchLinkedWirelessEnergy linked) {
                hasLinkedHatch = true;
                maximum = Math.max(maximum, linked.maxEUInput());
            } else {
                maximum = Math.max(maximum, GTValues.V[hatch.mTier]);
            }
        }
        if (!hasLinkedHatch) return;
        for (MTEHatch hatch : GTUtility.validMTEList(machine.getExoticEnergyHatches())) {
            maximum = Math.max(maximum, GTValues.V[hatch.mTier]);
        }
        cir.setReturnValue(maximum);
    }
}
