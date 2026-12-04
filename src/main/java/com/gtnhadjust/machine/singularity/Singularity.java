// SPDX-License-Identifier: MIT
// Structure, crafting recipe and production rules adapted from GT-Not-Hard by z1564058782 and contributors.
package com.gtnhadjust.machine.singularity;

import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofBlock;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.onElementPass;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.transpose;
import static gregtech.api.enums.HatchElement.Maintenance;
import static gregtech.api.enums.HatchElement.OutputBus;
import static gregtech.api.enums.HatchElement.OutputHatch;
import static gregtech.api.util.GTStructureUtility.buildHatchAdder;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.structurelib.alignment.constructable.ISurvivalConstructable;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.ISurvivalBuildEnvironment;
import com.gtnewhorizon.structurelib.structure.StructureDefinition;

import gregtech.api.GregTechAPI;
import gregtech.api.enums.ItemList;
import gregtech.api.enums.Materials;
import gregtech.api.enums.OrePrefixes;
import gregtech.api.enums.Textures.BlockIcons;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEExtendedPowerMultiBlockBase;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.render.TextureFactory;
import gregtech.api.util.GTModHandler;
import gregtech.api.util.GTUtility;
import gregtech.api.util.MultiblockTooltipBuilder;

public final class Singularity extends MTEExtendedPowerMultiBlockBase<Singularity> implements ISurvivalConstructable {

    private static final String NAME = "gtnhadjust.machine.singularity";
    private static final String MAIN = "main";
    static final int DURATION = 60;
    private static final int DRAWS = 64;
    private static final int ITEMS_PER_DRAW = 64;
    private static int casingTexture;
    private static IStructureDefinition<Singularity> structure;
    private final SingularityRecipes recipes;
    private int casings;

    public Singularity() {
        super(31007, NAME, "Singularity");
        recipes = new SingularityRecipes(getStackForm(1));
    }

    private Singularity(String name, SingularityRecipes recipes) {
        super(name);
        this.recipes = recipes;
    }

    public void registerCraftingRecipe() {
        GTModHandler.addCraftingRecipe(
            getStackForm(1),
            GTModHandler.RecipeBits.NOT_REMOVABLE | GTModHandler.RecipeBits.REVERSIBLE
                | GTModHandler.RecipeBits.BUFFERED
                | GTModHandler.RecipeBits.DISMANTLEABLE,
            new Object[] { "CBC", "FMF", "CBC", 'M', ItemList.Hull_MV, 'B', OrePrefixes.pipeLarge.get(Materials.Steel),
                'C', OrePrefixes.circuit.get(Materials.HV), 'F', ItemList.Electric_Pump_HV });
    }

    public void loadEcosystem() {
        recipes.load();
    }

    @Override
    public IMetaTileEntity newMetaEntity(IGregTechTileEntity tile) {
        return new Singularity(mName, recipes);
    }

    @Override
    public String getLocalName() {
        return StatCollector.translateToLocal(NAME);
    }

    @Override
    public RecipeMap<?> getRecipeMap() {
        return recipes.map;
    }

    @Override
    public IStructureDefinition<Singularity> getStructureDefinition() {
        if (structure == null) {
            structure = StructureDefinition.<Singularity>builder()
                .addShape(
                    MAIN,
                    transpose(
                        new String[][] { { "hhh", "hhh", "hhh" }, { "h~h", "h-h", "hhh" }, { "hhh", "hhh", "hhh" } }))
                .addElement(
                    'h',
                    buildHatchAdder(Singularity.class).atLeast(OutputHatch, OutputBus, Maintenance)
                        .casingIndex(casingTexture())
                        .hint(1)
                        .buildAndChain(
                            onElementPass(machine -> machine.casings++, ofBlock(GregTechAPI.sBlockCasings4, 2))))
                .build();
        }
        return structure;
    }

    private static int casingTexture() {
        if (casingTexture == 0) {
            casingTexture = BlockIcons.getTextureIndex(
                BlockIcons.getCasingTextureForId(GTUtility.getCasingTextureIndex(GregTechAPI.sBlockCasings4, 2)));
        }
        return casingTexture;
    }

