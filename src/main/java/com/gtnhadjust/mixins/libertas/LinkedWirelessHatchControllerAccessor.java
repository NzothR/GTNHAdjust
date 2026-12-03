package com.gtnhadjust.mixins.libertas;

import java.util.UUID;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import neuvillette.libertas.machines.MTEHatchLinkedWirelessEnergy;

@Mixin(value = MTEHatchLinkedWirelessEnergy.class, remap = false)
public interface LinkedWirelessHatchControllerAccessor {

    @Accessor("controllerId")
    UUID gtnhadjust$getControllerId();
}
