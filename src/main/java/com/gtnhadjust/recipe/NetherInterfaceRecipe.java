package com.gtnhadjust.recipe;

import static gregtech.api.recipe.RecipeMaps.assemblerRecipes;

import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import com.gtnhadjust.GTNHAdjust;

import gregtech.api.GregTechAPI;
import gregtech.api.enums.GTValues;
import gregtech.api.enums.ItemList;
import gregtech.api.enums.Materials;
import gregtech.api.enums.TierEU;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.util.GTModHandler;
import gregtech.api.util.GTUtility;

public final class NetherInterfaceRecipe {

    private static final int NETHER_INTERFACE_ID = 19077;

    private NetherInterfaceRecipe() {}

    /** Restores the controller recipe from the GTNH 2.9.0 server script. */
    public static void register() {
        IMetaTileEntity controller = GregTechAPI.METATILEENTITIES[NETHER_INTERFACE_ID];
        ItemStack frame = firstOre("frameGtObsidian", 16);
        ItemStack circuit = firstOre("circuitUltimate", 16);
        ItemStack plate = firstOre("plateDenseNetherite", 16);
        ItemStack transceiver = GTModHandler.getModItem("EnderIO", "blockTransceiver", 4, 0);
        if (controller == null || frame == null || circuit == null || plate == null || transceiver == null) {
            GTNHAdjust.LOG.warn(
                "Could not restore the Nether Interface recipe because its controller or ingredients are missing.");
            return;
        }

        GTValues.RA.stdBuilder()
            .itemInputs(
                GTUtility.getIntegratedCircuit(10),
                frame,
                transceiver,
                ItemList.Field_Generator_LuV.get(4),
                circuit,
                plate)
            .fluidInputs(Materials.HellishMetal.getMolten(9216))
            .itemOutputs(controller.getStackForm(1))
            .duration(7200)
            .eut(TierEU.RECIPE_LuV)
            .addTo(assemblerRecipes);
    }

    /** Selects the first ore entry just as the old script did. */
    private static ItemStack firstOre(String name, int amount) {
        List<ItemStack> ores = OreDictionary.getOres(name, false);
        return ores.isEmpty() ? null : GTUtility.copyAmount(amount, ores.get(0));
    }
}