    @Override
    public boolean checkMachine(IGregTechTileEntity tile, ItemStack stack) {
        casings = 0;
        return checkPiece(MAIN, 1, 1, 0) && casings >= 4
            && mMaintenanceHatches.size() == 1
            && !mOutputBusses.isEmpty()
            && !mOutputHatches.isEmpty();
    }

    @Override
    public void construct(ItemStack stack, boolean hintsOnly) {
        buildPiece(MAIN, stack, hintsOnly, 1, 1, 0);
    }

    @Override
    public int survivalConstruct(ItemStack stack, int budget, ISurvivalBuildEnvironment environment) {
        return mMachine ? -1 : survivialBuildPiece(MAIN, stack, 1, 1, 0, budget, environment, false, true);
    }

    @Override
    public ITexture[] getTexture(IGregTechTileEntity tile, ForgeDirection side, ForgeDirection facing, int colorIndex,
        boolean active, boolean redstone) {
        ITexture casing = BlockIcons.casingTexturePages[0][casingTexture()];
        if (side != facing) return new ITexture[] { casing };
        return new ITexture[] { casing, TextureFactory.builder()
            .addIcon(active ? BlockIcons.OVERLAY_FRONT_ORE_FACTORY_ACTIVE : BlockIcons.OVERLAY_FRONT_ORE_FACTORY)
            .extFacing()
            .build(),
            TextureFactory.builder()
                .addIcon(
                    active ? BlockIcons.OVERLAY_FRONT_ORE_FACTORY_ACTIVE_GLOW
                        : BlockIcons.OVERLAY_FRONT_ORE_FACTORY_GLOW)
                .extFacing()
                .glow()
                .build() };
    }

    @Override
    protected MultiblockTooltipBuilder createTooltip() {
        return new MultiblockTooltipBuilder().addMachineType(StatCollector.translateToLocal(SingularityRecipes.NAME))
            .addInfo(StatCollector.translateToLocal(NAME + ".selector"))
            .addInfo(StatCollector.translateToLocal(NAME + ".production"))
            .beginStructureBlock(3, 3, 3, true)
            .addController(StatCollector.translateToLocal(NAME + ".front"))
            .addCasingInfoRange(StatCollector.translateToLocal(NAME + ".casing"), 4, 22, false)
            .addMaintenanceHatch(StatCollector.translateToLocal(NAME + ".hatch"), 1)
            .addOutputBus(StatCollector.translateToLocal(NAME + ".hatch"), 1)
            .addOutputHatch(StatCollector.translateToLocal(NAME + ".hatch"), 1)
            .toolTipFinisher();
    }

    @Override
    public CheckRecipeResult checkProcessing() {
        ItemStack selector = getControllerSlot();
        List<ItemStack> pool = recipes.products(selector);
        if (pool.isEmpty()) return CheckRecipeResultRegistry.NO_RECIPE;

        long multiplier = selector.stackSize < 31 ? 1L << selector.stackSize : Integer.MAX_VALUE;
        long itemsPerDraw = ITEMS_PER_DRAW * multiplier;
        int[] draws = new int[pool.size()];
        Random random = getBaseMetaTileEntity().getWorld().rand;
        for (int i = 0; i < DRAWS; i++) {
            draws[random.nextInt(pool.size())]++;
        }

        // GT combines the output stacks into a long-valued histogram before it visits the output buses.
        var outputs = new ArrayList<ItemStack>();
        for (int i = 0; i < draws.length; i++) {
            long remaining = draws[i] * itemsPerDraw;
            while (remaining > 0) {
                int amount = (int) Math.min(remaining, Integer.MAX_VALUE);
                outputs.add(GTUtility.copyAmountUnsafe(amount, pool.get(i)));
                remaining -= amount;
            }
        }
        mOutputItems = outputs.toArray(new ItemStack[0]);
        mMaxProgresstime = DURATION;
        lEUt = 0;
        mEfficiencyIncrease = 10000;
        return CheckRecipeResultRegistry.SUCCESSFUL;
    }

    @Override
    public boolean isCorrectMachinePart(ItemStack stack) {
        return true;
    }

    @Override
    public int getMaxEfficiency(ItemStack stack) {
        return 10000;
    }

    @Override
    public int getDamageToComponent(ItemStack stack) {
        return 0;
    }

    @Override
    public boolean explodesOnComponentBreak(ItemStack stack) {
        return false;
    }
}
