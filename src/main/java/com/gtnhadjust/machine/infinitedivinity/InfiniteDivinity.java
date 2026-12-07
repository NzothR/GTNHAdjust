package com.gtnhadjust.machine.infinitedivinity;

import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofBlock;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofChain;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.transpose;
import static gregtech.api.enums.HatchElement.InputBus;
import static gregtech.api.util.GTStructureUtility.buildHatchAdder;
import static gregtech.api.util.GTStructureUtility.ofHatchAdder;
import static gregtech.api.util.GTUtility.validMTEList;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.github.bsideup.jabel.Desugar;
import com.gtnewhorizon.structurelib.alignment.IAlignmentLimits;
import com.gtnewhorizon.structurelib.alignment.constructable.ISurvivalConstructable;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.ISurvivalBuildEnvironment;
import com.gtnewhorizon.structurelib.structure.StructureDefinition;
import com.gtnhadjust.machine.advancedspawner.AdvancedSpawner;
import com.gtnhadjust.machine.greenhouse.ExtremeGreenhouse;
import com.gtnhadjust.machine.mineralintegrator.MineralIntegrator;
import com.gtnhadjust.machine.mineralintegrator.MineralMEHatch;
import com.gtnhadjust.machine.singularity.Singularity;

import appeng.api.networking.IGrid;
import appeng.me.GridAccessException;
import bartworks.common.loaders.ItemRegistry;
import gregtech.api.enums.GTValues;
import gregtech.api.enums.ItemList;
import gregtech.api.enums.Textures.BlockIcons;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEExtendedPowerMultiBlockBase;
import gregtech.api.metatileentity.implementations.MTEHatchInput;
import gregtech.api.metatileentity.implementations.MTEHatchInputDebug;
import gregtech.api.metatileentity.implementations.MTEHatchMultiInput;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.recipe.check.SimpleCheckRecipeResult;
import gregtech.api.render.TextureFactory;
import gregtech.api.structure.error.ErrorType;
import gregtech.api.structure.error.StructureError;
import gregtech.api.structure.error.StructureErrors;
import gregtech.api.util.GTModHandler;
import gregtech.api.util.GTUtility.ItemId;
import gregtech.api.util.MultiblockTooltipBuilder;
import gregtech.api.util.shutdown.ShutDownReason;
import gregtech.common.misc.WirelessNetworkManager;
import gregtech.common.render.IMTERenderer;
import gregtech.common.tileentities.machines.MTEHatchInputME;
import gtPlusPlus.xmod.gregtech.api.metatileentity.implementations.MTEHatchSolidifier;

