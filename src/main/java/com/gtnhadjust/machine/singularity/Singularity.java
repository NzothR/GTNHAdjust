// SPDX-License-Identifier: MIT
// Structure, crafting recipe and production rules adapted from GT-Not-Hard by z1564058782 and contributors.
package com.gtnhadjust.machine.singularity;

import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofBlock;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofChain;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.onElementPass;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.transpose;
import static gregtech.api.enums.HatchElement.Energy;
import static gregtech.api.enums.HatchElement.ExoticEnergy;
import static gregtech.api.enums.HatchElement.Maintenance;
import static gregtech.api.enums.HatchElement.OutputBus;
import static gregtech.api.enums.HatchElement.OutputHatch;
import static gregtech.api.util.GTStructureUtility.buildHatchAdder;
import static gregtech.api.util.GTStructureUtility.ofHatchAdder;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.google.common.collect.ImmutableMap;
import com.gtnewhorizon.structurelib.alignment.constructable.ISurvivalConstructable;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.ISurvivalBuildEnvironment;
import com.gtnewhorizon.structurelib.structure.StructureDefinition;
import com.gtnewhorizons.modularui.api.math.Alignment;
import com.gtnewhorizons.modularui.common.widget.DynamicPositionedColumn;
import com.gtnewhorizons.modularui.common.widget.FakeSyncWidget;
import com.gtnewhorizons.modularui.common.widget.SlotWidget;
import com.gtnewhorizons.modularui.common.widget.TextWidget;
import com.gtnhadjust.machine.infinitedivinity.InfiniteFilterCard.Rule;
import com.gtnhadjust.machine.mineralintegrator.MineralMEHatch;

import gregtech.api.GregTechAPI;
import gregtech.api.enums.GTValues;
import gregtech.api.enums.ItemList;
import gregtech.api.enums.Materials;
import gregtech.api.enums.OrePrefixes;
import gregtech.api.enums.Textures.BlockIcons;
import gregtech.api.enums.TierEU;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEExtendedPowerMultiBlockBase;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.recipe.check.SimpleCheckRecipeResult;
import gregtech.api.render.TextureFactory;
import gregtech.api.structure.error.ErrorType;
import gregtech.api.structure.error.StructureError;
import gregtech.api.structure.error.StructureErrors;
import gregtech.api.util.GTModHandler;
import gregtech.api.util.GTUtility;
import gregtech.api.util.GTUtility.ItemId;
import gregtech.api.util.MultiblockTooltipBuilder;
import gregtech.api.util.shutdown.ShutDownReason;
import gregtech.common.misc.WirelessNetworkManager;

