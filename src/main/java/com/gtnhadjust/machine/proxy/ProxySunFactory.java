package com.gtnhadjust.machine.proxy;

import net.minecraft.item.ItemStack;

import com.newmaa.othtech.common.OTHItemList;
import com.newmaa.othtech.common.recipemap.Recipemaps;
import com.newmaa.othtech.machine.OTESunFactory;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.MachineSource;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEItemStack;
import appeng.me.GridAccessException;
import appeng.me.helpers.AENetworkProxy;
import appeng.util.item.AEItemStack;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.recipe.check.SimpleCheckRecipeResult;

final class ProxySunFactory {

    private ProxySunFactory() {}

    static boolean isSource(IMetaTileEntity source) {
        return source != null && "com.newmaa.othtech.machine.OTESunFactory".equals(
            source.getClass()
                .getName());
    }

    /** Only the four Sun Factory pools use this rule; the active source mode need not be changed. */
    static CheckRecipeResult check(IMetaTileEntity source, RecipeMap<?> map) {
        int unlocked = ((OTESunFactory) source).getUnlockedMachineModes();
        if (map == Recipemaps.SF1) return CheckRecipeResultRegistry.SUCCESSFUL;
        if (map == Recipemaps.SF2) return unlocked >= 2 ? CheckRecipeResultRegistry.SUCCESSFUL
            : CheckRecipeResultRegistry.insufficientMachineTier(2);
        if (map == Recipemaps.SF3) return unlocked >= 3 ? CheckRecipeResultRegistry.SUCCESSFUL
            : CheckRecipeResultRegistry.insufficientMachineTier(5);
        if (map == Recipemaps.SF4) return unlocked >= 4 ? CheckRecipeResultRegistry.SUCCESSFUL
            : CheckRecipeResultRegistry.insufficientMachineTier(8);
        return CheckRecipeResultRegistry.NO_RECIPE;
    }

    static CheckRecipeResult missingEnqing() {
        return SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_missing_enqing");
    }

    static ItemStack enqing() {
        return OTHItemList.itemEnqingM.get(1);
    }

    static NetworkPayment findNetworkPayment(ProxyFactory controller, int amount) {
        return findNetworkPayment(controller, controller.getProxy(), amount);
    }

    static NetworkPayment findNetworkPayment(gregtech.api.metatileentity.implementations.MTEMultiBlockBase controller,
        AENetworkProxy proxy, int amount) {
        if (proxy == null || !proxy.isActive()) return null;
        try {
            var inventory = proxy.getStorage()
                .getItemInventory();
            var source = new MachineSource((IActionHost) controller.getBaseMetaTileEntity());
            var request = AEItemStack.create(enqing())
                .setStackSize(amount);
            var simulated = inventory.extractItems(request.copy(), Actionable.SIMULATE, source);
            return simulated != null && simulated.getStackSize() == amount
                ? new NetworkPayment(inventory, source, request)
                : null;
        } catch (GridAccessException disconnected) {
            return null;
        }
    }

    static final class NetworkPayment {

        private final IMEMonitor<IAEItemStack> inventory;
        private final MachineSource source;
        private final IAEItemStack request;

        NetworkPayment(IMEMonitor<IAEItemStack> inventory, MachineSource source, IAEItemStack request) {
            this.inventory = inventory;
            this.source = source;
            this.request = request;
        }

        /** Commit only a full payment. Restore partial extraction if the grid changed after simulation. */
        boolean reserve() {
            IAEItemStack extracted = inventory.extractItems(request.copy(), Actionable.MODULATE, source);
            if (extracted == null) return false;
            if (extracted.getStackSize() == request.getStackSize()) return true;
            restore(extracted);
            return false;
        }

        void refund() {
            restore(request.copy());
        }

        private void restore(IAEItemStack stack) {
            IAEItemStack remainder = inventory.injectItems(stack, Actionable.MODULATE, source);
            if (remainder != null && remainder.getStackSize() > 0)
                throw new IllegalStateException("AE rejected the return of reserved Enqing input");
        }
    }
}
