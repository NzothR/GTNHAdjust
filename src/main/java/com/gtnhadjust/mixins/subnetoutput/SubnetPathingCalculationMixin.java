package com.gtnhadjust.mixins.subnetoutput;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.gtnhadjust.machine.subnetoutput.SubnetOutput;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IMachineSet;
import appeng.me.pathfinding.PathingCalculation;

@Mixin(value = PathingCalculation.class, remap = false)
public abstract class SubnetPathingCalculationMixin {

    @Redirect(
        method = { "<init>", "propagateAssignments" },
        at = @At(
            value = "INVOKE",
            target = "Lappeng/api/networking/IGrid;getMachines(Ljava/lang/Class;)Lappeng/api/networking/IMachineSet;"))
    private IMachineSet gtnhadjust$controllerRoots(IGrid grid, Class<? extends IGridHost> type) {
        if (type.getName()
            .equals("appeng.tile.networking.TileController")) {
            IMachineSet subnet = SubnetOutput.controllerNodes(grid);
            if (!subnet.isEmpty()) return subnet;
        }
        return grid.getMachines(type);
    }
}
