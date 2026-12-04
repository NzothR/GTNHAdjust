// SPDX-License-Identifier: GPL-3.0-only
// Based on EyeOfHarmonyBuffer Update29x by SafariXiu and contributors.
package com.gtnhadjust.machine.substancereshaping;

import static gregtech.api.util.GTModHandler.getModItem;
import static gregtech.api.util.GTRecipeBuilder.SECONDS;
import static gtPlusPlus.core.material.MaterialMisc.MUTATED_LIVING_SOLDER;
import static gtPlusPlus.core.material.MaterialsElements.STANDALONE.ASTRAL_TITANIUM;
import static gtPlusPlus.core.material.MaterialsElements.STANDALONE.CELESTIAL_TUNGSTEN;
import static gtnhlanth.common.register.WerkstoffMaterialPool.Iodine;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import bartworks.system.material.WerkstoffLoader;
import goodgenerator.items.GGMaterial;
import gregtech.api.enums.GTValues;
import gregtech.api.enums.ItemList;
import gregtech.api.enums.Materials;
import gregtech.api.enums.Mods;
import gregtech.api.enums.OrePrefixes;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMapBackend;
import gregtech.api.recipe.RecipeMapBuilder;
import gregtech.api.util.GTOreDictUnificator;
import gregtech.api.util.GTUtility;
import gtPlusPlus.core.material.MaterialsElements;
import gtnhlanth.common.register.WerkstoffMaterialPool;

final class SubstanceReshapingRecipes {

    static final RecipeMap<RecipeMapBackend> RESHAPING = RecipeMapBuilder.of("gtnhadjust.recipe.substance_reshaping")
        .maxIO(3, 15, 2, 10)
        .neiRecipeBackgroundSize(176, 175)
        .logoPos(7, 65)
        .frontend(SubstanceReshapingFrontend::new)
        .build();

    private SubstanceReshapingRecipes() {}

