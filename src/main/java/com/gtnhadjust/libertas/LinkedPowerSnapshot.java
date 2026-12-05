package com.gtnhadjust.libertas;

import com.github.bsideup.jabel.Desugar;
import com.gtnhadjust.mixins.libertas.LinkedWirelessHatchProfileAccessor;

import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import neuvillette.libertas.wireless.WirelessPowerProfile;

@Desugar
public record LinkedPowerSnapshot(MTEHatchEnergy hatch, long voltage, long amperage) {

    public boolean hasChanged() {
        if (!hatch.isValid()) return true;
        WirelessPowerProfile profile = ((LinkedWirelessHatchProfileAccessor) hatch).gtnhadjust$getProfile();
        return voltage != profile.voltage || amperage != profile.amperage;
    }
}
