package com.gtnhadjust.mixins.gtnr;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.StatCollector;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.LateMixinsLoader;
import com.science.gtnl.common.material.GTNLRecipeMaps;
import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeMultiblockBase;
import com.xyp.gtneverreset.common.machine.multiblock.NexusSatelliteFactory;
import com.xyp.gtneverreset.common.machine.multiblock.UniversalJointFactory;

@Mixin(value = CrossRecipeMultiblockBase.class, remap = false)
public abstract class ThaumcraftRecipeTooltipMixin {

    /** Adds the requirements alongside GTNR's automatically generated recipe pool list. */
    @Inject(method = "getTooltipFeatureLines", at = @At("RETURN"), cancellable = true, require = 1)
    private void gtnhadjust$describeThaumcraftRecipes(CallbackInfoReturnable<List<String>> cir) {
        Object machine = this;
        String key;
        if (machine instanceof UniversalJointFactory && LateMixinsLoader.jointFactoryThaumcraftEnabled()) {
            key = "gtnhadjust.tooltip.joint_factory.thaumcraft";
        } else if (machine instanceof NexusSatelliteFactory satellite
            && LateMixinsLoader.assemblySatelliteThaumcraftEnabled()
            && satellite.getAvailableRecipeMaps()
                .contains(GTNLRecipeMaps.IndustrialCrucibleRecipes)) {
                    key = "gtnhadjust.tooltip.assembly_satellite.thaumcraft";
                } else {
                    return;
                }

        var lines = new ArrayList<>(cir.getReturnValue());
        lines.add(StatCollector.translateToLocal(key));
        cir.setReturnValue(lines);
    }
}
