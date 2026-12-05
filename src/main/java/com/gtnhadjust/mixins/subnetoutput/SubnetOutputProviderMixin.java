package com.gtnhadjust.mixins.subnetoutput;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.nbt.NBTTagCompound;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.machine.subnetoutput.SubnetCacheInventory;
import com.gtnhadjust.machine.subnetoutput.SubnetOutput;
import com.gtnhadjust.machine.subnetoutput.SubnetOutputMode;

import appeng.api.config.Actionable;
import appeng.api.networking.GridFlags;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEStack;
import appeng.me.GridAccessException;
import appeng.me.helpers.AENetworkProxy;
import appeng.me.storage.CellInventoryHandler;
import gregtech.common.tileentities.machines.outputme.base.MTEHatchOutputMEBase;
import gregtech.common.tileentities.machines.outputme.util.AECacheCounter;

@Mixin(value = MTEHatchOutputMEBase.class, remap = false)
public abstract class SubnetOutputProviderMixin<T extends IAEStack<T>> implements SubnetOutputMode {

    @Shadow
    @Final
    private MTEHatchOutputMEBase.Environment<T> env;
    @Shadow
    @Final
    protected AECacheCounter<T> cache;
    @Shadow
    protected long cacheCapacity;
    @Shadow
    private boolean isVoidCell;
    @Shadow
    private CellInventoryHandler<T> handler;
    @Shadow
    private long tickCounter;
    @Shadow
    private long lastOutputTick;

    @Shadow
    public abstract AENetworkProxy getProxy();

    @Unique
    private boolean gtnhadjust$exporting;
    @Unique
    private IMEInventoryHandler<T> gtnhadjust$inventory;

    @Override
    public boolean gtnhadjust$isExporting() {
        return gtnhadjust$exporting;
    }

    @Override
    public void gtnhadjust$setExporting(boolean exporting) {
        gtnhadjust$exporting = exporting;
    }

    @Inject(
        method = "getProxy",
        at = @At(
            value = "INVOKE",
            target = "Lgregtech/common/tileentities/machines/outputme/base/MTEHatchOutputMEBase;updateValidGridProxySides()V"))
    private void gtnhadjust$controllerFlags(CallbackInfoReturnable<AENetworkProxy> cir) {
        if (env instanceof SubnetOutput) getProxy().setFlags(GridFlags.CANNOT_CARRY, GridFlags.DENSE_CAPACITY);
    }

    @Inject(method = "updateCacheCapacity", at = @At("RETURN"))
    private void gtnhadjust$fixedCapacity(net.minecraft.item.ItemStack cell, CallbackInfo ci) {
        if (env instanceof SubnetOutput) {
            cacheCapacity = Long.MAX_VALUE;
            isVoidCell = false;
        }
    }

    @Inject(method = "canStore", at = @At("HEAD"), cancellable = true)
    private void gtnhadjust$blockConflictedOutput(T input, CallbackInfoReturnable<Boolean> cir) {
        if (env instanceof SubnetOutput subnet && !subnet.controllerOnline()) cir.setReturnValue(false);
    }

    @Inject(method = "canVoidOverflow", at = @At("HEAD"), cancellable = true)
    private void gtnhadjust$preserveOverflow(CallbackInfoReturnable<Boolean> cir) {
        if (env instanceof SubnetOutput) cir.setReturnValue(false);
    }

    @Inject(method = "getCellArray", at = @At("HEAD"), cancellable = true)
    private void gtnhadjust$advertiseCache(StorageChannel channel, CallbackInfoReturnable<List<?>> cir) {
        if (env instanceof SubnetOutput subnet) {
            if (channel != env.getChannel() || !getProxy().isActive() || !subnet.controllerOnline()) {
                cir.setReturnValue(Collections.emptyList());
            } else {
                if (gtnhadjust$inventory == null) gtnhadjust$inventory = new SubnetCacheInventory<>(env, cache);
                cir.setReturnValue(Collections.singletonList(gtnhadjust$inventory));
            }
        }
    }

    @Inject(method = "addToCache", at = @At("RETURN"))
    private void gtnhadjust$announceOutput(T stack, CallbackInfo ci) {
        if (env instanceof SubnetOutput) gtnhadjust$announce(Collections.singletonList(stack.copy()));
    }

    @Inject(method = "flushCachedStack", at = @At("HEAD"), cancellable = true)
    private void gtnhadjust$fillCell(CallbackInfo ci) {
        if (!(env instanceof SubnetOutput subnet)) return;
        ci.cancel();
        lastOutputTick = tickCounter;
        if (!gtnhadjust$exporting || handler == null || cache.isEmpty() || !subnet.controllerOnline()) return;

        List<T> changes = new ArrayList<>();
        cache.updateAll((key, amount) -> {
            T offered = key.copy()
                .setStackSize(amount);
            T remainder = handler.injectItems(offered, Actionable.MODULATE, env.getActionSource());
            long remaining = remainder == null ? 0 : remainder.getStackSize();
            if (remaining < amount) changes.add(
                key.copy()
                    .setStackSize(remaining - amount));
            return remaining;
        });
        if (!changes.isEmpty()) {
            env.dispatchMarkDirty();
            gtnhadjust$announce(changes);
        }
    }

    @Inject(method = "cellToCacheTransfer", at = @At("HEAD"), cancellable = true)
    private void gtnhadjust$keepContentsInCell(CallbackInfo ci) {
        if (env instanceof SubnetOutput) ci.cancel();
    }

    @Inject(method = "saveNBTData", at = @At("RETURN"))
    private void gtnhadjust$saveMode(NBTTagCompound tag, CallbackInfo ci) {
        if (env instanceof SubnetOutput) tag.setBoolean("gtnhadjustSubnetExport", gtnhadjust$exporting);
    }

    @Inject(method = "loadNBTData", at = @At("RETURN"))
    private void gtnhadjust$loadMode(NBTTagCompound tag, CallbackInfo ci) {
        if (env instanceof SubnetOutput) gtnhadjust$exporting = tag.getBoolean("gtnhadjustSubnetExport");
    }

    @Unique
    private void gtnhadjust$announce(List<T> changes) {
        if (!getProxy().isActive()) return;
        try {
            getProxy().getStorage()
                .postAlterationOfStoredItems(env.getChannel(), changes, env.getActionSource());
        } catch (GridAccessException ignored) {
            // On reconnection AE reads the current cache.
        }
    }

}