public final class InfiniteDivinity extends MTEExtendedPowerMultiBlockBase<InfiniteDivinity>
    implements ISurvivalConstructable, MineralMEHatch.Owner, IMTERenderer {

    private static final String NAME = "gtnhadjust.machine.infinite_divinity";
    private static final String MAIN = "main";
    private static final int RADIUS = 7;
    private static final int SIZE = 2 * RADIUS + 1;
    private static final int DURATION = 128;
    private static final int HATCH_TEXTURE = 12;
    private static final long MAX_EUT = GTValues.V[14];

    private final Singularity singularity;
    private final boolean stormEffects;
    private MineralMEHatch meHatch;
    private MineralMEHatch publishedHatch;
    private Map<ItemId, Long> cachedInputs = Collections.emptyMap();
    private InfiniteProducts.Plan cachedPlan;
    private List<InfiniteFilterCard.Rule> cachedFilters;
    private InfiniteProducts paidProducts;
    private NBTTagCompound paidSnapshot;
    private int ticksLeft;
    private long nextAttempt;
    // Partial AE extractions are credited to the next round if a later extraction falls short.
    private long heldWater;
    private long heldDna;
    private List<String> paidSources = Collections.emptyList();

    public InfiniteDivinity(Singularity singularity, boolean stormEffects) {
        super(31011, NAME, "Infinite Divinity");
        this.singularity = singularity;
        this.stormEffects = stormEffects;
    }

    private InfiniteDivinity(Singularity singularity, boolean stormEffects, String name) {
        super(name);
        this.singularity = singularity;
        this.stormEffects = stormEffects;
    }

    public void registerCraftingRecipe() {
        GTModHandler.addShapelessCraftingRecipe(
            getStackForm(1),
            new Object[] { MineralIntegrator.controllerStack(), singularity.getStackForm(1),
                ItemList.Machine_IndustrialApiary.get(1), ExtremeGreenhouse.controllerStack(),
                AdvancedSpawner.controllerStack() });
    }

    @Override
    public IMetaTileEntity newMetaEntity(IGregTechTileEntity tile) {
        return new InfiniteDivinity(singularity, stormEffects, mName);
    }

    @Override
    public String getLocalName() {
        return StatCollector.translateToLocal(NAME);
    }

    @Override
    public IStructureDefinition<InfiniteDivinity> getStructureDefinition() {
        return Structure.DEFINITION;
    }

    private static final class Structure {

        private static final IStructureDefinition<InfiniteDivinity> DEFINITION = StructureDefinition
            .<InfiniteDivinity>builder()
            .addShape(MAIN, transpose(sphere()))
            .addElement(
                'G',
                ofChain(
                    ofHatchAdder(InfiniteDivinity::addMEHatch, HATCH_TEXTURE, 1),
                    ofHatchAdder(InfiniteDivinity::addFluidHatch, HATCH_TEXTURE, 1),
                    buildHatchAdder(InfiniteDivinity.class).atLeast(InputBus)
                        .casingIndex(HATCH_TEXTURE)
                        .hint(1)
                        .buildAndChain(ofBlock(ItemRegistry.bw_realglas, 10))))
            .build();

        private static String[][] sphere() {
            String[][] shape = new String[SIZE][SIZE];
            for (int y = -RADIUS; y <= RADIUS; y++) {
                for (int z = -RADIUS; z <= RADIUS; z++) {
                    StringBuilder row = new StringBuilder(SIZE);
                    for (int x = -RADIUS; x <= RADIUS; x++) {
                        int distance = x * x + y * y + z * z;
                        int outward = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
                        if (x == 0 && y == 0 && z == -RADIUS) row.append('~');
                        else if (distance > 56) row.append(' ');
                        else row.append(distance + 2 * outward + 1 > 56 ? 'G' : '-');
                    }
                    shape[y + RADIUS][z + RADIUS] = row.toString();
                }
            }
            return shape;
        }
    }

    @Override
    protected IAlignmentLimits getInitialAlignmentLimits() {
        return (direction, rotation, flip) -> direction.offsetY == 0 && rotation.isNotRotated() && flip.isNotFlipped();
    }

    private boolean addMEHatch(IGregTechTileEntity tile, int texture) {
        if (!(tile.getMetaTileEntity() instanceof MineralMEHatch hatch) || meHatch != null
            || !hatch.availableTo(this)) {
            return false;
        }
        hatch.updateTexture(texture);
        meHatch = hatch;
        return true;
    }

    private boolean addFluidHatch(IGregTechTileEntity tile, int texture) {
        if (!(tile.getMetaTileEntity() instanceof MTEHatchInput hatch) || hatch instanceof MTEHatchInputDebug
            || hatch instanceof MTEHatchSolidifier) return false;
        return addInputHatchToMachineList(tile, texture);
    }

    @Override
    public void clearHatches() {
        super.clearHatches();
        meHatch = null;
    }

    @Override
    public void checkMachine(IGregTechTileEntity tile, ItemStack stack, List<StructureError> errors) {
        if (!checkPiece(MAIN, RADIUS, RADIUS, 0, errors)) return;
        if (meHatch == null) errors.add(StructureErrors.missingHatch(MineralMEHatch.stack()));
        if (mInputBusses.size() != 1) {
            errors.add(StructureErrors.hatchCount(ErrorType.NOT_MATCH, InputBus, mInputBusses.size(), 1));
        }
    }

    @Override
    public void construct(ItemStack stack, boolean hintsOnly) {
        buildPiece(MAIN, stack, hintsOnly, RADIUS, RADIUS, 0);
    }

    @Override
    public int survivalConstruct(ItemStack stack, int budget, ISurvivalBuildEnvironment environment) {
        return mMachine ? -1 : survivalBuildPiece(MAIN, stack, RADIUS, RADIUS, 0, budget, environment, false, true);
    }

    @Override
    public ITexture[] getTexture(IGregTechTileEntity tile, ForgeDirection side, ForgeDirection facing, int colorIndex,
        boolean active, boolean redstone) {
        ITexture casing = BlockIcons.casingTexturePages[0][HATCH_TEXTURE];
        if (side != facing) return new ITexture[] { casing };
        return new ITexture[] { casing, TextureFactory.builder()
            .addIcon(active ? BlockIcons.OVERLAY_FRONT_ORE_FACTORY_ACTIVE : BlockIcons.OVERLAY_FRONT_ORE_FACTORY)
            .extFacing()
            .build() };
    }

    @Override
    public void renderTESR(double x, double y, double z, float partialTicks) {
        var tile = getBaseMetaTileEntity();
        if (!stormEffects || !tile.isActive()) return;
        var back = tile.getFrontFacing()
            .getOpposite();
        BlackHoleRenderer.render(
            x + 0.5 + RADIUS * back.offsetX,
            y + 0.5,
            z + 0.5 + RADIUS * back.offsetZ,
            tile.getWorld()
                .getTotalWorldTime(),
            partialTicks);
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox(int x, int y, int z) {
        if (!stormEffects) return IMTERenderer.super.getRenderBoundingBox(x, y, z);
        var back = getBaseMetaTileEntity().getFrontFacing()
            .getOpposite();
        int centerX = x + RADIUS * back.offsetX;
        int centerZ = z + RADIUS * back.offsetZ;
        return AxisAlignedBB.getBoundingBox(centerX - 6, y - 6, centerZ - 6, centerX + 7, y + 7, centerZ + 7);
    }

    @Override
    protected MultiblockTooltipBuilder createTooltip() {
        return new MultiblockTooltipBuilder().addMachineType(StatCollector.translateToLocal(NAME))
            .addInfo(StatCollector.translateToLocal(NAME + ".cost"))
            .beginStructureBlock(SIZE, SIZE, SIZE, true)
            .addController(StatCollector.translateToLocal(NAME + ".front"))
            .addInputBus(StatCollector.translateToLocal(NAME + ".shell"), 1)
            .addInputHatch(StatCollector.translateToLocal(NAME + ".fluids"))
            .addOtherStructurePart(
                StatCollector.translateToLocal(MineralMEHatch.NAME_KEY),
                StatCollector.translateToLocal(NAME + ".shell"))
            .toolTipFinisher();
    }

    @Override
    public boolean getDefaultHasMaintenanceChecks() {
        return false;
    }

    @Override
    public boolean showRecipeTextInGUI() {
        return false;
    }

    @Override
    protected void runMachine(IGregTechTileEntity tile, long tick) {
        if (!tile.isAllowedToWork()) {
            clearRound();
            return;
        }
        if (ticksLeft > 0) {
            if (paidProducts == null) {
                paidProducts = InfiniteProducts.load(paidSnapshot);
                checkRecipeResult = SimpleCheckRecipeResult.ofSuccess("singularity_me_supplying");
            }
            syncSupply();
            showProgress();
            ticksLeft--;
            return;
        }
        if (tick < nextAttempt) return;
        if (meHatch == null || !meHatch.isNetworkActive()) {
            clearRound();
            checkRecipeResult = SimpleCheckRecipeResult.ofFailure("singularity_me_offline");
            nextAttempt = tick + 20;
            return;
        }
        if (startRound(tile)) {
            syncSupply();
            showProgress();
            ticksLeft--;
        } else {
            clearRound();
            nextAttempt = tick + 20;
        }
    }

    private boolean startRound(IGregTechTileEntity tile) {
        Map<ItemId, Long> counts = new LinkedHashMap<>();
        for (ItemStack stack : getStoredInputs()) {
            if (stack.stackSize > 0) counts.merge(ItemId.create(stack), (long) stack.stackSize, Long::sum);
        }
        var filters = meHatch.filters();
        if (cachedPlan == null || cachedFilters != filters || !cachedInputs.equals(counts)) {
            cachedInputs = counts;
            cachedFilters = filters;
            cachedPlan = InfiniteProducts.collect(counts, singularity, filters);
        }
        var products = cachedPlan.products();
        if (products.size() == 0) {
            checkRecipeResult = CheckRecipeResultRegistry.NO_RECIPE;
            return false;
        }
        Map<FluidStack, Integer> drains = new IdentityHashMap<>();
        List<NetworkDrain> networkDrains = new ArrayList<>();
        if (!planDrain(FluidRegistry.WATER, cachedPlan.water() - heldWater, drains, networkDrains)
            || !planDrain(FluidRegistry.getFluid("liquiddna"), cachedPlan.dna() - heldDna, drains, networkDrains)) {
            checkRecipeResult = SimpleCheckRecipeResult.ofFailure("infinite_divinity_fluid");
            return false;
        }
        long power = (products.size() + 1L) * MAX_EUT;
        var owner = tile.getOwnerUuid();
        BigInteger cost = BigInteger.valueOf(power)
            .multiply(BigInteger.valueOf(DURATION));
        if (owner == null || !WirelessNetworkManager.addEUToGlobalEnergyMap(owner, cost.negate())) {
            checkRecipeResult = CheckRecipeResultRegistry.insufficientPower(power);
            return false;
        }
        for (var debit : networkDrains) {
            FluidStack drawn = debit.hatch()
                .drain(ForgeDirection.UNKNOWN, debit.request(), true);
            int received = drawn == null ? 0 : drawn.amount;
            if (debit.request()
                .getFluid() == FluidRegistry.WATER) heldWater += received;
            else heldDna += received;
            if (received < debit.request().amount) {
                WirelessNetworkManager.addEUToGlobalEnergyMap(owner, cost);
                markDirty();
                checkRecipeResult = SimpleCheckRecipeResult.ofFailure("infinite_divinity_fluid");
                return false;
            }
        }
        long physicalWater = drains.entrySet()
            .stream()
            .filter(
                d -> d.getKey()
                    .getFluid() == FluidRegistry.WATER)
            .mapToLong(Map.Entry::getValue)
            .sum();
        long physicalDna = drains.entrySet()
            .stream()
            .filter(
                d -> d.getKey()
                    .getFluid() != FluidRegistry.WATER)
            .mapToLong(Map.Entry::getValue)
            .sum();
        heldWater -= cachedPlan.water() - physicalWater;
        heldDna -= cachedPlan.dna() - physicalDna;
        drains.forEach((stack, amount) -> stack.amount -= amount);
        if (!drains.isEmpty()) {
            for (var hatch : validMTEList(mInputHatches)) {
                hatch.updateSlots();
                hatch.markDirty();
            }
        }
        if (products != paidProducts && !products.sameAs(paidProducts)) {
            paidProducts = products;
            paidSnapshot = null;
            if (publishedHatch == meHatch) meHatch.publish(this, products.items, products.fluids);
        }
        paidSources = cachedPlan.sources();
        ticksLeft = DURATION;
        checkRecipeResult = SimpleCheckRecipeResult.ofSuccess("singularity_me_supplying");
        return true;
    }

    @Desugar
    private record NetworkDrain(MTEHatchInputME hatch, FluidStack request) {}

    private boolean planDrain(Fluid fluid, long amount, Map<FluidStack, Integer> drains,
        List<NetworkDrain> networkDrains) {
        if (amount <= 0) return true;
        if (fluid == null) return false;
        for (var hatch : validMTEList(mInputHatches)) {
            if (hatch instanceof MTEHatchInputME) continue;
            if (hatch instanceof MTEHatchMultiInput multi) {
                for (FluidStack tank : multi.getStoredFluid()) {
                    amount -= planTankDrain(tank, fluid, amount, drains);
                    if (amount == 0) return true;
                }
            } else {
                amount -= planTankDrain(hatch.getFillableStack(), fluid, amount, drains);
                if (amount == 0) return true;
            }
        }
        // Hatches on the same grid share stock. Try an alternate hatch only when the first cannot supply this fluid.
        var countedGrids = new HashSet<IGrid>();
        for (var hatch : validMTEList(mInputHatches)) {
            if (!(hatch instanceof MTEHatchInputME ae) || !ae.isAllowedToWork()) continue;
            try {
                IGrid grid = ae.getProxy()
                    .getGrid();
                if (countedGrids.contains(grid)) continue;
                var request = new FluidStack(fluid, (int) Math.min(Integer.MAX_VALUE, amount));
                var available = ae.drain(ForgeDirection.UNKNOWN, request, false);
                if (available == null || available.amount <= 0) continue;
                countedGrids.add(grid);
                request.amount = available.amount;
                networkDrains.add(new NetworkDrain(ae, request));
                amount -= request.amount;
                if (amount == 0) return true;
            } catch (GridAccessException ignored) {
                // The disconnected hatch supplies nothing.
            }
        }
        return false;
    }

    private static int planTankDrain(FluidStack tank, Fluid fluid, long amount, Map<FluidStack, Integer> drains) {
        if (tank == null || tank.getFluid() != fluid || tank.amount <= 0 || drains.containsKey(tank)) return 0;
        int draw = (int) Math.min(amount, tank.amount);
        drains.put(tank, draw);
        return draw;
    }

    private void syncSupply() {
        if (publishedHatch != meHatch) withdraw();
        if (meHatch == null) return;
        if (publishedHatch != meHatch || !meHatch.isPublishedFor(this)) {
            publishedHatch = meHatch;
            meHatch.publish(this, paidProducts.items, paidProducts.fluids);
        }
    }

    private void showProgress() {
        mMaxProgresstime = DURATION;
        mProgresstime = DURATION - ticksLeft;
        mEfficiency = 10000;
        lEUt = -(paidProducts.size() + 1L) * MAX_EUT;
        markDirty();
    }

    @Override
    public boolean canExposeInfiniteProducts(MineralMEHatch hatch) {
        return publishedHatch == hatch && meHatch == hatch
            && isValid()
            && mMachine
            && getBaseMetaTileEntity().isAllowedToWork();
    }

    private void withdraw() {
        if (publishedHatch != null) {
            publishedHatch.publish(this, null, null);
            publishedHatch = null;
        }
    }

    private void clearRound() {
        withdraw();
        if (ticksLeft > 0) markDirty();
        paidProducts = null;
        paidSources = Collections.emptyList();
        paidSnapshot = null;
        ticksLeft = 0;
        mProgresstime = 0;
        mMaxProgresstime = 0;
        lEUt = 0;
    }

    String paidSourceText() {
        return String.join("\n", paidSources);
    }

    @Override
    public boolean hasRunningText() {
        return false;
    }

    @Override
    protected InfiniteDivinityGui getGui() {
        return new InfiniteDivinityGui(this);
    }

    @Override
    public void saveNBTData(NBTTagCompound tag) {
        super.saveNBTData(tag);
        tag.setLong("heldWater", heldWater);
        tag.setLong("heldDna", heldDna);
        if (ticksLeft > 0) {
            if (paidSnapshot == null) paidSnapshot = paidProducts.save();
            tag.setInteger("paidTicks", ticksLeft);
            tag.setTag("paidProducts", paidSnapshot);
            var sources = new NBTTagList();
            for (String source : paidSources) sources.appendTag(new NBTTagString(source));
            tag.setTag("paidSources", sources);
        }
    }

    @Override
    public void loadNBTData(NBTTagCompound tag) {
        super.loadNBTData(tag);
        clearRound();
        heldWater = Math.max(0, tag.getLong("heldWater"));
        heldDna = Math.max(0, tag.getLong("heldDna"));
        if (tag.hasKey("paidProducts", 10)) {
            ticksLeft = Math.min(DURATION, Math.max(0, tag.getInteger("paidTicks")));
            paidSnapshot = tag.getCompoundTag("paidProducts");
            var sources = tag.getTagList("paidSources", 8);
            paidSources = new ArrayList<>(sources.tagCount());
            for (int i = 0; i < sources.tagCount(); i++) paidSources.add(sources.getStringTagAt(i));
        }
    }

    @Override
    public void stopMachine(@Nonnull ShutDownReason reason) {
        clearRound();
        super.stopMachine(reason);
    }

    @Override
    public void onRemoval() {
        clearRound();
        super.onRemoval();
    }

    @Override
    public void onUnload() {
        withdraw();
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
