package com.gtnhadjust.mixins.subnetoutput;

import java.util.Set;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhadjust.GTNHAdjust;
import com.gtnhadjust.machine.subnetoutput.SubnetOutput;
import com.gtnhadjust.machine.subnetoutput.SubnetOutputBus;
import com.gtnhadjust.machine.subnetoutput.SubnetOutputHatch;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.events.MENetworkControllerChange;
import appeng.api.networking.pathing.ControllerState;
import appeng.me.cache.PathGridCache;
import appeng.tile.networking.TileController;

@Mixin(value = PathGridCache.class, remap = false)
public abstract class SubnetPathGridMixin {

    @Shadow
    @Final
    private IGrid myGrid;
    @Shadow
    @Final
    private Set<TileController> controllers;
    @Shadow
    private boolean recalculateControllerNextTick;
    @Shadow
    private ControllerState controllerState;

    @Inject(method = { "addNode", "removeNode" }, at = @At("HEAD"))
    private void gtnhadjust$controllerChanged(IGridNode node, IGridHost host, CallbackInfo ci) {
        if (host instanceof SubnetOutput) recalculateControllerNextTick = true;
    }

    @Inject(method = "recalcController", at = @At("HEAD"), cancellable = true)
    private void gtnhadjust$validateSubnet(CallbackInfo ci) {
        int count = myGrid.getMachines(SubnetOutputBus.class)
            .size()
            + myGrid.getMachines(SubnetOutputHatch.class)
                .size();
        if (count == 0) return;

        ControllerState old = controllerState;
        controllerState = count == 1 && controllers.isEmpty() ? ControllerState.CONTROLLER_ONLINE
            : ControllerState.CONTROLLER_CONFLICT;
        recalculateControllerNextTick = false;
        if (controllerState != old) {
            if (GTNHAdjust.debug) GTNHAdjust.LOG.debug(
                "Subnet output controller state: {} ({} subnet outputs, {} other controllers)",
                controllerState,
                count,
                controllers.size());
            myGrid.postEvent(new MENetworkControllerChange());
        }
        ci.cancel();
    }
}
