package com.gtnhadjust.machine.subnetoutput;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IItemList;
import gregtech.common.tileentities.machines.outputme.base.MTEHatchOutputMEBase;
import gregtech.common.tileentities.machines.outputme.util.AECacheCounter;

public final class SubnetCacheInventory<T extends IAEStack<T>> implements IMEInventoryHandler<T> {

    private final MTEHatchOutputMEBase.Environment<T> environment;
    private final AECacheCounter<T> cache;

    public SubnetCacheInventory(MTEHatchOutputMEBase.Environment<T> environment, AECacheCounter<T> cache) {
        this.environment = environment;
        this.cache = cache;
    }

    @Override
    public T injectItems(T input, Actionable mode, BaseActionSource source) {
        return input;
    }

    @Override
    public T extractItems(T request, Actionable mode, BaseActionSource source) {
        if (!((SubnetOutput) environment).controllerOnline()) return null;
        long extracted = Math.min(cache.get(request), request.getStackSize());
        if (extracted <= 0) return null;
        if (mode == Actionable.MODULATE) {
            cache.extract(request, extracted);
            environment.dispatchMarkDirty();
        }
        return request.copy()
            .setStackSize(extracted);
    }

    @Override
    public IItemList<T> getAvailableItems(IItemList<T> out, int iteration) {
        cache.iterateAll(
            (key, amount) -> out.add(
                key.copy()
                    .setStackSize(amount)));
        return out;
    }

    @Override
    public T getAvailableItem(T request, int iteration) {
        long amount = cache.get(request);
        return amount > 0 ? request.copy()
            .setStackSize(amount) : null;
    }

    @Override
    public StorageChannel getChannel() {
        return environment.getChannel();
    }

    @Override
    public AccessRestriction getAccess() {
        return AccessRestriction.READ;
    }

    @Override
    public int getPriority() {
        return 0;
    }

    @Override
    public int getSlot() {
        return 0;
    }

    @Override
    public boolean isPrioritized(T input) {
        return false;
    }

    @Override
    public boolean canAccept(T input) {
        return false;
    }

    @Override
    public boolean validForPass(int pass) {
        return true;
    }
}
