package com.gtnhadjust.mixins.gtnl;

import java.util.List;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.gtnhadjust.diagnostics.HighwayDropTrace;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.science.gtnl.common.machine.multiblock.wireless.HighwayToHell;

import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.util.ItemEjectionHelper;

@Mixin(value = MTEMultiBlockBase.class, remap = false)
public abstract class HighwayEjectionTraceMixin {

    /** Limits per-item transaction tracing to actual Highway output, excluding capacity simulations. */
    @WrapOperation(
        method = "addItemOutputs",
        at = @At(value = "INVOKE", target = "Lgregtech/api/util/ItemEjectionHelper;ejectItems(Ljava/util/List;I)I"))
    private int gtnhadjust$traceEjection(ItemEjectionHelper helper, List<ItemStack> outputs, int parallels,
        Operation<Integer> original) {
        if (!((Object) this instanceof HighwayToHell highway) || !highway.getBaseMetaTileEntity()
            .isServerSide()) return original.call(helper, outputs, parallels);
        HighwayDropTrace.beginEjection();
        try {
            return original.call(helper, outputs, parallels);
        } finally {
            HighwayDropTrace.endEjection(highway, outputs);
        }
    }
}
