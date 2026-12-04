// SPDX-License-Identifier: GPL-3.0-only
// Based on EyeOfHarmonyBuffer Update29x by SafariXiu and contributors.
package com.gtnhadjust.machine.substancereshaping;

import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofBlock;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.transpose;
import static gregtech.api.enums.HatchElement.InputBus;
import static gregtech.api.enums.HatchElement.InputHatch;
import static gregtech.api.enums.HatchElement.OutputBus;
import static gregtech.api.enums.HatchElement.OutputHatch;
import static gregtech.api.util.GTStructureUtility.buildHatchAdder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;

import com.gtnewhorizon.structurelib.alignment.constructable.ISurvivalConstructable;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.ISurvivalBuildEnvironment;
import com.gtnewhorizon.structurelib.structure.StructureDefinition;

import bartworks.common.loaders.ItemRegistry;
import gregtech.api.GregTechAPI;
import gregtech.api.enums.GTValues;
import gregtech.api.enums.ItemList;
import gregtech.api.enums.Materials;
import gregtech.api.enums.OrePrefixes;
import gregtech.api.enums.TAE;
import gregtech.api.enums.Textures.BlockIcons;
import gregtech.api.enums.TierEU;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.logic.ProcessingLogic;
import gregtech.api.metatileentity.implementations.MTEEnhancedMultiBlockBase;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.render.TextureFactory;
import gregtech.api.structure.error.StructureError;
import gregtech.api.util.GTOreDictUnificator;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.MultiblockTooltipBuilder;
import gregtech.api.util.OverclockCalculator;
import gtPlusPlus.core.block.ModBlocks;

