package com.gtnhadjust.cover;

import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;

import com.github.bsideup.jabel.Desugar;

import gregtech.api.covers.CoverContext;
import gregtech.api.interfaces.tileentity.ICoverable;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.common.covers.Cover;

public final class MachineUpgradeCover extends Cover {

    @Desugar
    public record Upgrade(int timeReduction, int powerIncrease, double energyMultiplier, int speedMultiplier) {

        boolean hasOverclock() {
            return timeReduction > 0;
        }

        private boolean conflictsWith(Upgrade other) {
            return (hasOverclock() && other.hasOverclock()) || (energyMultiplier < 1 && other.energyMultiplier < 1)
                || (speedMultiplier > 1 && other.speedMultiplier > 1);
        }
    }

    private final Upgrade upgrade;

    MachineUpgradeCover(CoverContext context, Upgrade upgrade) {
        super(context, null);
        this.upgrade = upgrade;
    }

    static boolean canPlace(ICoverable tile, Upgrade upgrade) {
        if (!(tile instanceof IGregTechTileEntity gt) || !(gt.getMetaTileEntity() instanceof MTEBasicMachine machine)
            || !machine.isElectric()
            || machine.isSteampowered()) return false;
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            if (tile.getCoverAtSide(side) instanceof MachineUpgradeCover cover
                && upgrade.conflictsWith(cover.upgrade)) {
                return false;
            }
        }
        return true;
    }

    public static Upgrade installedOn(ICoverable tile) {
        if (tile == null) return null;
        int timeReduction = 0;
        int powerIncrease = 0;
        double energyMultiplier = 1;
        int speedMultiplier = 1;
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            if (!(tile.getCoverAtSide(side) instanceof MachineUpgradeCover cover)) continue;
            Upgrade installed = cover.upgrade;
            if (timeReduction == 0 && installed.hasOverclock()) {
                timeReduction = installed.timeReduction();
                powerIncrease = installed.powerIncrease();
            }
            if (installed.energyMultiplier() < 1) energyMultiplier = installed.energyMultiplier();
            if (installed.speedMultiplier() > 1) speedMultiplier = installed.speedMultiplier();
        }
        if (timeReduction == 0 && energyMultiplier == 1 && speedMultiplier == 1) return null;
        return new Upgrade(timeReduction, powerIncrease, energyMultiplier, speedMultiplier);
    }

    @Override
    public boolean allowsTickRateAddition() {
        return false;
    }

    @Override
    public boolean letsRedstoneGoIn() {
        return true;
    }

    @Override
    public boolean letsRedstoneGoOut() {
        return true;
    }

    @Override
    public boolean letsEnergyIn() {
        return true;
    }

    @Override
    public boolean letsEnergyOut() {
        return true;
    }

    @Override
    public boolean letsFluidIn(Fluid fluid) {
        return true;
    }

    @Override
    public boolean letsFluidOut(Fluid fluid) {
        return true;
    }

    @Override
    public boolean letsItemsIn(int slot) {
        return true;
    }

    @Override
    public boolean letsItemsOut(int slot) {
        return true;
    }
}
