package com.gtnhadjust.mixins.libertas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import neuvillette.libertas.machines.MTEHatchLinkedWirelessEnergy;
import neuvillette.libertas.wireless.WirelessPowerProfile;

@Mixin(value = MTEHatchLinkedWirelessEnergy.class, remap = false)
public interface LinkedWirelessHatchProfileAccessor {

    @Invoker("profile")
    WirelessPowerProfile gtnhadjust$getProfile();
}
