package com.gtnhadjust.mixins.cover;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.gtnhadjust.cover.MachineUpgradeCover;
import com.gtnhadjust.cover.MachineUpgradeCover.Upgrade;

import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.util.OverclockCalculator;

@Mixin(value = MTEBasicMachine.class, remap = false)
public abstract class BasicMachineUpgradeMixin {

    @Redirect(
        method = { "calculateCustomOverclock", "calculateOverclockedNess" },
        at = @At(
            value = "INVOKE",
            target = "Lgregtech/api/util/OverclockCalculator;calculate()Lgregtech/api/util/OverclockCalculator;"),
        require = 2)
    private OverclockCalculator gtnhadjust$applyUpgradeCovers(OverclockCalculator calculator) {
        MTEBasicMachine machine = (MTEBasicMachine) (Object) this;
        Upgrade upgrade = MachineUpgradeCover.installedOn(machine.getBaseMetaTileEntity());
        if (upgrade != null) {
            OverclockCalculatorAccessor modifiers = (OverclockCalculatorAccessor) calculator;
            calculator.setEUtDiscount(modifiers.gtnhadjust$getEUtModifier() * upgrade.energyMultiplier());
            calculator.setDurationModifier(modifiers.gtnhadjust$getDurationModifier() / upgrade.speedMultiplier());
            if (upgrade.timeReduction() > 0) {
                calculator.setNoOverclock(false)
                    .setDurationDecreasePerOC(upgrade.timeReduction())
                    .setEUtIncreasePerOC(upgrade.powerIncrease());
            }
        }
        return calculator.calculate();
    }
}
