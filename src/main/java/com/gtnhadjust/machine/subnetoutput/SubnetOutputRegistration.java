package com.gtnhadjust.machine.subnetoutput;

import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import com.xyp.gtneverreset.utils.enums.GTNRItemList;

import cpw.mods.fml.common.registry.GameRegistry;
import gregtech.api.enums.GTValues;
import gregtech.api.recipe.RecipeMaps;

public final class SubnetOutputRegistration {

    private static SubnetOutputBus bus;
    private static SubnetOutputHatch hatch;

    private SubnetOutputRegistration() {}

    public static void register() {
        bus = new SubnetOutputBus(
            31008,
            "gtnhadjust.subnet_output_bus",
            StatCollector.translateToLocal("gtnhadjust.subnetoutput.bus"));
        hatch = new SubnetOutputHatch(
            31009,
            "gtnhadjust.subnet_output_hatch",
            StatCollector.translateToLocal("gtnhadjust.subnetoutput.hatch"));
    }

    public static void registerRecipes() {
        ItemStack exciter = GameRegistry.findItemStack("programmablehatches", "proghatches.exciter", 1);
        addRecipe(GTNRItemList.MaxCapacityMEOutputBus.get(1), exciter, bus.getStackForm(1));
        addRecipe(GTNRItemList.MaxCapacityMEOutputHatch.get(1), exciter, hatch.getStackForm(1));
    }

    private static void addRecipe(ItemStack base, ItemStack exciter, ItemStack result) {
        GTValues.RA.stdBuilder()
            .itemInputs(base, exciter)
            .itemOutputs(result)
            .duration(100)
            .eut(480)
            .addTo(RecipeMaps.assemblerRecipes);
    }
}
