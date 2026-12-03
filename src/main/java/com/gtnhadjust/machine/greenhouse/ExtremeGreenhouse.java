package com.gtnhadjust.machine.greenhouse;

import static com.gtnhadjust.machine.greenhouse.ExtremeGreenhouseStructure.CASING;
import static com.gtnhadjust.machine.greenhouse.ExtremeGreenhouseStructure.MAIN;
import static com.gtnhadjust.machine.greenhouse.ExtremeGreenhouseStructure.X;
import static com.gtnhadjust.machine.greenhouse.ExtremeGreenhouseStructure.Y;
import static com.gtnhadjust.machine.greenhouse.ExtremeGreenhouseStructure.Z;
import static gregtech.api.enums.HatchElement.Energy;
import static gregtech.api.enums.HatchElement.ExoticEnergy;
import static gregtech.api.enums.HatchElement.InputBus;
import static gregtech.api.enums.HatchElement.InputHatch;
import static gregtech.api.enums.HatchElement.Maintenance;
import static gregtech.api.enums.HatchElement.OutputBus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;

import com.cleanroommc.modularui.drawable.UITexture;
import com.gtnewhorizon.cropsnh.api.ISeedData;
import com.gtnewhorizon.cropsnh.farming.SeedData;
import com.gtnewhorizon.cropsnh.farming.SeedStats;
import com.gtnewhorizon.cropsnh.reference.Constants;
import com.gtnewhorizon.cropsnh.utility.IFDropTable;
import com.gtnewhorizon.structurelib.alignment.IAlignmentLimits;
import com.gtnewhorizon.structurelib.alignment.constructable.ISurvivalConstructable;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.ISurvivalBuildEnvironment;
import com.science.gtnl.api.IGreenHouse;
import com.science.gtnl.common.greenhouse.GreenHouseModes;
import com.science.gtnl.common.greenhouse.GreenHouseRecipeInfo;
import com.science.gtnl.utils.enums.GTNLItemList;
import com.science.gtnl.utils.machine.greenHouseManager.GreenHouseMode;
import com.science.gtnl.utils.machine.greenHouseManager.GreenHouseStoredCrop;
import com.science.gtnl.utils.machine.greenHouseManager.GreenHouseViewMode;
import com.xyp.gtneverreset.common.machine.multiMachineBase.GTNRMultiBlockBase;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadProcessingLogic;
import com.xyp.gtneverreset.utils.enums.MachineModuleType;

import gregtech.api.enums.GTValues;
import gregtech.api.enums.Textures;
import gregtech.api.enums.VoidingMode;
import gregtech.api.interfaces.IOutputBus;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.modularui2.GTGuiTextures;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.render.TextureFactory;
import gregtech.api.structure.error.StructureError;
import gregtech.api.structure.error.StructureErrors;
import gregtech.api.util.GTModHandler;
import gregtech.api.util.GTUtility;
import gregtech.common.tileentities.machines.IDualInputHatch;