public final class Singularity extends MTEExtendedPowerMultiBlockBase<Singularity>
    implements ISurvivalConstructable, MineralMEHatch.Owner {

    private static final String NAME = "gtnhadjust.machine.singularity";
    private static final String MAIN = "main";
    static final int DURATION = 128;
    private static final CheckRecipeResult ME_OFFLINE = SimpleCheckRecipeResult.ofFailure("singularity_me_offline");
    private static final CheckRecipeResult ME_SUPPLYING = SimpleCheckRecipeResult.ofSuccess("singularity_me_supplying");
    private static int casingTexture;
    private static IStructureDefinition<Singularity> structure;
    private final SingularityRecipes recipes;
    private int casings;
    private MineralMEHatch meHatch;
    private MineralMEHatch publishedHatch;
    private SingularityRecipes.Pool cyclePool;
    private SingularityRecipes.Pool filteredPool;
    private List<Rule> cycleFilters;
    private int selectorCount;
    private int productKinds;
    private long requiredPower;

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

    public List<ItemStack> products(ItemStack selector) {
        var pool = recipes.products(selector);
        return pool == null ? Collections.emptyList() : pool.products();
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
                    ofChain(
                        ofHatchAdder(Singularity::addMEHatch, casingTexture(), 1),
                        buildHatchAdder(Singularity.class).atLeast(
                            ImmutableMap.of(Maintenance, 1, OutputBus, 0, OutputHatch, 0, Energy, 0, ExoticEnergy, 0))
                            .casingIndex(casingTexture())
                            .hint(1)
                            .buildAndChain(
                                onElementPass(machine -> machine.casings++, ofBlock(GregTechAPI.sBlockCasings4, 2)))))
                .build();
        }
        return structure;
    }

    private boolean addMEHatch(IGregTechTileEntity tile, int texture) {
        if (!(tile.getMetaTileEntity() instanceof MineralMEHatch hatch) || meHatch != null || !hatch.availableTo(this))
            return false;
        hatch.updateTexture(texture);
        meHatch = hatch;
        return true;
    }

    @Override
    public void clearHatches() {
        super.clearHatches();
        meHatch = null;
    }

    private static int casingTexture() {
        if (casingTexture == 0) {
            casingTexture = BlockIcons.getTextureIndex(
                BlockIcons.getCasingTextureForId(GTUtility.getCasingTextureIndex(GregTechAPI.sBlockCasings4, 2)));
        }
        return casingTexture;
    }

    @Override
    public void checkMachine(IGregTechTileEntity tile, ItemStack stack, List<StructureError> errors) {
        casings = 0;
        if (!checkPiece(MAIN, 1, 1, 0, errors)) return;

        if (casings < 4) errors.add(StructureErrors.missingCasings(casings, 4));
        if (meHatch == null) errors.add(StructureErrors.missingHatch(MineralMEHatch.stack()));
        int maintenance = mMaintenanceHatches.size();
        if (maintenance != 1) {
            errors.add(StructureErrors.hatchCount(ErrorType.NOT_MATCH, Maintenance, maintenance, 1));
        }
    }

    @Override
    public void construct(ItemStack stack, boolean hintsOnly) {
        buildPiece(MAIN, stack, hintsOnly, 1, 1, 0);
    }

    @Override
    public int survivalConstruct(ItemStack stack, int budget, ISurvivalBuildEnvironment environment) {
        return mMachine ? -1 : survivalBuildPiece(MAIN, stack, 1, 1, 0, budget, environment, false, true);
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
            .addInfo(StatCollector.translateToLocal(NAME + ".power_source"))
            .beginStructureBlock(3, 3, 3, true)
            .addController(StatCollector.translateToLocal(NAME + ".front"))
            .addCasingInfoRange(StatCollector.translateToLocal(NAME + ".casing"), 4, 23, false)
            .addMaintenanceHatch(StatCollector.translateToLocal(NAME + ".hatch"), 1)
            .addOtherStructurePart(
                StatCollector.translateToLocal(MineralMEHatch.NAME_KEY),
                StatCollector.translateToLocal(NAME + ".hatch"))
            .toolTipFinisher();
    }

    @Override
    public void getWailaNBTData(EntityPlayerMP player, TileEntity tile, NBTTagCompound tag, World world, int x, int y,
        int z) {
        // The multiblock default encodes every pending output stack, even when the GUI hides recipe details.
        tag.setBoolean("incompleteStructure", !mMachine);
        tag.setBoolean("hasProblems", getIdealStatus() > getRepairStatus());
        tag.setFloat("efficiency", mEfficiency / 100.0F);
        tag.setBoolean("isActive", getBaseMetaTileEntity().isActive());
    }

    @Override
    public boolean showRecipeTextInGUI() {
        return false;
    }

    @Override
    protected SingularityGui getGui() {
        return new SingularityGui(this);
    }

    @Override
    protected void drawTexts(DynamicPositionedColumn screen, SlotWidget controllerSlot) {
        super.drawTexts(screen, controllerSlot);
        screen.widget(
            TextWidget.dynamicString(this::generateCurrentProgress)
                .setSynced(false)
                .setTextAlignment(Alignment.CenterLeft)
                .setEnabled(widget -> mMaxProgresstime > 0))
            .widget(new FakeSyncWidget.IntegerSyncer(() -> mProgresstime, value -> mProgresstime = value))
            .widget(new FakeSyncWidget.IntegerSyncer(() -> mMaxProgresstime, value -> mMaxProgresstime = value));
        screen.widget(
            TextWidget.dynamicString(() -> productKindsText(productKinds))
                .setSynced(false)
                .setTextAlignment(Alignment.CenterLeft)
                .setEnabled(widget -> productKinds > 0))
            .widget(new FakeSyncWidget.IntegerSyncer(this::productKinds, value -> productKinds = value));
        screen.widget(
            TextWidget.dynamicString(() -> powerText(requiredPower))
                .setSynced(false)
                .setTextAlignment(Alignment.CenterLeft)
                .setEnabled(widget -> requiredPower > 0))
            .widget(new FakeSyncWidget.LongSyncer(this::requiredPower, value -> requiredPower = value));
    }

    static String productKindsText(int kinds) {
        return StatCollector.translateToLocalFormatted(NAME + ".product_kinds", kinds);
    }

    static String powerText(long power) {
        return StatCollector.translateToLocalFormatted(NAME + ".power", String.format(Locale.ROOT, "%,d", power));
    }

    static long euPerTick(int kinds, int selectors) {
        return (kinds * TierEU.UV + selectors - 1) / selectors;
    }

    static String voltageText(long power) {
        StringJoiner result = new StringJoiner(" + ");
        for (int tier = GTValues.V.length - 1; tier >= 0 && power > 0; tier--) {
            long amps = power / GTValues.V[tier];
            if (amps == 0) continue;
            result.add(amps + "A " + GTValues.VN[tier]);
            power %= GTValues.V[tier];
        }
        if (power > 0) result.add(power + " EU/t");
        return result.toString();
    }

    int productKinds() {
        return productKinds;
    }

    long requiredPower() {
        return requiredPower;
    }

    @Override
    public void loadNBTData(NBTTagCompound tag) {
        super.loadNBTData(tag);
        // Retire queued random outputs from saves created before the ME conversion.
        mOutputItems = null;
        mProgresstime = 0;
        mMaxProgresstime = 0;
        lEUt = 0;
    }

    @Override
    protected void runMachine(IGregTechTileEntity tile, long tick) {
        if (!tile.isAllowedToWork()) {
            resetSupply();
            return;
        }

        ItemStack selector = getControllerSlot();
        SingularityRecipes.Pool selected = recipes.products(selector);
        if (selected == null) {
            resetSupply();
            checkRecipeResult = CheckRecipeResultRegistry.NO_RECIPE;
            return;
        }

        MineralMEHatch hatch = meHatch;
        int count = selector.stackSize;
        List<Rule> filters = hatch == null ? Collections.emptyList() : hatch.filters();
        if (cyclePool != selected || selectorCount != count
            || cycleFilters != filters
            || publishedHatch != null && (publishedHatch != hatch || !publishedHatch.isPublishedFor(this))) {
            resetSupply();
            cyclePool = selected;
            selectorCount = count;
            cycleFilters = filters;
            Rule rule = Rule.select(filters, ItemId.createWithoutNBT(selector));
            filteredPool = rule == null ? selected
                : new SingularityRecipes.Pool(
                    selected.products()
                        .stream()
                        .filter(rule::allows)
                        .collect(java.util.stream.Collectors.toList()));
            productKinds = filteredPool.size();
            requiredPower = euPerTick(productKinds, count);
        }
        if (hatch == null || !hatch.availableTo(this) || !hatch.isNetworkActive()) {
            pauseSupply();
            checkRecipeResult = ME_OFFLINE;
            return;
        }

        if (productKinds == 0) {
            checkRecipeResult = CheckRecipeResultRegistry.NO_RECIPE;
            return;
        }
        if (!drawPower(tile)) {
            pauseSupply();
            checkRecipeResult = CheckRecipeResultRegistry.insufficientPower(requiredPower);
            return;
        }

        mMaxProgresstime = DURATION;
        mEfficiency = 10000;
        lEUt = -requiredPower;
        if (++mProgresstime == DURATION) {
            mProgresstime = 0;
            if (publishedHatch == null) {
                publishedHatch = hatch;
                hatch.publish(this, filteredPool.createStock(), null);
            }
        }
        checkRecipeResult = publishedHatch == null ? CheckRecipeResultRegistry.SUCCESSFUL : ME_SUPPLYING;
    }

    private boolean drawPower(IGregTechTileEntity tile) {
        if (!mEnergyHatches.isEmpty() || !mExoticEnergyHatches.isEmpty()) {
            return requiredPower <= getMaxInputEu() && drainEnergyInput(requiredPower);
        }
        var owner = tile.getOwnerUuid();
        return owner != null && WirelessNetworkManager.addEUToGlobalEnergyMap(owner, -requiredPower);
    }

    @Override
    public boolean canExposeInfiniteProducts(MineralMEHatch hatch) {
        return publishedHatch == hatch && meHatch == hatch
            && isValid()
            && mMachine
            && getBaseMetaTileEntity().isAllowedToWork();
    }

    private void pauseSupply() {
        MineralMEHatch hatch = publishedHatch;
        publishedHatch = null;
        if (hatch != null) hatch.publish(this, null, null);
        mProgresstime = 0;
        mMaxProgresstime = 0;
        lEUt = 0;
    }

    private void resetSupply() {
        pauseSupply();
        cyclePool = null;
        filteredPool = null;
        cycleFilters = null;
        selectorCount = 0;
        productKinds = 0;
        requiredPower = 0;
    }

    @Override
    public void stopMachine(@Nonnull ShutDownReason reason) {
        resetSupply();
        super.stopMachine(reason);
    }

    @Override
    public void onRemoval() {
        resetSupply();
        super.onRemoval();
    }

    @Override
    public void onUnload() {
        resetSupply();
        super.onUnload();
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
