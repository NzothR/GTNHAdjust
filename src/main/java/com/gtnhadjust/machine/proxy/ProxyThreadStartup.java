package com.gtnhadjust.machine.proxy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;

import com.gtnhadjust.compat.GtnrToolNetwork;

import appeng.me.helpers.AENetworkProxy;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.recipe.check.SimpleCheckRecipeResult;
import gregtech.api.util.GTUtility;
import gregtech.common.tileentities.machines.IDualInputHatch;
import gregtech.common.tileentities.machines.MTEHatchInputBusME;

/** Extra source-machine startup items for the ordinary-input execution path. */
public final class ProxyThreadStartup {

    private final MTEMultiBlockBase controller;
    private final AENetworkProxy network;
    private final boolean enqing;
    private final List<ItemStack> views;
    private ProxySunFactory.NetworkPayment payment;

    private ProxyThreadStartup(MTEMultiBlockBase controller, AENetworkProxy network, boolean enqing,
        List<ItemStack> views) {
        this.controller = controller;
        this.network = network;
        this.enqing = enqing;
        this.views = views;
    }

    public static ProxyThreadStartup create(MTEMultiBlockBase controller, AENetworkProxy network,
        MTEMultiBlockBase source) {
        if (ProxySunFactory.isSource(source))
            return new ProxyThreadStartup(controller, network, true, enqingBusViews(controller));
        if (ProxyMiracleDoor.isSource(source))
            return new ProxyThreadStartup(controller, network, false, busViews(controller, ProxyMiracleDoor.photon()));
        return null;
    }

    public CheckRecipeResult checkTool(RecipeMap<?> map, Iterable<? extends IDualInputHatch> hatches,
        List<AENetworkProxy> networks) {
        if (enqing) return CheckRecipeResultRegistry.SUCCESSFUL;
        if (views.isEmpty()) return insufficient();
        if (ProxyMiracleDoor.energyFactor(map) == 0) return CheckRecipeResultRegistry.SUCCESSFUL;
        ItemStack mold = ProxyMiracleDoor.mold();
        if (!busViews(controller, mold).isEmpty()) return CheckRecipeResultRegistry.SUCCESSFUL;
        for (IDualInputHatch hatch : hatches) for (ItemStack item : hatch.getSharedItems())
            if (GTUtility.areStacksEqual(mold, item, false)) return CheckRecipeResultRegistry.SUCCESSFUL;
        for (AENetworkProxy candidate : networks) if (GtnrToolNetwork.available(
            mold,
            new ItemStack[0],
            candidate,
            controller.getBaseMetaTileEntity()
                .getTimer()))
            return CheckRecipeResultRegistry.SUCCESSFUL;
        return SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_miracle_mold");
    }

    /** Register the real views for GTNR's transaction; recipe matching will see only the original prefix. */
    public ItemStack[] appendViews(ItemStack[] inputs) {
        ItemStack[] result = Arrays.copyOf(inputs, inputs.length + views.size());
        for (int i = 0; i < views.size(); i++) result[inputs.length + i] = views.get(i);
        return result;
    }

    /** Apply the extra cost to the copied views after ordinary ingredients have been planned. */
    public CheckRecipeResult plan(ItemStack[] allInputs, int first, int duration) {
        int required = enqing ? Math.max(1, duration) : 1;
        if (enqing) {
            payment = ProxySunFactory.findNetworkPayment(controller, network, required);
            if (payment != null) return CheckRecipeResultRegistry.SUCCESSFUL;
        }
        var seen = Collections.newSetFromMap(new java.util.IdentityHashMap<ItemStack, Boolean>());
        int remaining = required;
        for (int i = first; i < allInputs.length && remaining > 0; i++) {
            ItemStack item = allInputs[i];
            if (!seen.add(item)) continue;
            int used = Math.min(remaining, item.stackSize);
            item.stackSize -= used;
            remaining -= used;
        }
        return remaining == 0 ? CheckRecipeResultRegistry.SUCCESSFUL : insufficient();
    }

    public boolean reserve() {
        return payment == null || payment.reserve();
    }

    public void refund() {
        if (payment != null) payment.refund();
    }

    public CheckRecipeResult insufficient() {
        return enqing ? ProxySunFactory.missingEnqing()
            : SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_miracle_photon");
    }

    static List<ItemStack> enqingBusViews(MTEMultiBlockBase controller) {
        return busViews(controller, ProxySunFactory.enqing());
    }

    /** Collect physical stacks first and one stocked ME view per network to avoid counting it twice. */
    private static List<ItemStack> busViews(MTEMultiBlockBase controller, ItemStack enqing) {
        List<ItemStack> physical = new ArrayList<>();
        List<ItemStack> stocked = new ArrayList<>();
        var networks = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (var bus : GTUtility.validMTEList(controller.mInputBusses)) {
            if (bus instanceof IDualInputHatch) continue;
            var tile = bus.getBaseMetaTileEntity();
            int stockedSlots = bus instanceof com.xyp.gtneverreset.common.machine.hatch.SuperAdvancedMEInputBus
                ? com.xyp.gtneverreset.common.machine.hatch.SuperAdvancedMEInputBus.SLOT_COUNT
                : bus instanceof MTEHatchInputBusME ? MTEHatchInputBusME.SLOT_COUNT : 0;
            boolean countedStock = false;
            for (int i = 0; i < tile.getSizeInventory(); i++) {
                ItemStack stack = tile.getStackInSlot(i);
                if (stack == null || stack.stackSize <= 0 || !GTUtility.areStacksEqual(enqing, stack, false)) continue;
                if (i >= stockedSlots) {
                    physical.add(stack);
                } else if (!countedStock && bus instanceof MTEHatchInputBusME me) {
                    try {
                        if (networks.add(
                            me.getProxy()
                                .getStorage()))
                            stocked.add(stack);
                        countedStock = true;
                    } catch (appeng.me.GridAccessException disconnected) {
                        break;
                    }
                }
            }
        }
        physical.addAll(stocked);
        return physical;
    }

}