public final class SubstanceReshapingDevice extends MTEEnhancedMultiBlockBase<SubstanceReshapingDevice>
    implements ISurvivalConstructable {

    private static final String NAME = "gtnhadjust.machine.substance_reshaping";
    private static final String MAIN = "main";
    private static final int OFFSET = 4;
    private static final int RECIPE_PASSES = 10;
    private static final String[][] SHAPE = {
        { "         ", "   BCB   ", "   BCB   ", " BBCCCBB ", " CCCACCC ", " BBCCCBB ", "   BCB   ", "   BCB   ",
            "         " },
        { "   BCB   ", " AA   AA ", " AA   AA ", "B       B", "C       C", "B       B", " AA   AA ", " AA   AA ",
            "   BCB   " },
        { "   BCB   ", " AA   AA ", " A     A ", "B       B", "C       C", "B       B", " A     A ", " AA   AA ",
            "   BCB   " },
        { " BBCCCBB ", "B       B", "B       B", "C       C", "C       C", "C       C", "B       B", "B       B",
            " BBCCCBB " },
        { " CCC~CCC ", "CB     BC", "C       C", "C       C", "A       A", "C       C", "C       C", "CB     BC",
            " CCCCCCC " },
        { " BBCCCBB ", "B       B", "B       B", "C       C", "C       C", "C       C", "B       B", "B       B",
            " BBCCCBB " },
        { "   BCB   ", " AA   AA ", " A     A ", "B       B", "C       C", "B       B", " A     A ", " AA   AA ",
            "   BCB   " },
        { "   BCB   ", " AA   AA ", " AA   AA ", "B       B", "C       C", "B       B", " AA   AA ", " AA   AA ",
            "   BCB   " },
        { "         ", "   BCB   ", "   BCB   ", " BBCCCBB ", " CCCACCC ", " BBCCCBB ", "   BCB   ", "   BCB   ",
            "         " } };

    private static IStructureDefinition<SubstanceReshapingDevice> structure;

    public SubstanceReshapingDevice() {
        super(31006, NAME, "Substance Reshaping Device");
    }

    private SubstanceReshapingDevice(String name) {
        super(name);
    }

    public void registerRecipes() {
        GTValues.RA.stdBuilder()
            .itemInputs(
                ItemList.Casing_RobustTungstenSteel.get(8),
                ItemList.Emitter_EV.get(8),
                ItemList.Sensor_EV.get(8),
                ItemList.Field_Generator_EV.get(8),
                GTOreDictUnificator.get(OrePrefixes.circuit, Materials.EV, 16))
            .itemOutputs(getStackForm(1))
            .eut(TierEU.RECIPE_EV)
            .duration(600)
            .addTo(RecipeMaps.assemblerRecipes);
        SubstanceReshapingRecipes.register();
    }

    @Override
    public IMetaTileEntity newMetaEntity(IGregTechTileEntity tile) {
        return new SubstanceReshapingDevice(mName);
    }

    @Override
    public String getLocalName() {
        return StatCollector.translateToLocal(NAME);
    }

    @Override
    public IStructureDefinition<SubstanceReshapingDevice> getStructureDefinition() {
        if (structure == null) {
            structure = StructureDefinition.<SubstanceReshapingDevice>builder()
                .addShape(MAIN, transpose(SHAPE))
                .addElement('A', ofBlock(ItemRegistry.bw_realglas, 2))
                .addElement('B', ofBlock(GregTechAPI.sBlockCasings4, 0))
                .addElement(
                    'C',
                    buildHatchAdder(SubstanceReshapingDevice.class)
                        .atLeast(InputBus, OutputBus, InputHatch, OutputHatch)
                        .casingIndex(TAE.GTPP_INDEX(11))
                        .hint(1)
                        .buildAndChain(ofBlock(ModBlocks.blockCasings2Misc, 4)))
                .build();
        }
        return structure;
    }

    @Override
    public void checkMachine(IGregTechTileEntity tile, ItemStack stack, List<StructureError> errors) {
        if (checkPiece(MAIN, OFFSET, OFFSET, 0, errors)) {
            checkHasAnyInput(errors);
            checkHasAnyOutput(errors);
        }
    }

    @Override
    public void construct(ItemStack stack, boolean hintsOnly) {
        buildPiece(MAIN, stack, hintsOnly, OFFSET, OFFSET, 0);
    }

    @Override
    public int survivalConstruct(ItemStack stack, int budget, ISurvivalBuildEnvironment environment) {
        return mMachine ? -1 : survivalBuildPiece(MAIN, stack, OFFSET, OFFSET, 0, budget, environment, false, true);
    }

    @Override
    public boolean getDefaultHasMaintenanceChecks() {
        return false;
    }

    @Override
    public RecipeMap<?> getRecipeMap() {
        return SubstanceReshapingRecipes.RESHAPING;
    }

    @Override
    public boolean supportsVoidProtection() {
        return true;
    }

    @Override
    public boolean supportsInputSeparation() {
        return true;
    }

    @Override
    public int getMaxParallelRecipes() {
        return 10;
    }

    @Override
    protected ProcessingLogic createProcessingLogic() {
        return new ProcessingLogic() {

            @Override
            protected OverclockCalculator createOverclockCalculator(GTRecipe recipe) {
                return OverclockCalculator.ofNoOverclock(recipe);
            }
        }.setMaxParallelSupplier(this::getTrueParallel);
    }

    @Override
    protected void setProcessingLogicPower(ProcessingLogic logic) {
        logic.setAvailableVoltage(0);
        logic.setAvailableAmperage(1);
        logic.setAmperageOC(false);
    }

    @Override
    public CheckRecipeResult checkProcessing() {
        CheckRecipeResult first = super.checkProcessing();
        if (!first.wasSuccessful()) return first;

        List<ItemStack> items = new ArrayList<>();
        List<FluidStack> fluids = new ArrayList<>();
        for (int pass = 1; pass <= RECIPE_PASSES; pass++) {
            Collections.addAll(items, mOutputItems);
            Collections.addAll(fluids, mOutputFluids);
            // Capacity checks cover one recipe pass. Keep that guarantee when protection is enabled.
            if (pass == RECIPE_PASSES || protectsExcessItem()
                || protectsExcessFluid()
                || !super.checkProcessing().wasSuccessful()) break;
        }
        mOutputItems = items.toArray(new ItemStack[0]);
        mOutputFluids = fluids.toArray(new FluidStack[0]);
        return first;
    }

    @Override
    protected MultiblockTooltipBuilder createTooltip() {
        return new MultiblockTooltipBuilder().addMachineType(getLocalName())
            .addInfo(StatCollector.translateToLocal(NAME + ".processing"))
            .beginStructureBlock(9, 9, 9, false)
            .addInputBus(StatCollector.translateToLocal(NAME + ".casings"), 1)
            .addOutputBus(StatCollector.translateToLocal(NAME + ".casings"), 1)
            .addInputHatch(StatCollector.translateToLocal(NAME + ".casings"), 1)
            .addOutputHatch(StatCollector.translateToLocal(NAME + ".casings"), 1)
            .toolTipFinisher("GTNH Adjust");
    }

    @Override
    public ITexture[] getTexture(IGregTechTileEntity tile, ForgeDirection side, ForgeDirection front, int color,
        boolean active, boolean redstone) {
        ITexture casing = BlockIcons.casingTexturePages[0][12];
        if (side != front) return new ITexture[] { casing };
        ITexture overlay = TextureFactory.builder()
            .addIcon(active ? BlockIcons.OVERLAY_DTPF_ON : BlockIcons.OVERLAY_DTPF_OFF)
            .extFacing()
            .build();
        return new ITexture[] { casing, overlay };
    }
}
