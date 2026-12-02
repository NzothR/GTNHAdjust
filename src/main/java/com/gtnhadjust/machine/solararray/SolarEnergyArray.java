// SPDX-License-Identifier: GPL-3.0-only
package com.gtnhadjust.machine.solararray;

import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofBlock;
import static gregtech.api.enums.Textures.BlockIcons.OVERLAY_DTPF_OFF;
import static gregtech.api.enums.Textures.BlockIcons.OVERLAY_DTPF_ON;
import static gregtech.api.enums.Textures.BlockIcons.OVERLAY_FUSION1_GLOW;
import static gregtech.api.enums.Textures.BlockIcons.casingTexturePages;

import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.StructureDefinition;
import com.gtnhadjust.machine.RenewableGenerator;

import gregtech.api.GregTechAPI;
import gregtech.api.enums.GTValues;
import gregtech.api.enums.ItemList;
import gregtech.api.enums.Materials;
import gregtech.api.enums.OrePrefixes;
import gregtech.api.enums.TierEU;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.render.TextureFactory;
import gregtech.api.util.GTOreDictUnificator;
import gregtech.api.util.MultiblockTooltipBuilder;
import tectech.thing.CustomItemList;
import tectech.thing.casing.BlockGTCasingsTT;
import tectech.thing.casing.TTCasingsContainer;

public final class SolarEnergyArray extends RenewableGenerator {

    private static final String NAME = LANG + "solar";
    private static final long POWER = (long) Integer.MAX_VALUE * Integer.MAX_VALUE;
    private static IStructureDefinition<SolarEnergyArray> structure;
    private static ItemStack wirelessUpgrade;

    private boolean wireless;

    public SolarEnergyArray() {
        super(31002, NAME, "Solar Energy Array", 15, 10, 14);
    }

    private SolarEnergyArray(String name) {
        super(name, 15, 10, 14);
    }

    /** Registers the upstream UV assembler recipe and resolves the wireless upgrade. */
    public void registerRecipe() {
        wirelessUpgrade = CustomItemList.astralArrayFabricator.get(1);
        GTValues.RA.stdBuilder()
            .itemInputs(
                GTOreDictUnificator.get(OrePrefixes.plateDense, Materials.SiliconSG, 16),
                GTOreDictUnificator.get(OrePrefixes.circuit, Materials.UV, 16),
                ItemList.Machine_HV_SolarPanel.get(64),
                ItemList.Machine_EV_SolarPanel.get(64),
                ItemList.Machine_IV_SolarPanel.get(64),
                ItemList.Machine_LuV_SolarPanel.get(64))
            .fluidInputs(Materials.SolderingAlloy.getMolten(4608))
            .itemOutputs(getStackForm(1))
            .eut(TierEU.RECIPE_UV)
            .duration(400)
            .addTo(RecipeMaps.assemblerRecipes);
    }

    @Override
    public IStructureDefinition<SolarEnergyArray> getStructure_EM() {
        if (structure == null) {
            structure = StructureDefinition.<SolarEnergyArray>builder()
                .addShape(MAIN, shape("solararray", 31))
                .addElement('A', ofBlock(GregTechAPI.sBlockCasings10, 6))
                .addElement('B', ofBlock(GregTechAPI.sBlockCasings10, 7))
                .addElement('C', ofBlock(GregTechAPI.sBlockCasings8, 7))
                .addElement('D', ofBlock(GregTechAPI.sBlockCasings9, 13))
                .addElement(
                    'E',
                    serviceCasing(
                        SolarEnergyArray.class,
                        TTCasingsContainer.sBlockCasingsTT,
                        1,
                        BlockGTCasingsTT.textureOffset + 1))
                .addElement('F', ofBlock(TTCasingsContainer.sBlockCasingsTT, 2))
                .addElement('G', ofBlock(TTCasingsContainer.sBlockCasingsTT, 3))
                .build();
        }
        return structure;
    }

    @Override
    public IMetaTileEntity newMetaEntity(IGregTechTileEntity tile) {
        return new SolarEnergyArray(mName);
    }

    @Override
    public String getLocalName() {
        return StatCollector.translateToLocal(NAME);
    }

    private boolean hasWirelessUpgrade() {
        ItemStack stack = getControllerSlot();
        return stack != null && stack.isItemEqual(wirelessUpgrade);
    }

    @Override
    protected boolean wireless() {
        return wireless;
    }

    @Override
    protected void updateOutputMode() {
        wireless = hasWirelessUpgrade();
    }

    /** Rechecks the dynamo requirement when the controller upgrade changes. */
    @Override
    protected boolean cyclicUpdate_EM() {
        return wireless != hasWirelessUpgrade() || super.cyclicUpdate_EM();
    }

    @Override
    public CheckRecipeResult checkProcessing_EM() {
        mMaxProgresstime = 20;
        return RUNNING;
    }

    @Override
    public boolean onRunningTick(ItemStack stack) {
        generate(POWER);
        return true;
    }

    @Override
    protected MultiblockTooltipBuilder createTooltip() {
        return new MultiblockTooltipBuilder().addMachineType(getLocalName())
            .addInfo(StatCollector.translateToLocal(NAME + ".power"))
            .addInfo(StatCollector.translateToLocal(NAME + ".mode"))
            .beginStructureBlock(31, 13, 32, false)
            .addController(StatCollector.translateToLocal(LANG + "controller"))
            .addMaintenanceHatch(StatCollector.translateToLocal(LANG + "solar.casings"), 1)
            .addDynamoHatch(StatCollector.translateToLocal(LANG + "solar.casings"), 1)
            .toolTipFinisher("GTNH Adjust");
    }

    @Override
    public ITexture[] getTexture(IGregTechTileEntity tile, ForgeDirection side, ForgeDirection front, int color,
        boolean active, boolean redstone) {
        ITexture casing = casingTexturePages[0][12];
        if (side != front) return new ITexture[] { casing };
        ITexture overlay = TextureFactory.builder()
            .addIcon(active ? OVERLAY_DTPF_ON : OVERLAY_DTPF_OFF)
            .extFacing()
            .build();
        if (!active) return new ITexture[] { casing, overlay };
        return new ITexture[] { casing, overlay, TextureFactory.builder()
            .addIcon(OVERLAY_FUSION1_GLOW)
            .extFacing()
            .glow()
            .build() };
    }
}
