package com.gtnhadjust.machine.jointwireless;

import com.github.bsideup.jabel.Desugar;

@Desugar
public record JointPowerSnapshot(JointEnergyHatch hatch, long voltage, long amperage) {

    public boolean hasChanged() {
        if (!hatch.isValid()) return true;
        WirelessPowerProfile profile = hatch.profile();
        return voltage != profile.voltage || amperage != profile.amperage;
    }
}
