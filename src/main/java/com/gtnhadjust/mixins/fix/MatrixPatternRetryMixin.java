package com.gtnhadjust.mixins.fix;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhadjust.GTNHAdjust;
import com.gtnhadjust.compat.MatrixPatternRecovery;
import com.xyp.gtneverreset.common.machine.multiblock.AssemblerMatrix;
import com.xyp.gtneverreset.common.me.AssemblerMatrixPatternInventory;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;

@Mixin(value = AssemblerMatrix.class, remap = false)
public abstract class MatrixPatternRetryMixin {

    @Shadow
    @Final
    private AssemblerMatrixPatternInventory inventory;

    @Shadow
    public abstract void rebuildPatterns();

    /** Recheck after startup and let the matrix's normal pending update republish its patterns to AE. */
    @Inject(method = "onPostTick", at = @At("RETURN"))
    private void gtnhadjust$retry(IGregTechTileEntity tile, long tick, CallbackInfo ci) {
        if (tick != 20 || !tile.isServerSide()) return;
        int recovered = MatrixPatternRecovery.recover(inventory, tile.getWorld());
        if (recovered > 0) {
            inventory.markDirty();
            tile.markDirty();
            if (GTNHAdjust.debug) {
                GTNHAdjust.LOG.info(
                    "Recovered {} assembler matrix patterns at {}, {}, {}",
                    recovered,
                    tile.getXCoord(),
                    tile.getYCoord(),
                    tile.getZCoord());
            }
        }
        rebuildPatterns();
    }
}
