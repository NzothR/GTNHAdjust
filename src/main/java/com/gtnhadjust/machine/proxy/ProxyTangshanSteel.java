package com.gtnhadjust.machine.proxy;

import net.minecraft.item.ItemStack;

import com.newmaa.othtech.machine.OTETangShanSteelFactory;

import gregtech.api.enums.HeatingCoilLevel;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.common.items.ItemIntegratedCircuit;

final class ProxyTangshanSteel {

    static final String MAP = "otht.recipe.TSSF";

    private ProxyTangshanSteel() {}

    static boolean isSource(MTEMultiBlockBase source) {
        return source instanceof OTETangShanSteelFactory;
    }

    static long heat(MTEMultiBlockBase source) {
        HeatingCoilLevel coil = ((OTETangShanSteelFactory) source).getCoilLevel();
        return coil == null ? 0 : coil.getHeat();
    }

    static int coilTier(MTEMultiBlockBase source) {
        return Math.max(1, ((OTETangShanSteelFactory) source).getCoilTier());
    }

    static long circuitSquared(MTEMultiBlockBase source) {
        ItemStack circuit = source.getControllerSlot();
        int number = circuit != null && circuit.getItem() instanceof ItemIntegratedCircuit
            ? Math.max(1, circuit.getItemDamage())
            : 1;
        return (long) number * number;
    }
}
