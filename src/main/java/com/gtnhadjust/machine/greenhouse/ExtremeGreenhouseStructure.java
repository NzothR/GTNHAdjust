package com.gtnhadjust.machine.greenhouse;

import static com.gtnewhorizon.structurelib.structure.StructureUtility.isAir;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofBlock;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofChain;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.onElementPass;
import static gregtech.api.enums.HatchElement.Energy;
import static gregtech.api.enums.HatchElement.ExoticEnergy;
import static gregtech.api.enums.HatchElement.InputBus;
import static gregtech.api.enums.HatchElement.InputHatch;
import static gregtech.api.enums.HatchElement.Maintenance;
import static gregtech.api.enums.HatchElement.OutputBus;
import static gregtech.api.util.GTStructureUtility.buildHatchAdder;
import static gregtech.api.util.GTStructureUtility.chainAllGlasses;
import static gregtech.api.util.GTStructureUtility.ofAnyWater;
import static gregtech.api.util.GTStructureUtility.ofHatchAdder;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.StructureDefinition;
import com.gtnhadjust.mixins.gregtech.IndustrialGreenhouseStructureAccessor;
import com.xyp.gtneverreset.common.machine.hatch.ParameterModuleHatch;
import com.xyp.gtneverreset.common.machine.tooltip.StructureTooltipHooks;

import gregtech.api.GregTechAPI;
import gregtech.api.casing.Casings;
import gregtech.api.enums.Mods;

final class ExtremeGreenhouseStructure {

    static final String MAIN = "main";
    static final int X = 3;
    static final int Y = 6;
    static final int Z = 0;
    static final Casings CASING = Casings.SterileFarmCasing;

    private static final Block DIRT = Mods.RandomThings.isModLoaded()
        ? Block.getBlockFromName("RandomThings:fertilizedDirt")
        : Blocks.dirt;
    private static final Block FARMLAND = Mods.RandomThings.isModLoaded()
        ? Block.getBlockFromName("RandomThings:fertilizedDirt_tilled")
        : Blocks.farmland;
    private static final Block LAMP = Mods.ProjectRedIllumination.isModLoaded()
        ? Block.getBlockFromName("ProjRed|Illumination:projectred.illumination.lamp")
        : Blocks.redstone_lamp;

    static final IStructureDefinition<ExtremeGreenhouse> DEFINITION = StructureDefinition.<ExtremeGreenhouse>builder()
        .addShape(MAIN, IndustrialGreenhouseStructureAccessor.gtnhadjust$getMainStructure())
        .addElement(
            'a',
            ofChain(
                StructureTooltipHooks.describeAsHatch(
                    ofHatchAdder(ExtremeGreenhouse::addGreenhouseModule, CASING.textureId, 1),
                    ParameterModuleHatch.NAME_KEY),
                buildHatchAdder(ExtremeGreenhouse.class)
                    .atLeast(InputBus, OutputBus, Energy.or(ExoticEnergy), Maintenance, InputHatch)
                    .casingIndex(CASING.textureId)
                    .hint(1)
                    .buildAndChain(onElementPass(ExtremeGreenhouse::countCasing, CASING.asElement()))))
        .addElement('f', ofBlock(GregTechAPI.sBlockFrames, 316))
        .addElement('g', chainAllGlasses(-1, ExtremeGreenhouse::setGlassTier, ExtremeGreenhouse::glassTier))
        .addElement('d', ofChain(ofBlock(FARMLAND, 0), ofBlock(DIRT, 0)))
        .addElement(
            'l',
            Mods.ProjectRedIllumination.isModLoaded() ? ofChain(ofBlock(LAMP, 10), ofBlock(LAMP, 26))
                : ofBlock(LAMP, 0))
        .addElement('w', ofChain(ofAnyWater(false), isAir()))
        .build();

    private ExtremeGreenhouseStructure() {}
}
