package com.gtnhadjust.mixins.subnetoutput;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhadjust.machine.subnetoutput.SubnetOutput;

import appeng.api.networking.GridFlags;
import appeng.me.GridNode;
import appeng.me.pathfinding.IPathItem;

@Mixin(value = GridNode.class, remap = false)
public abstract class SubnetGridNodeMixin {

    @Shadow
    private GridNode highestSimilarAncestor;
    @Shadow
    private int subtreeMaxChannels;
    @Shadow
    private boolean subtreeAllowsCompressedChannels;

    @Shadow
    public abstract int getMaxChannels();

    @Shadow
    public abstract boolean hasFlag(GridFlags flag);

    @Inject(method = "setControllerRoute", at = @At("RETURN"))
    private void gtnhadjust$startAtControllerFace(IPathItem route, CallbackInfo ci) {
        GridNode parent = (GridNode) route.getControllerRoute();
        if (parent.getMachine() instanceof SubnetOutput) {
            // Start a fresh branch, with the controller face counted separately by AE.
            highestSimilarAncestor = null;
            subtreeMaxChannels = getMaxChannels();
            subtreeAllowsCompressedChannels = !hasFlag(GridFlags.CANNOT_CARRY_COMPRESSED);
        }
    }
}