@IMetaTileEntity.SkipGenerateDescription
public final class ExtremeGreenhouse extends GTNRMultiBlockBase<ExtremeGreenhouse>
    implements IGreenHouse, ISurvivalConstructable {

    private static final String NAME = "gtnhadjust.machine.extreme_greenhouse";
    static final int MIN_GLASS_TIER = 3;
    static final int WATER_PER_SEED = 1000;
    private static final UITexture[] MODE_ICONS = { GTGuiTextures.OVERLAY_BUTTON_ALLOW_INPUT,
        GTGuiTextures.OVERLAY_BUTTON_CYCLIC, GTGuiTextures.OVERLAY_BUTTON_ALLOW_OUTPUT };
    private static ItemStack controller;

    private final List<GreenHouseStoredCrop> crops = new ArrayList<>();
    private IFDropTable dropTracker = new IFDropTable();
    private IFDropTable guiDropTracker = new IFDropTable();
    private GreenHouseViewMode viewMode = GreenHouseViewMode.STATUS;
    private int glassTier = -1;
    private int casings;

    private ExtremeGreenhouse() {
        super(31004, NAME, "Extreme Greenhouse");
    }

    private ExtremeGreenhouse(String name) {
        super(name);
    }

    /** Registers the controller before GregTech closes MTE registration. */
    public static void register() {
        controller = new ExtremeGreenhouse().getStackForm(1);
    }

    /** Combines the two existing greenhouse controllers. */
    public static void registerRecipe() {
        GTModHandler.addShapelessCraftingRecipe(
            controller.copy(),
            new Object[] { GTNLItemList.SteamGreenhouseModule.get(1),
                kubatech.api.enums.ItemList.ExtremeIndustrialGreenhouse.get(1) });
    }

    @Override
    public IMetaTileEntity newMetaEntity(IGregTechTileEntity tile) {
        return new ExtremeGreenhouse(mName);
    }

    @Override
    public IStructureDefinition<ExtremeGreenhouse> getStructureDefinition() {
        return ExtremeGreenhouseStructure.DEFINITION;
    }

    @Override
    protected IAlignmentLimits getInitialAlignmentLimits() {
        return (direction, rotation, flip) -> direction.offsetY == 0 && rotation.isNotRotated() && flip.isNotFlipped();
    }

    @Override
    public void construct(ItemStack stack, boolean hintsOnly) {
        buildPiece(MAIN, stack, hintsOnly, X, Y, Z);
    }

    @Override
    public int survivalConstruct(ItemStack stack, int budget, ISurvivalBuildEnvironment environment) {
        return mMachine ? -1 : survivalBuildPiece(MAIN, stack, X, Y, Z, budget, environment, false, true);
    }

    /** Counts the original farm casings after allowing the GTNR hatches in their positions. */
    void countCasing() {
        casings++;
    }

    /** Receives the matched glass tier from StructureLib. */
    void setGlassTier(int tier) {
        glassTier = tier;
    }

    int glassTier() {
        return glassTier;
    }

    /** Adds an allowed GTNR module through the base machine's hatch registration. */
    boolean addGreenhouseModule(IGregTechTileEntity tile, int texture) {
        return addParameterModuleToMachineList(tile, texture);
    }

    @Override
    protected void checkMachineStructure(IGregTechTileEntity tile, ItemStack stack, List<StructureError> errors) {
        glassTier = -1;
        casings = 0;
        if (!checkPiece(MAIN, X, Y, Z, errors)) return;
        checkCasingMin(errors, casings, 70);
        if (glassTier < MIN_GLASS_TIER) errors.add(StructureErrors.glassTierNotEnough(MIN_GLASS_TIER));
        for (var hatch : mEnergyHatches) {
            if (glassTier < hatch.getTierForStructure()) {
                errors.add(StructureErrors.glassTierNotEnough(hatch.getTierForStructure()));
                break;
            }
        }
        for (var hatch : mExoticEnergyHatches) {
            int tier = GTUtility.getTier(hatch.maxEUInput());
            if (glassTier < tier) {
                errors.add(StructureErrors.glassTierNotEnough(tier));
                break;
            }
        }
    }

    @Override
    protected void checkMachineHatches(List<StructureError> errors) {
        checkHatchRange(errors, Maintenance, 1, 1);
        checkHatchRange(errors, Energy.or(ExoticEnergy), 1, Integer.MAX_VALUE);
        checkHatchRange(errors, InputBus, 1, Integer.MAX_VALUE);
        checkHatchRange(errors, InputHatch, 1, Integer.MAX_VALUE);
        checkHatchRange(errors, OutputBus, 1, Integer.MAX_VALUE);
    }

    @Override
    public int getParameterModuleLimit(MachineModuleType type) {
        return switch (type) {
            case Thread, PowerConsumption, Parallel, Speed, Overclock -> 1;
            default -> 0;
        };
    }

    @Override
    protected List<IDualInputHatch> getRecipePatternInputs() {
        return Collections.emptyList();
    }

    @Override
    public void endRecipeProcessing() {
        super.endRecipeProcessing();
        ((ExtremeGreenhouseProcessing) processingLogic).finishLaunch(getCheckRecipeResult().wasSuccessful());
    }

    @Override
    protected boolean usesInstantThreadFill() {
        return true;
    }

    @Override
    protected RecipeThreadProcessingLogic createRecipeThreadProcessingLogic() {
        return new ExtremeGreenhouseProcessing(this);
    }

    @Override
    protected CheckRecipeResult doCheckRecipe() {
        return ((ExtremeGreenhouseProcessing) processingLogic).plan(remainingPower());
    }

    @Override
    protected boolean hasPerfectOverclock() {
        return true;
    }

    @Override
    public boolean supportsInputSeparation() {
        return false;
    }

    @Override
    public boolean supportsSingleRecipeLocking() {
        return false;
    }

    @Override
    public boolean supportsMachineModeSwitch() {
        return true;
    }

    @Override
    public void setMachineMode(int mode) {
        super.setMachineMode(mode >= MODE_INPUT && mode <= MODE_OUTPUT ? mode : MODE_INPUT);
    }

    @Override
    public int nextMachineMode() {
        setMachineMode((getMachineMode() + 1) % 3);
        return getMachineMode();
    }

    @Override
    public String getMachineModeKey() {
        return switch (getMachineMode()) {
            case MODE_FARM -> "gtnl.machine.eden_garden.mode.operating";
            case MODE_OUTPUT -> "gtnl.machine.eden_garden.mode.output";
            default -> "gtnl.machine.eden_garden.mode.input";
        };
    }

    @Override
    public int getMaxSeedTypes() {
        return 1 + getThreadModuleBonus();
    }

    /** Keep previously accepted threads runnable after the installed capacity has been reduced. */
    @Override
    public int getMaxRecipeThreads() {
        int threads = 1;
        int moduleThreads = getThreadModuleBonus();
        for (var task : getRecipeThreadTasks()) {
            threads = Math.max(threads, task.getThread() + 1 - moduleThreads);
        }
        return threads;
    }

    @Override
    public int getMaxSeedCount() {
        return Integer.MAX_VALUE;
    }

    @Override
    public int getIndustrialFarmTier() {
        long voltage = 0;
        for (var hatch : mEnergyHatches) voltage = Math.max(voltage, hatch.maxEUInput());
        for (var hatch : mExoticEnergyHatches) voltage = Math.max(voltage, hatch.maxEUInput());
        return Math.min(glassTier < 0 ? MIN_GLASS_TIER : glassTier, GTUtility.getTier(voltage));
    }

    @Override
    public long getIndustrialFarmEUt() {
        return GTValues.V[MIN_GLASS_TIER] / 2;
    }

    @Override
    public boolean forcesBestSeedStats() {
        return true;
    }

    @Override
    public boolean shouldUseCurrentBiome() {
        return false;
    }

    @Override
    public double getGreenHouseOutputMultiplier() {
        return Math.scalb(1.0d, Math.max(0, glassTier - MIN_GLASS_TIER));
    }

    @Override
    public double getCropDropChanceMultiplier(ISeedData seed) {
        return 1 + 6.0d / Math.max(
            1,
            seed.getCrop()
                .getTier());
    }

    @Override
    public double getDropTableChance(ISeedData seed, ItemStack stack, int baseChance) {
        return 1.0d;
    }

    @Override
    public ISeedData createRuntimeSeedData(ItemStack stack) {
        ISeedData seed = IGreenHouse.super.createRuntimeSeedData(stack);
        if (seed == null) return null;
        ItemStack simulated = stack.copy();
        simulated.stackSize = 1;
        SeedStats stats = new SeedStats(
            Constants.MAX_SEED_STAT,
            Constants.MAX_SEED_STAT,
            Constants.MAX_SEED_STAT,
            true);
        simulated.setTagCompound(stats.writeToNBT(new NBTTagCompound()));
        return new SeedData(seed.getCrop(), stats, simulated);
    }

    @Override
    public int getMaxProgressTime() {
        return getRecipeThreadTasks().isEmpty() ? 0 : Math.max(1, mMaxProgresstime);
    }

    @Override
    public void setMaxProgressTime(int time) {
        mMaxProgresstime = time;
    }

    @Override
    public void setLEUt(long eut) {
        lEUt = eut;
    }

    @Override
    public int getWaterUsage() {
        return (int) Math.min(Integer.MAX_VALUE, (long) getEffectiveStoredCropCount() * WATER_PER_SEED);
    }

    @Override
    public ArrayList<? extends IOutputBus> getOutputBus() {
        return mOutputBusses;
    }

    @Override
    public List<GreenHouseStoredCrop> getStoredCrops() {
        return crops;
    }

    @Override
    public CheckRecipeResult tryAddCropStack(ItemStack stack, boolean simulate) {
        var result = IGreenHouse.super.tryAddCropStack(stack, simulate);
        if (result.wasSuccessful() && !simulate) markDirty();
        return result;
    }

    @Override
    public CheckRecipeResult tryAddBlockUnderStack(ItemStack stack, boolean simulate) {
        var result = IGreenHouse.super.tryAddBlockUnderStack(stack, simulate);
        if (result.wasSuccessful() && !simulate) markDirty();
        return result;
    }

    @Override
    public GreenHouseViewMode getGreenHouseViewMode() {
        return viewMode;
    }

    @Override
    public void setGreenHouseViewMode(GreenHouseViewMode mode) {
        viewMode = mode;
        if (getBaseMetaTileEntity() != null && getBaseMetaTileEntity().isServerSide()) markDirty();
    }

    @Override
    public IFDropTable getIndustrialFarmDropTracker() {
        return dropTracker;
    }

    @Override
    public void setIndustrialFarmDropTracker(IFDropTable tracker) {
        dropTracker = tracker;
    }

    @Override
    public IFDropTable getIndustrialFarmGuiDropTracker() {
        return guiDropTracker;
    }

    @Override
    public void setIndustrialFarmGuiDropTracker(IFDropTable tracker) {
        guiDropTracker = tracker;
    }

    @Override
    public int getSetupPhase() {
        return setupPhaseFromMachineMode(getMachineMode());
    }

    @Override
    public void setSetupPhase(int phase) {
        setMachineMode(machineModeFromSetupPhase(phase));
    }

    @Override
    public GreenHouseMode getMode() {
        return GreenHouseModes.Normal;
    }

    @Override
    public void setMode(GreenHouseMode mode) {}

    @Override
    public boolean isUseNoHumidity() {
        return false;
    }

    @Override
    public void setUseNoHumidity(boolean noHumidity) {}

    @Override
    public void setGreenHouseOutputItems(ItemStack[] outputs) {
        mOutputItems = outputs;
    }

    @Override
    public boolean addItemOutputsToGreenHouse(ItemStack[] outputs) {
        return addItemOutputs(outputs);
    }

    @Override
    public Set<VoidingMode> getAllowedVoidingModes() {
        return VoidingMode.ITEM_ONLY_MODES;
    }

    @Override
    public String generateCurrentRecipeInfoString() {
        return GreenHouseRecipeInfo.describe(mProgresstime, mMaxProgresstime, mOutputItems, guiDropTracker.entrySet());
    }

    @Override
    protected ExtremeGreenhouseGui getGui() {
        var gui = new ExtremeGreenhouseGui(this);
        gui.withMachineModeIcons(MODE_ICONS);
        return gui;
    }

    @Override
    public boolean onWireCutterRightClick(ForgeDirection side, ForgeDirection wrenchingSide, EntityPlayer player,
        float x, float y, float z, ItemStack tool) {
        if (player.isSneaking()) return super.onWireCutterRightClick(side, wrenchingSide, player, x, y, z, tool);
        setGreenHouseViewMode(viewMode.next());
        markDirty();
        GTUtility.sendChatTrans(player, "gtnl.machine.eden_garden.message.view_mode_changed", viewMode.name());
        return true;
    }

    @Override
    public String getLocalNameKey() {
        return NAME;
    }

    @Override
    public String getLocalName() {
        return StatCollector.translateToLocal(NAME);
    }

    @Override
    public String getTooltipPath() {
        return "gtnhadjust-extreme-greenhouse";
    }

    @Override
    public String getTooltipMachineType() {
        return getLocalName();
    }

    @Override
    public ITexture[] getTexture(IGregTechTileEntity tile, ForgeDirection side, ForgeDirection front, int color,
        boolean active, boolean redstone) {
        if (side != front) return new ITexture[] { CASING.getCasingTexture() };
        return new ITexture[] { CASING.getCasingTexture(), TextureFactory.builder()
            .addIcon(
                active ? Textures.BlockIcons.NAQUADAH_REACTOR_SOLID_FRONT_ACTIVE
                    : Textures.BlockIcons.NAQUADAH_REACTOR_SOLID_FRONT)
            .extFacing()
            .build() };
    }

    @Override
    public void saveNBTData(NBTTagCompound nbt) {
        super.saveNBTData(nbt);
        nbt.setInteger("greenHouseViewMode", viewMode.ordinal());
        NBTTagList stored = new NBTTagList();
        for (GreenHouseStoredCrop crop : crops) stored.appendTag(crop.save());
        nbt.setTag("industrialFarmCrops", stored);
        nbt.setTag("industrialFarmProgress", dropTracker.save());
    }

    @Override
    public void loadNBTData(NBTTagCompound nbt) {
        super.loadNBTData(nbt);
        viewMode = GreenHouseViewMode.fromOrdinal(nbt.getInteger("greenHouseViewMode"));
        dropTracker = new IFDropTable(nbt, "industrialFarmProgress");
        crops.clear();
        NBTTagList stored = nbt.getTagList("industrialFarmCrops", 10);
        for (int i = 0; i < stored.tagCount(); i++) {
            GreenHouseStoredCrop crop = GreenHouseStoredCrop.load(stored.getCompoundTagAt(i));
            if (crop.isValid()) crops.add(crop);
        }
    }

    @Override
    public void onRemoval() {
        super.onRemoval();
        if (getBaseMetaTileEntity().isClientSide()) return;
        for (GreenHouseStoredCrop crop : crops) {
            dropStoredStack(crop.getSeedStack());
            dropStoredStack(crop.getBlockUnderStack());
        }
        crops.clear();
    }

    /** Returns the reusable planting inventory when the controller is removed. */
    private void dropStoredStack(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) return;
        IGregTechTileEntity tile = getBaseMetaTileEntity();
        var entity = new EntityItem(tile.getWorld(), tile.getXCoord(), tile.getYCoord(), tile.getZCoord(), stack);
        entity.delayBeforeCanPickup = 10;
        tile.getWorld()
            .spawnEntityInWorld(entity);
    }

    int batchLimit() {
        return isBatchModeEnabled() ? getMaxBatchSize() : 1;
    }
}
