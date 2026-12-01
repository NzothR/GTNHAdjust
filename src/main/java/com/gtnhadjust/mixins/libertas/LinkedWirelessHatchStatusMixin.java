package com.gtnhadjust.mixins.libertas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import neuvillette.libertas.machines.MTEHatchLinkedWirelessEnergy;

@Mixin(value = MTEHatchLinkedWirelessEnergy.class, remap = false)
public class LinkedWirelessHatchStatusMixin {

    @ModifyConstant(method = "statusText", constant = @Constant(stringValue = "libertas.wireless.paused"), require = 1)
    private String gtnhadjust$pausedStatus(String key) {
        return "gtnhadjust.libertas.wireless.paused";
    }
}
