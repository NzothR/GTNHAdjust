package com.gtnhadjust.mixins.gregtech;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.machine.jointwireless.JointEnergyHatch;
import com.gtnhadjust.machine.jointwireless.JointPowerSnapshot;
import com.gtnhadjust.machine.jointwireless.WirelessPowerProfile;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;

@Mixin(value = MTEMultiBlockBase.class, remap = false)
public abstract class JointWirelessStructureRefreshMixin {

    @Shadow
    public ArrayList<MTEHatchEnergy> mEnergyHatches;

    @Shadow
    public abstract void setStructureUpdateTime(int time);

    @Unique
    private List<JointPowerSnapshot> gtnhadjust$linkedPower = Collections.emptyList();

    @Inject(
        method = "checkStructure",
        at = @At(
            value = "INVOKE",
            target = "Lgregtech/api/metatileentity/implementations/MTEMultiBlockBase;onStructureCheckFinished(Lgregtech/api/interfaces/tileentity/IGregTechTileEntity;)V"),
        require = 1)
    private void gtnhadjust$captureLinkedPower(boolean force, IGregTechTileEntity base,
        CallbackInfoReturnable<Boolean> cir) {
        List<JointPowerSnapshot> snapshots = null;
        for (MTEHatchEnergy hatch : mEnergyHatches) {
            if (!(hatch instanceof JointEnergyHatch linked) || !hatch.isValid()) continue;
            WirelessPowerProfile profile = linked.profile();
            if (snapshots == null) snapshots = new ArrayList<>();
            snapshots.add(new JointPowerSnapshot(linked, profile.voltage, profile.amperage));
        }
        gtnhadjust$linkedPower = snapshots == null ? Collections.emptyList() : snapshots;
    }

    @Inject(method = "onPostTick", at = @At("HEAD"), require = 1)
    private void gtnhadjust$refreshStructureBeforeRunning(IGregTechTileEntity base, long tick, CallbackInfo ci) {
        if (!base.isServerSide()) return;
        for (int i = 0; i < gtnhadjust$linkedPower.size(); i++) {
            if (gtnhadjust$linkedPower.get(i)
                .hasChanged()) {
                // The normal multiblock tick decrements this timer and checks the structure before running.
                setStructureUpdateTime(1);
                return;
            }
        }
    }
}
