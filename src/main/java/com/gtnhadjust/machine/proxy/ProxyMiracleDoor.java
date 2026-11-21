package com.gtnhadjust.machine.proxy;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import cpw.mods.fml.common.registry.GameRegistry;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.recipe.RecipeMap;

final class ProxyMiracleDoor {

    private static final String SOURCE = "com.Nxer.TwistSpaceTechnology.common.machine.TST_MiracleDoor";

    private ProxyMiracleDoor() {}

    static boolean isSource(IMetaTileEntity machine) {
        return machine != null && SOURCE.equals(
            machine.getClass()
                .getName());
    }

    /** Return zero for pools with no Miracle Door energy or mold rule. */
    static int energyFactor(RecipeMap<?> map) {
        return switch (map.unlocalizedName) {
            case "tst.recipe.StellarForgeRecipeMap.name", "tst.common.recipe.StellarForgeRecipeMap.name" -> 2;
            case "tst.recipe.StellarForgeAlloySmelterRecipeMap.name", "tst.common.recipe.StellarForgeAlloySmelterRecipeMap.name" -> 1;
            default -> 0;
        };
    }

    static ItemStack photon() {
        return item(13);
    }

    static ItemStack mold() {
        return item(36);
    }

    private static ItemStack item(int metadata) {
        Item item = GameRegistry.findItem("TwistSpaceTechnology", "MetaItem01");
        return item == null ? null : new ItemStack(item, 1, metadata);
    }
}