    static void register() {
        // 橡胶
        GTValues.RA.stdBuilder()
            .itemInputs(
                GTUtility.getIntegratedCircuit(1),
                GTOreDictUnificator.get(OrePrefixes.dust, Materials.RubberRaw, 1),
                GTOreDictUnificator.get(OrePrefixes.dust, Materials.Sulfur, 1))
            .fluidOutputs(
                Materials.RubberSilicone.getMolten(Integer.MAX_VALUE),
                Materials.StyreneButadieneRubber.getMolten(Integer.MAX_VALUE),
                Materials.Rubber.getMolten(Integer.MAX_VALUE))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 铂
        GTValues.RA.stdBuilder()
            .itemInputs(GTUtility.getIntegratedCircuit(2), WerkstoffLoader.PTMetallicPowder.get(OrePrefixes.dust, 1))
            .itemOutputs(
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Platinum, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Palladium, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Iridium, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Osmium, 1)),
                bulk(WerkstoffLoader.Rhodium.get(OrePrefixes.dust, 1)),
                WerkstoffLoader.Ruthenium.get(OrePrefixes.dust))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 独居石
        GTValues.RA.stdBuilder()
            .itemInputs(
                GTUtility.getIntegratedCircuit(2),
                GTOreDictUnificator.get(OrePrefixes.dust, Materials.Monazite, 1))
            .itemOutputs(
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Samarium, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Holmium, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Cerium, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Neodymium, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Europium, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Gadolinium, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Lanthanum, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Terbium, 1)),
                bulk(WerkstoffLoader.Zirconium.get(OrePrefixes.dust, 1)),
                bulk(MaterialsElements.getInstance().HAFNIUM.getDust(1)),
                bulk(WerkstoffMaterialPool.Hafnia.get(OrePrefixes.dust, 1)))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 硅
        GTValues.RA.stdBuilder()
            .itemInputs(
                GTUtility.getIntegratedCircuit(2),
                GTOreDictUnificator.get(OrePrefixes.dust, Materials.SiliconDioxide, 1))
            .itemOutputs(
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Silicon, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.SiliconSG, 1)))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 钨
        GTValues.RA.stdBuilder()
            .itemInputs(
                GTUtility.getIntegratedCircuit(2),
                GTOreDictUnificator.get(OrePrefixes.dust, Materials.Tungstate, 1))
            .itemOutputs(
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Tungsten, 1)),
                bulk(CELESTIAL_TUNGSTEN.getDust(1)))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 钛
        GTValues.RA.stdBuilder()
            .itemInputs(
                GTUtility.getIntegratedCircuit(2),
                GTOreDictUnificator.get(OrePrefixes.dust, Materials.Rutile, 1))
            .itemOutputs(
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Titanium, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Tritanium, 1)),
                bulk(ASTRAL_TITANIUM.getDust(1)))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 氡
        GTValues.RA.stdBuilder()
            .itemInputs(
                GTUtility.getIntegratedCircuit(1),
                GTUtility.copyAmount(0, GTOreDictUnificator.get(OrePrefixes.ingot, Materials.Plutonium, 1)),
                GTOreDictUnificator.get(OrePrefixes.dust, Materials.Uranium, 1))
            .fluidInputs(Materials.Air.getGas(1))
            .fluidOutputs(Materials.Radon.getGas(Integer.MAX_VALUE))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 硅岩
        GTValues.RA.stdBuilder()
            .itemInputs(GTUtility.getIntegratedCircuit(2), GGMaterial.naquadahEarth.get(OrePrefixes.dust, 1))
            .itemOutputs(
                bulk(GGMaterial.naquadahine.get(OrePrefixes.dust, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Naquadah, 1)),
                bulk(Materials.NaquadahEnriched.getDust(1)),
                bulk(Materials.Naquadria.getDust(1)),
                bulk(GGMaterial.extremelyUnstableNaquadah.get(OrePrefixes.dust, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Trinium, 1)),
                bulk(GTOreDictUnificator.get(OrePrefixes.dust, Materials.Adamantium, 1)))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 干细胞
        GTValues.RA.stdBuilder()
            .itemInputs(
                GTUtility.getIntegratedCircuit(3),
                GTOreDictUnificator.get(OrePrefixes.dust, Materials.Calcium, 1))
            .fluidInputs(Materials.Water.getFluid(1000))
            .itemOutputs(bulk(ItemList.Circuit_Chip_Stemcell.get(1)), bulk(ItemList.Circuit_Chip_Biocell.get(1)))
            .fluidOutputs(
                MUTATED_LIVING_SOLDER.getFluidStack(Integer.MAX_VALUE),
                Materials.GrowthMediumSterilized.getFluid(Integer.MAX_VALUE),
                Materials.GrowthMediumRaw.getFluid(Integer.MAX_VALUE),
                Materials.BioMediumSterilized.getFluid(Integer.MAX_VALUE),
                Materials.BioMediumRaw.getFluid(Integer.MAX_VALUE))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 液态空气
        GTValues.RA.stdBuilder()
            .itemInputs(GTUtility.getIntegratedCircuit(1))
            .fluidInputs(Materials.Air.getGas(1000))
            .fluidOutputs(
                Materials.Nitrogen.getGas(Integer.MAX_VALUE),
                Materials.Oxygen.getGas(Integer.MAX_VALUE),
                Materials.Argon.getGas(Integer.MAX_VALUE),
                Materials.CarbonDioxide.getGas(Integer.MAX_VALUE),
                WerkstoffLoader.Neon.getFluidOrGas(Integer.MAX_VALUE),
                Materials.Helium.getGas(Integer.MAX_VALUE),
                Materials.Methane.getGas(Integer.MAX_VALUE),
                WerkstoffLoader.Krypton.getFluidOrGas(Integer.MAX_VALUE),
                Materials.Hydrogen.getGas(Integer.MAX_VALUE),
                WerkstoffLoader.Xenon.getFluidOrGas(Integer.MAX_VALUE))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 海藻提取物
        GTValues.RA.stdBuilder()
            .itemInputs(GTUtility.getIntegratedCircuit(3), getModItem(Mods.PamsHarvestCraft.ID, "seaweedItem", 1, 0))
            .fluidInputs(Materials.Water.getFluid(1000))
            .itemOutputs(
                bulk(getModItem(Mods.GalaxySpace.ID, "tcetiedandelions", 1, 4)),
                bulk(getModItem("dreamcraft", "TCetiESeaweedExtract", 1)))
            .fluidOutputs(Iodine.getFluidOrGas(Integer.MAX_VALUE))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 各种乙烯？
        GTValues.RA.stdBuilder()
            .itemInputs(
                GTUtility.getIntegratedCircuit(1),
                GTOreDictUnificator.get(OrePrefixes.dust, Materials.Carbon, 1))
            .fluidOutputs(
                Materials.Polycaprolactam.getMolten(Integer.MAX_VALUE),
                Materials.PolyvinylChloride.getMolten(Integer.MAX_VALUE),
                Materials.Polystyrene.getMolten(Integer.MAX_VALUE),
                Materials.Polytetrafluoroethylene.getMolten(Integer.MAX_VALUE),
                Materials.Epoxid.getMolten(Integer.MAX_VALUE),
                Materials.Polybenzimidazole.getMolten(Integer.MAX_VALUE))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // QFT特殊材料
        GTValues.RA.stdBuilder()
            .itemInputs(GTUtility.getIntegratedCircuit(4))
            .fluidInputs(Materials.Water.getFluid(1000), Materials.Air.getGas(1000))
            .itemOutputs(
                bulk(ItemList.StableAdhesive.get(1)),
                bulk(ItemList.SuperconductorComposite.get(1)),
                bulk(ItemList.NaquadriaSupersolid.get(1)))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 催化剂
        GTValues.RA.stdBuilder()
            .itemInputs(GTUtility.getIntegratedCircuit(1))
            .fluidInputs(Materials.Hydrogen.getGas(1000))
            .fluidOutputs(
                Materials.ExcitedDTRC.getFluid(Integer.MAX_VALUE),
                Materials.ExcitedDTCC.getFluid(Integer.MAX_VALUE),
                Materials.ExcitedDTEC.getFluid(Integer.MAX_VALUE),
                Materials.ExcitedDTPC.getFluid(Integer.MAX_VALUE),
                Materials.ExcitedDTSC.getFluid(Integer.MAX_VALUE),
                Materials.StargateCrystalSlurry.getFluid(Integer.MAX_VALUE),
                Materials.PrimordialMatter.getFluid(Integer.MAX_VALUE))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 鸿蒙
        GTValues.RA.stdBuilder()
            .itemInputs(GTUtility.getIntegratedCircuit(4))
            .fluidInputs(Materials.Helium.getGas(1000), Materials.Hydrogen.getGas(1000))
            .fluidOutputs(
                Materials.BlackDwarfMatter.getMolten(Integer.MAX_VALUE),
                Materials.WhiteDwarfMatter.getMolten(Integer.MAX_VALUE),
                Materials.Universium.getMolten(Integer.MAX_VALUE),
                Materials.RawStarMatter.getFluid(Integer.MAX_VALUE),
                Materials.MHDCSM.getMolten(Integer.MAX_VALUE),
                Materials.SpaceTime.getMolten(Integer.MAX_VALUE))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 一些奇怪的东西......
        GTValues.RA.stdBuilder()
            .itemInputs(
                GTUtility.getIntegratedCircuit(24),
                new ItemStack(Items.iron_ingot, 4),
                new ItemStack(Items.stick, 3))
            .itemOutputs(
                getModItem(Mods.SGCraft.ID, "stargateRing", 16, 0),
                getModItem(Mods.SGCraft.ID, "stargateRing", 14, 1),
                getModItem(Mods.SGCraft.ID, "stargateBase", 2, 0),
                getModItem(Mods.SGCraft.ID, "stargateController", 2, 0),
                getModItem(Mods.SGCraft.ID, "rfPowerUnit", 2, 0),
                getModItem(Mods.SGCraft.ID, "ocInterface", 2, 0),
                getModItem(Mods.SGCraft.ID, "sgChevronUpgrade", 2, 0),
                getModItem(Mods.SGCraft.ID, "sgIrisUpgrade", 2, 0))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 无尽之类的
        GTValues.RA.stdBuilder()
            .itemInputs(GTUtility.getIntegratedCircuit(1), getModItem(Mods.Avaritia.ID, "Resource", 1, 5))
            .fluidInputs(Materials.Water.getFluid(1000))
            .fluidOutputs(
                Materials.Infinity.getMolten(Integer.MAX_VALUE),
                Materials.Eternity.getMolten(Integer.MAX_VALUE),
                Materials.MagMatter.getMolten(Integer.MAX_VALUE),
                Materials.QuarkGluonPlasma.getFluid(Integer.MAX_VALUE))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);

        // 电路板
        GTValues.RA.stdBuilder()
            .itemInputs(GTUtility.getIntegratedCircuit(2), getModItem(Mods.IndustrialCraft2.ID, "itemPartCircuit", 1))
            .itemOutputs(
                bulk(getModItem("dreamcraft", "CircuitULV", 1)),
                bulk(getModItem("dreamcraft", "CircuitLV", 1)),
                bulk(getModItem("dreamcraft", "CircuitMV", 1)),
                bulk(getModItem("dreamcraft", "CircuitHV", 1)),
                bulk(getModItem("dreamcraft", "CircuitEV", 1)),
                bulk(getModItem("dreamcraft", "CircuitIV", 1)),
                bulk(getModItem("dreamcraft", "CircuitLuV", 1)),
                bulk(getModItem("dreamcraft", "CircuitZPM", 1)),
                bulk(getModItem("dreamcraft", "CircuitUV", 1)),
                bulk(getModItem("dreamcraft", "CircuitUHV", 1)),
                bulk(getModItem("dreamcraft", "CircuitUEV", 1)),
                bulk(getModItem("dreamcraft", "CircuitUIV", 1)),
                bulk(getModItem("dreamcraft", "CircuitUMV", 1)),
                bulk(getModItem("dreamcraft", "CircuitUXV", 1)),
                bulk(getModItem("dreamcraft", "CircuitMAX", 1)))
            .eut(0)
            .duration(5 * SECONDS)
            .addTo(RESHAPING);
    }

    private static ItemStack bulk(ItemStack stack) {
        return GTUtility.copyAmountUnsafe(Integer.MAX_VALUE, stack);
    }
}
